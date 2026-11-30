package com.zaylope.registration.auth;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.config.*;
import com.zaylope.registration.session.*;
import com.zaylope.registration.verification.*;
import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Actual JPA repositories/transactions on new isolated tables; never starts Boot/Flyway or calls a provider. */
@EnabledIfEnvironmentVariable(named = "PHASE2_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthenticationFoundationMySqlTest {
    static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    LocalContainerEntityManagerFactoryBean factory;
    TransactionTemplate transaction;
    ApplicantRepository applicants;
    ApplicantAuthChallengeRepository challenges;
    ApplicantAuthChallengeService service;
    ApplicantSessionService sessions;
    ApplicantAccessSessionRepository sessionRepository;
    JdbcTemplate jdbc;
    VerificationProperties properties;
    final List<LoginOtpDispatchEvent> events = new CopyOnWriteArrayList<>();

    @BeforeAll void prepareFreshSchema() throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !"/zaylope".equals(URI.create(url.substring(5)).getPath())) throw new IllegalStateException("Approved source schema required");
        String user = System.getenv("DB_USERNAME"), password = System.getenv("DB_PASSWORD");
        String schema = "zaylope_phase2_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        var source = new DriverManagerDataSource(url, user, password);
        try (var connection = source.getConnection()) {
            connection.setReadOnly(true);
            assertEquals("zaylope", connection.getCatalog());
            try (var statement = connection.createStatement(); var result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='" + schema + "'")) {
                result.next(); assertEquals(0, result.getInt(1));
            }
        }
        // Only generated, non-existing fixture names are used in DDL. Source rows are never copied.
        var admin = new JdbcTemplate(source);
        admin.execute("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        for (String table : List.of("applicants", "applicant_auth_challenges", "applicant_access_sessions", "affiliate_memberships", "otp_abuse_limits")) {
            admin.execute("CREATE TABLE `" + schema + "`.`" + table + "` LIKE `zaylope`.`" + table + "`");
        }
        var isolated = new DriverManagerDataSource(url.replace("/zaylope", "/" + schema), user, password);
        jdbc = new JdbcTemplate(isolated); assertEquals(schema, jdbc.queryForObject("SELECT DATABASE()", String.class));
        factory = new LocalContainerEntityManagerFactoryBean(); factory.setDataSource(isolated);
        factory.setPackagesToScan("com.zaylope.registration"); factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none", "hibernate.jdbc.time_zone", "UTC"));
        factory.afterPropertiesSet();
        var emf = Objects.requireNonNull(factory.getObject());
        transaction = new TransactionTemplate(new JpaTransactionManager(emf));
        var repositories = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        applicants = repositories.getRepository(ApplicantRepository.class);
        challenges = repositories.getRepository(ApplicantAuthChallengeRepository.class);
        var memberships = repositories.getRepository(AffiliateMembershipRepository.class);
        sessionRepository = repositories.getRepository(ApplicantAccessSessionRepository.class);
        sessions = new ApplicantSessionService(sessionRepository,
            new ApplicantSessionProperties("TEST_SESSION", Duration.ofMinutes(30), false), Clock.fixed(NOW, ZoneOffset.UTC));
        properties = new VerificationProperties(true, true, "phase-two-test-only-key-with-at-least-32-bytes",
            Duration.ofMinutes(5), Duration.ofSeconds(30), Duration.ofMinutes(15), 5, 5);
        ApplicationEventPublisher publisher = event -> events.add((LoginOtpDispatchEvent) event);
        service = new ApplicantAuthChallengeService(applicants, memberships, new MembershipActivationPolicy(), challenges,
            publisher, properties, mock(MobileOtpDelivery.class), mock(EmailOtpDelivery.class), new ApplicantOtpHasher(properties),
            mock(OtpAbuseGuard.class), sessions, Clock.fixed(NOW, ZoneOffset.UTC));
        System.out.println("Isolated Phase 2 fixture retained: " + schema + " (no existing records copied or changed)");
    }

    Applicant newMember(String label, String mobile, boolean emailVerified) {
        return transaction.execute(status -> {
            Applicant a = new Applicant("Fixture " + label, mobile, label + "@example.dev");
            if (emailVerified) a.markEmailVerified(NOW, Applicant.EMAIL_METHOD_OTP); else a.markMobileVerified(NOW);
            return applicants.saveAndFlush(a);
        });
    }

    @Test void concurrentVerificationHasOneWinnerAndOneSession() throws Exception {
        Applicant a = newMember("concurrent", "+919876543201", true);
        var claim = transaction.execute(status -> service.requestLoginOtp(a.getMobileNumber()));
        var event = events.stream().filter(e -> e.issuanceId().equals(claim.challengeId())).findFirst().orElseThrow();
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < 8; i++) tasks.add(pool.submit(() -> {
                start.await();
                try { transaction.execute(status -> service.verifyLoginOtp(claim.challengeId(), a.getMobileNumber(), event.code(), null)); return true; }
                catch (com.zaylope.registration.common.exception.InvalidAuthChallengeException consumed) { return false; }
            }));
            start.countDown(); int winners = 0;
            for (var task : tasks) if (task.get(30, TimeUnit.SECONDS)) winners++;
            assertEquals(1, winners);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=?", Integer.class, a.getApplicantId()));
            assertEquals(0, jdbc.queryForObject("SELECT mobile_verified FROM applicants WHERE applicant_id=?", Integer.class, a.getApplicantId()));
        } finally { pool.shutdownNow(); }
    }

    @Test void duplicateRequestsSerializeToOneIssuance() throws Exception {
        Applicant a = newMember("requests", "+919876543202", true);
        var pool = Executors.newFixedThreadPool(4); var start = new CountDownLatch(1);
        try {
            var tasks = new ArrayList<Future<ApplicantAuthChallengeService.LoginOtpRequestResult>>();
            for (int i = 0; i < 4; i++) tasks.add(pool.submit(() -> { start.await(); return transaction.execute(status -> service.requestLoginOtp(a.getEmail())); }));
            start.countDown(); for (var task : tasks) assertTrue(task.get(30, TimeUnit.SECONDS).accepted());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM applicant_auth_challenges WHERE applicant_id=?", Integer.class, a.getApplicantId()));
            assertEquals(1, jdbc.queryForObject("SELECT send_count FROM applicant_auth_challenges WHERE applicant_id=?", Integer.class, a.getApplicantId()));
        } finally { pool.shutdownNow(); }
    }

    @Test void realDurableAttemptBudgetIsIndependentOfSendCooldown() {
        var guard = new OtpAbuseGuard(jdbc, new ApplicantOtpHasher(properties), properties,
            Clock.fixed(NOW, ZoneOffset.UTC), 15, 20, 100);
        transaction.executeWithoutResult(status -> guard.check(0, ApplicantVerificationChannel.EMAIL, "budget@example.dev", "fixture-ip", true));
        assertThrows(OtpRateLimitException.class, () -> transaction.executeWithoutResult(status ->
            guard.check(0, ApplicantVerificationChannel.EMAIL, "budget@example.dev", "fixture-ip", true)));
        for (int i = 0; i < 5; i++) transaction.executeWithoutResult(status ->
            guard.check(0, ApplicantVerificationChannel.EMAIL, "budget@example.dev", "fixture-ip", false));
        assertEquals(5, jdbc.queryForObject("SELECT MAX(request_count) FROM otp_abuse_limits", Integer.class));
    }

    @Test void sessionExpirationAndRevocationAreEnforcedByRealRepository() {
        Applicant member = newMember("session", "+919876543203", true);
        String token = transaction.execute(status -> sessions.createFor(member, ApplicantSessionScope.AUTHENTICATED));
        assertTrue(transaction.execute(status -> sessions.findActiveSession(token)).isPresent());
        transaction.executeWithoutResult(status -> sessions.revoke(token));
        assertTrue(transaction.execute(status -> sessions.findActiveSession(token)).isEmpty());
        String expiring = transaction.execute(status -> sessions.createFor(member, ApplicantSessionScope.AUTHENTICATED));
        var future = new ApplicantSessionService(sessionRepository,
            new ApplicantSessionProperties("TEST_SESSION", Duration.ofMinutes(30), false), Clock.fixed(NOW.plusSeconds(1801), ZoneOffset.UTC));
        assertTrue(transaction.execute(status -> future.findActiveSession(expiring)).isEmpty());
    }

    @AfterAll void closeFactory() { if (factory != null) factory.destroy(); }
}
