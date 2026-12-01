package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.payment.PaymentOrderRepository;
import com.zaylope.registration.session.*;
import com.zaylope.registration.config.ApplicantSessionProperties;
import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** New schema, cloned definitions only. No Boot, automatic migration, source writes or cleanup DDL. */
@EnabledIfEnvironmentVariable(named="PHASE3_MYSQL_TEST", matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PasswordCreationMySqlTest {
    static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    final FixtureClock clock = new FixtureClock();
    static final class FixtureClock extends Clock {
        private final java.util.concurrent.atomic.AtomicReference<Instant> now = new java.util.concurrent.atomic.AtomicReference<>(NOW);
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
        public Instant instant() { return now.get(); }
        void advance(Duration duration) { now.updateAndGet(value -> value.plus(duration)); }
        void reset() { now.set(NOW); }
    }
    LocalContainerEntityManagerFactoryBean factory;
    TransactionTemplate tx;
    JdbcTemplate jdbc;
    ApplicantRepository applicants;
    ApplicantAccessSessionRepository sessionRows;
    ApplicantPasswordCredentialRepository credentials;
    ApplicantSessionService sessions;
    AffiliateMembershipRepository memberships;
    PaymentOrderRepository orders;
    int sequence;
    @BeforeAll void prepare() throws Exception {
        prepare("zaylope_phase3_test_");
    }
    void prepare(String fixturePrefix) throws Exception {
        if(!Set.of("zaylope_phase3_test_","zaylope_phase4_test_","zaylope_phase5_test_").contains(fixturePrefix))throw new IllegalArgumentException("Unknown fixture prefix");
        String url = System.getenv("DB_URL");
        if (url == null || !"/zaylope".equals(URI.create(url.substring(5)).getPath())) throw new IllegalStateException("Approved source schema required");
        String user=System.getenv("DB_USERNAME"), password=System.getenv("DB_PASSWORD");
        String schema=fixturePrefix+UUID.randomUUID().toString().replace("-", "").substring(0,12);
        var source=new DriverManagerDataSource(url,user,password);
        try (var connection=source.getConnection()) {
            connection.setReadOnly(true); assertEquals("zaylope", connection.getCatalog());
            var audit=new LinkedHashMap<String,Object>();audit.put("database",connection.getCatalog());audit.put("readOnly",connection.isReadOnly());
            try(var statement=connection.createStatement()){
                try(var rows=statement.executeQuery("SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema='zaylope' AND table_name='applicant_password_credentials' AND constraint_name='uk_applicant_password_owner' AND constraint_type='UNIQUE'")){rows.next();assertEquals(1,rows.getInt(1));audit.put("uniqueApplicantOwner",true);}
                try(var rows=statement.executeQuery("SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema='zaylope' AND constraint_name='fk_applicant_password_owner' AND referenced_table_name='applicants'")){rows.next();assertEquals(1,rows.getInt(1));audit.put("applicantForeignKey",true);}
                try(var rows=statement.executeQuery("SELECT COUNT(*),COALESCE(SUM(credential_version<1),0),COALESCE(SUM(password_hash IS NULL OR CHAR_LENGTH(password_hash)=0),0) FROM zaylope.applicant_password_credentials")){rows.next();audit.put("credentialRows",rows.getLong(1));audit.put("invalidVersions",rows.getLong(2));audit.put("missingEncodings",rows.getLong(3));}
            }
            java.nio.file.Files.writeString(java.nio.file.Path.of("target/password-availability-main-schema.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(audit));
        }
        var admin=new JdbcTemplate(source);
        assertEquals(0, admin.queryForObject("SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name=?",Integer.class,schema));
        admin.execute("CREATE DATABASE `"+schema+"` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        for (String table: List.of("applicants","applicant_access_sessions","affiliate_memberships","payment_orders","otp_abuse_limits","applicant_auth_challenges"))
            admin.execute("CREATE TABLE `"+schema+"`.`"+table+"` LIKE `zaylope`.`"+table+"`");
        String isolatedUrl=url.replace("/zaylope","/"+schema)+(url.contains("?")?"&":"?")+"connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        var isolated=new DriverManagerDataSource(isolatedUrl,user,password);
        jdbc=new JdbcTemplate(isolated); assertEquals(schema,jdbc.queryForObject("SELECT DATABASE()",String.class));
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V14__add_daily_promotional_delivery.sql"),
            new ClassPathResource("db/migration/V15__add_optional_applicant_password_credentials.sql")).execute(isolated);
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema=? AND table_name IN ('applicant_password_credentials','applicant_security_events')",Integer.class,schema));
        factory=new LocalContainerEntityManagerFactoryBean(); factory.setDataSource(isolated);
        factory.setPackagesToScan("com.zaylope.registration"); factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","none","hibernate.jdbc.time_zone","UTC")); factory.afterPropertiesSet();
        var emf=Objects.requireNonNull(factory.getObject()); tx=new TransactionTemplate(new JpaTransactionManager(emf));
        var repos=new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        applicants=repos.getRepository(ApplicantRepository.class); sessionRows=repos.getRepository(ApplicantAccessSessionRepository.class);
        credentials=repos.getRepository(ApplicantPasswordCredentialRepository.class); memberships=repos.getRepository(AffiliateMembershipRepository.class);
        orders=repos.getRepository(PaymentOrderRepository.class);
        sessions=new ApplicantSessionService(sessionRows,new ApplicantSessionProperties("TEST_SESSION",Duration.ofMinutes(30),false),clock);
        System.out.println("Phase 3 isolated fixture retained: "+schema+"; source rows were not copied or modified");
    }
    ApplicantPasswordWriter writer(Clock time) {
        return new ApplicantPasswordWriter(applicants,sessionRows,credentials,memberships,new MembershipActivationPolicy(),orders,jdbc,time);
    }
    ApplicantSessionPrincipal principal(boolean verified) {
        return tx.execute(status -> {
            int id=++sequence; var a=new Applicant("Credential fixture", "+91987654"+String.format("%04d",id),"credential"+id+"@example.dev");
            if(verified) a.markEmailVerified(NOW,Applicant.EMAIL_METHOD_OTP);
            a=applicants.saveAndFlush(a);
            String token=sessions.createFor(a,verified?ApplicantSessionScope.AUTHENTICATED:ApplicantSessionScope.ONBOARDING);
            return new ApplicantSessionPrincipal(a.getApplicantId(),verified?ApplicantSessionScope.AUTHENTICATED:ApplicantSessionScope.ONBOARDING,token);
        });
    }
    String hash() { return new PasswordCreationConfiguration().applicantPasswordEncoder().encode("fixture isolated passphrase"); }
    @Test void committedCredentialAuditIsAtomicAndSessionCanReconcileStatus() {
        var p=principal(true); String encoded=hash();
        var created=tx.execute(s -> writer(clock).create(p,encoded));
        assertEquals(p.sessionToken(),created.sessionToken());
        assertEquals(encoded,jdbc.queryForObject("SELECT password_hash FROM applicant_password_credentials WHERE applicant_id=?",String.class,p.applicantId()));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=? AND event_type='PASSWORD_CREATED'",Integer.class,p.applicantId()));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=? AND revoked_at IS NULL",Integer.class,p.applicantId()));
        var rotated=new ApplicantSessionPrincipal(p.applicantId(),ApplicantSessionScope.AUTHENTICATED,created.sessionToken());
        assertTrue(tx.execute(s -> writer(clock).status(rotated)).configured());
        assertEquals("PASSWORD_ALREADY_CONFIGURED",assertThrows(PasswordCreationException.class,()->tx.execute(s->writer(clock).create(rotated,encoded))).code());
        assertThrows(PasswordCreationException.class,()->tx.execute(s->writer(clock).create(p,encoded)));
    }
    @Test void rejectsCrossAccountUnverifiedExpiredAndOldAuthentication() {
        var p=principal(true); var other=principal(true); var unverified=principal(false);
        var forged=new ApplicantSessionPrincipal(other.applicantId(),ApplicantSessionScope.AUTHENTICATED,p.sessionToken());
        for(var bad:List.of(forged,unverified,new ApplicantSessionPrincipal(p.applicantId(),ApplicantSessionScope.AUTHENTICATED,null)))
            assertThrows(PasswordCreationException.class,()->tx.execute(s->writer(clock).create(bad,"unused")));
        assertEquals("RECENT_AUTHENTICATION_REQUIRED",assertThrows(PasswordCreationException.class,()->tx.execute(s->writer(Clock.offset(clock,Duration.ofMinutes(5))).create(p,"unused"))).code());
        assertEquals("UNAUTHENTICATED",assertThrows(PasswordCreationException.class,()->tx.execute(s->writer(Clock.offset(clock,Duration.ofMinutes(31))).create(p,"unused"))).code());
        assertFalse(credentials.existsByApplicantId(p.applicantId()));
    }
    @Test void failedAuditRollsBackCredentialAndEventWrites() {
        var p=principal(true); var failingJdbc=mock(JdbcTemplate.class);
        when(failingJdbc.update(anyString(),any(Object[].class))).thenThrow(new IllegalStateException("Fixture failure"));
        var failing=new ApplicantPasswordWriter(applicants,sessionRows,credentials,memberships,new MembershipActivationPolicy(),orders,failingJdbc,clock);
        assertThrows(IllegalStateException.class,()->tx.execute(s->failing.create(p,hash())));
        assertFalse(credentials.existsByApplicantId(p.applicantId()));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=?",Integer.class,p.applicantId()));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=? AND revoked_at IS NULL",Integer.class,p.applicantId()));
    }
    @Test void simultaneousTabsHaveOneWinner() throws Exception {
        var p=principal(true); String encoded=hash(); var start=new CountDownLatch(1); var pool=Executors.newFixedThreadPool(4);
        try {
            var futures=new ArrayList<Future<Boolean>>();
            var deviceSessions=new ArrayList<ApplicantSessionPrincipal>(); deviceSessions.add(p);
            for(int i=0;i<3;i++) deviceSessions.add(tx.execute(s -> new ApplicantSessionPrincipal(p.applicantId(),ApplicantSessionScope.AUTHENTICATED,
                sessions.createFor(applicants.findById(p.applicantId()).orElseThrow(),ApplicantSessionScope.AUTHENTICATED))));
            for(var device:deviceSessions) futures.add(pool.submit(()->{start.await();try{tx.execute(s->writer(clock).create(device,encoded));return true;}catch(PasswordCreationException rejected){return false;}}));
            start.countDown(); int winners=0; for(var f:futures) if(f.get(30,TimeUnit.SECONDS)) winners++;
            assertEquals(1,winners);
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_password_credentials WHERE applicant_id=?",Integer.class,p.applicantId()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=?",Integer.class,p.applicantId()));
        } finally { pool.shutdownNow(); }
    }
    @Test void databaseUniqueConstraintRejectsDuplicateOwner() {
        var p=principal(true); String encoded=hash(); tx.execute(s->writer(clock).create(p,encoded));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update(
            "INSERT INTO applicant_password_credentials (applicant_id,password_hash,password_created_at,password_updated_at,credential_version) SELECT applicant_id,password_hash,password_created_at,password_updated_at,credential_version FROM applicant_password_credentials WHERE applicant_id=?",p.applicantId()));
    }
    @AfterAll void close() { if(factory!=null)factory.destroy(); }
}
