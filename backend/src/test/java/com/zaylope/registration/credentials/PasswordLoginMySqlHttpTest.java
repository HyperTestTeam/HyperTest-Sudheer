package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.auth.*;
import com.zaylope.registration.config.*;
import com.zaylope.registration.session.*;
import com.zaylope.registration.verification.*;
import java.time.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.interceptor.*;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.context.annotation.*;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real loopback Tomcat -> production controllers/filters/services -> transaction proxies -> fresh MySQL fixture. No Boot component scan. */
@EnabledIfEnvironmentVariable(named="PHASE4_MYSQL_TEST",matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PasswordLoginMySqlHttpTest {
    final PasswordCreationMySqlTest fixture=new PasswordCreationMySqlTest();
    PasswordLoginService service; PasswordLoginWriter writer;PasswordLoginAbuseGuard abuse;PasswordLoginIdentity identity;
    ApplicantSessionService sessions;Tomcat tomcat;GenericWebApplicationContext web;String origin;
    final String passphrase="fixture unique river green phrase";
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    long memberSequence=100;
    @Configuration @EnableWebMvc static class WebConfig {}
    @SuppressWarnings("unchecked") <T>T transactional(T target){
        var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(fixture.tx.getTransactionManager(),new AnnotationTransactionAttributeSource()));return(T)proxy.getProxy();
    }
    @BeforeAll void prepare() throws Exception {
        prepare("zaylope_phase4_test_",web->{});
    }
    void prepare(String fixturePrefix,java.util.function.Consumer<GenericWebApplicationContext> additionalBeans) throws Exception {
        fixture.prepare(fixturePrefix);
        sessions=transactional(fixture.sessions);identity=new PasswordLoginIdentity(fixture.applicants);
        writer=transactional(new PasswordLoginWriter(fixture.applicants,fixture.credentials,identity,fixture.memberships,new MembershipActivationPolicy(),fixture.orders,sessions,fixture.jdbc,fixture.clock));
        var properties=new VerificationProperties(true,true,"fixture-only-hmac-key-with-at-least-32-bytes",Duration.ofMinutes(5),Duration.ofSeconds(30),Duration.ofMinutes(15),5,5);
        abuse=transactional(new PasswordLoginAbuseGuard(fixture.jdbc,new ApplicantOtpHasher(properties),fixture.clock));
        service=new PasswordLoginService(new PasswordLoginConfiguration.Feature(true),identity,fixture.credentials,abuse,writer,
            new PasswordCreationConfiguration().applicantPasswordEncoder(),new PasswordLoginDiagnostics(false));
        tomcat=new Tomcat();tomcat.setBaseDir(Files.createTempDirectory(Path.of("target"),"phase4-tomcat-").toAbsolutePath().toString());tomcat.setPort(0);
        tomcat.getConnector().setProperty("address","127.0.0.1");
        var context=tomcat.addContext("",Files.createTempDirectory(Path.of("target"),"phase4-web-").toAbsolutePath().toString());
        web=new GenericWebApplicationContext();web.setServletContext(context.getServletContext());
        new AnnotatedBeanDefinitionReader(web).register(WebConfig.class);
        web.registerBean("passwordLogin",PasswordLoginController.class,()->new PasswordLoginController(service,sessions,fixture.clock));
        var creationWriter=transactional(fixture.writer(fixture.clock));
        web.registerBean("passwordStatus",ApplicantPasswordController.class,()->new ApplicantPasswordController(
            new ApplicantPasswordService(new PasswordCreationConfiguration.PasswordCreationFeature(true),creationWriter,new ApplicantPasswordPolicy(),value->{},new PasswordCreationConfiguration().applicantPasswordEncoder()),sessions));
        web.registerBean("session",ApplicantLoginController.class,()->new ApplicantLoginController(fixture.applicants,sessions,mock(ApplicantOnboardingSessionService.class),mock(ApplicantAuthChallengeService.class),fixture.memberships,new MembershipActivationPolicy(),fixture.orders));
        additionalBeans.accept(web);
        web.refresh();
        var servlet=Tomcat.addServlet(context,"phase4",new DispatcherServlet(web));servlet.setLoadOnStartup(1);context.addServletMappingDecoded("/","phase4");
        addFilter(context,"origin",new ApplicantRequestSecurityFilter(
            new com.zaylope.registration.config.CorsOriginPolicy(
                "http://localhost:5173", "", "https://*.vercel.app", true, false)));
        addFilter(context,"session",new ApplicantSessionFilter(sessions,new ApplicantSessionProperties("TEST_SESSION",Duration.ofMinutes(30),false),
            new tools.jackson.databind.ObjectMapper(),fixture.credentials,new PasswordCreationConfiguration.PasswordCreationFeature(true)));
        tomcat.start();origin="http://127.0.0.1:"+tomcat.getConnector().getLocalPort();
    }
    void addFilter(org.apache.catalina.Context context,String name,jakarta.servlet.Filter filter){
        var definition=new FilterDef();definition.setFilterName(name);definition.setFilter(filter);context.addFilterDef(definition);
        var mapping=new FilterMap();mapping.setFilterName(name);mapping.addURLPattern("/*");context.addFilterMap(mapping);
    }
    Applicant member(boolean credential,boolean email,boolean mobile){
        return fixture.tx.execute(s->{long n=++memberSequence;var a=new Applicant("Password fixture", "+9198765"+String.format("%05d",n),"phase4"+n+"@example.dev");
            if(email)a.markEmailVerified(PasswordCreationMySqlTest.NOW,Applicant.EMAIL_METHOD_OTP);if(mobile)a.markMobileVerified(PasswordCreationMySqlTest.NOW);
            a=fixture.applicants.saveAndFlush(a);if(credential)fixture.credentials.saveAndFlush(new ApplicantPasswordCredential(a.getApplicantId(),new PasswordCreationConfiguration().applicantPasswordEncoder().encode(passphrase),PasswordCreationMySqlTest.NOW));return a;});
    }
    HttpResponse<String> login(String identifier,String password,String cookie,boolean validOrigin)throws Exception {
        String body=new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("identifier",identifier,"password",password));
        var request=HttpRequest.newBuilder(URI.create(origin+"/api/v1/auth/password/login")).timeout(Duration.ofSeconds(15)).header("Content-Type","application/json")
            .header("X-Zaylope-Request","1").header("Origin",validOrigin?"http://localhost:5173":"https://invalid.example");
        if(cookie!=null)request.header("Cookie",cookie);return http.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    HttpResponse<String> get(String path,String cookie)throws Exception {
        var request=HttpRequest.newBuilder(URI.create(origin+path)).GET().timeout(Duration.ofSeconds(10));if(cookie!=null)request.header("Cookie",cookie);
        return http.send(request.build(),HttpResponse.BodyHandlers.ofString());
    }
    String cookie(HttpResponse<String> response){return response.headers().allValues("set-cookie").stream().filter(v->v.startsWith("TEST_SESSION=")).findFirst().orElseThrow().split(";",2)[0];}
    @Test void realHttpLoginCookiePrivateStatusRotationLogoutAndPrivacy() throws Exception {
        var a=member(true,true,true);String previous=sessions.createFor(a,ApplicantSessionScope.AUTHENTICATED);
        var good=login(a.getEmail(),passphrase,"TEST_SESSION="+previous,true);assertEquals(200,good.statusCode());assertTrue(good.body().contains("\"authenticated\":true"));assertTrue(good.body().contains("PAYMENT"));
        assertFalse(good.body().contains("argon2"));assertFalse(good.body().contains("TEST_SESSION"));assertTrue(good.headers().firstValue("cache-control").orElseThrow().contains("no-store"));
        assertTrue(good.headers().allValues("set-cookie").stream().anyMatch(v->v.contains("HttpOnly")&&v.contains("SameSite=Lax")));
        assertTrue(sessions.findActiveSession(previous).isEmpty());String current=cookie(good);
        assertEquals(200,get("/api/v1/applicants/me/password/status",current).statusCode());
        assertEquals(401,get("/api/v1/applicants/me/password/status",null).statusCode());
        assertEquals(403,login(a.getEmail(),passphrase,null,false).statusCode());
        var mobile=login(a.getMobileNumber(),passphrase,current,true);assertEquals(200,mobile.statusCode());
        var noPassword=member(false,true,false);var secondary=member(true,false,true);var unverifiedMobile=member(true,true,false);
        var missing=login(noPassword.getEmail(),passphrase,null,true);long started=System.nanoTime();var unknown=login("unknown-phase4@example.dev",passphrase,null,true);
        assertTrue(System.nanoTime()-started>=390_000_000L);
        var wrong=login(a.getEmail(),"wrong fixture long phrase",null,true);var unverified=login(secondary.getEmail(),passphrase,null,true);
        var unverifiedPhone=login(unverifiedMobile.getMobileNumber(),passphrase,null,true);
        for(var failure:List.of(missing,unknown,wrong,unverified,unverifiedPhone)){assertEquals(401,failure.statusCode());assertEquals(unknown.body(),failure.body());assertTrue(failure.headers().allValues("set-cookie").isEmpty());}
        assertFalse(fixture.applicants.findById(secondary.getApplicantId()).orElseThrow().isTrustedEmailVerified());
        assertFalse(fixture.applicants.findById(unverifiedMobile.getApplicantId()).orElseThrow().isMobileVerified());
        var logout=HttpRequest.newBuilder(URI.create(origin+"/api/v1/auth/logout")).header("X-Zaylope-Request","1").header("Origin","http://localhost:5173").header("Cookie",cookie(mobile)).POST(HttpRequest.BodyPublishers.ofString("{}")).build();
        assertEquals(204,http.send(logout,HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(401,get("/api/v1/applicants/me/password/status",cookie(mobile)).statusCode());
        assertEquals(200,login(a.getMobileNumber(),passphrase,null,true).statusCode());
        Files.writeString(Path.of("target/phase4-http-evidence.json"),"{\"transport\":\"real loopback Tomcat HTTP\",\"database\":\"fresh isolated MySQL\",\"login\":200,\"privateWithoutCookie\":401,\"foreignOrigin\":403,\"logout\":204,\"sameFailureForUnknownWrongMissingUnverified\":true,\"secretsRecorded\":false}");
    }
    @Test void verifiedEmailOwnerAuthenticatesDespiteAnUnverifiedDuplicate() throws Exception {
        var applicants=fixture.tx.execute(status->{
            long n=++memberSequence;String email="duplicate-owner"+n+"@example.dev";
            long duplicateSequence=++memberSequence;
            var owner=new Applicant("Verified owner","+9198765"+String.format("%05d",n),email);
            owner.markEmailVerified(PasswordCreationMySqlTest.NOW,Applicant.EMAIL_METHOD_OTP);
            owner=fixture.applicants.saveAndFlush(owner);
            fixture.credentials.saveAndFlush(new ApplicantPasswordCredential(owner.getApplicantId(),
                new PasswordCreationConfiguration().applicantPasswordEncoder().encode(passphrase),PasswordCreationMySqlTest.NOW));
            var duplicate=new Applicant("Unverified duplicate","+9198765"+String.format("%05d",duplicateSequence),email);
            duplicate=fixture.applicants.saveAndFlush(duplicate);
            return List.of(owner,duplicate);
        });
        var response=login(applicants.get(0).getEmail(),passphrase,null,true);
        assertEquals(200,response.statusCode());
        String token=cookie(response).substring("TEST_SESSION=".length());
        assertEquals(applicants.get(0).getApplicantId(),sessions.findActiveSession(token).orElseThrow().applicantId());
        assertTrue(fixture.credentials.existsByApplicantId(applicants.get(0).getApplicantId()));
        assertFalse(fixture.credentials.existsByApplicantId(applicants.get(1).getApplicantId()));
        assertNotEquals(applicants.get(0).getApplicantId(),applicants.get(1).getApplicantId());
        assertFalse(fixture.applicants.findById(applicants.get(1).getApplicantId()).orElseThrow().isTrustedEmailVerified());
    }
    @Test void durableAccountAndIpLimitsExpireAndSurviveNewGuardInstances(){
        var a=member(false,true,false);String alias=a.getEmail();
        for(int i=0;i<5;i++)abuse.beforeLookup(alias,"budget-ip");
        assertEquals(429,assertThrows(PasswordLoginException.class,()->abuse.beforeLookup(alias,"budget-ip")).status.value());
        var props=new VerificationProperties(true,true,"fixture-only-hmac-key-with-at-least-32-bytes",Duration.ofMinutes(5),Duration.ofSeconds(30),Duration.ofMinutes(15),5,5);
        var later=transactional(new PasswordLoginAbuseGuard(fixture.jdbc,new ApplicantOtpHasher(props),Clock.offset(fixture.clock,Duration.ofMinutes(15))));
        assertDoesNotThrow(()->later.beforeLookup(alias,"budget-ip"));
        for(int i=0;i<5;i++)abuse.account(a.getApplicantId());assertThrows(PasswordLoginException.class,()->abuse.account(a.getApplicantId()));
        for(int i=0;i<30;i++)abuse.beforeLookup("ipfixture"+i+"@example.dev","shared-ip");
        assertThrows(PasswordLoginException.class,()->abuse.beforeLookup("next@example.dev","shared-ip"));
    }
    @Test void realHttpThrottleReturnsSafeRetryWithoutCookie()throws Exception {
        for(int i=0;i<5;i++)assertEquals(401,login("http-limit@example.dev",passphrase,null,true).statusCode());
        var blocked=login("http-limit@example.dev",passphrase,null,true);
        assertEquals(429,blocked.statusCode());assertEquals("900",blocked.headers().firstValue("retry-after").orElseThrow());
        assertTrue(blocked.body().contains("retryAvailableAt"));assertFalse(blocked.body().contains("http-limit"));assertTrue(blocked.headers().allValues("set-cookie").isEmpty());
        var escalated=login("http-limit@example.dev",passphrase,null,true);
        assertEquals(429,escalated.statusCode());assertEquals("1800",escalated.headers().firstValue("retry-after").orElseThrow());
        var capped=login("http-limit@example.dev",passphrase,null,true);
        assertEquals(429,capped.statusCode());assertEquals("3600",capped.headers().firstValue("retry-after").orElseThrow());
        var stillCapped=login("http-limit@example.dev",passphrase,null,true);
        assertEquals(429,stillCapped.statusCode());assertEquals("3600",stillCapped.headers().firstValue("retry-after").orElseThrow());
        fixture.clock.advance(Duration.ofMinutes(60));
        assertEquals(401,login("http-limit@example.dev",passphrase,null,true).statusCode());
    }
    @Test void concurrentLoginAndCredentialVersionRecheck() throws Exception {
        var a=member(true,true,false);var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try {
            var first=pool.submit(()->{start.await();return service.login(a.getEmail(),passphrase,"concurrent-1",null);});
            var second=pool.submit(()->{start.await();return service.login(a.getEmail(),passphrase,"concurrent-2",null);});start.countDown();
            assertNotEquals(first.get(20,TimeUnit.SECONDS).token(),second.get(20,TimeUnit.SECONDS).token());
        }finally{pool.shutdownNow();}
        var credential=fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow();
        assertThrows(PasswordLoginException.class,()->writer.finish(a.getApplicantId(),a.getEmail(),credential.encodedForVerification(),2,null));
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_password_credentials WHERE applicant_id=?",Integer.class,a.getApplicantId()));
    }
    @Test void restrictedAndConcurrentCredentialCreationCannotMintImproperSession()throws Exception {
        var restricted=member(true,true,false);fixture.tx.executeWithoutResult(s->{var a=fixture.applicants.findByIdForUpdate(restricted.getApplicantId()).orElseThrow();a.markRejected("fixture",PasswordCreationMySqlTest.NOW);});
        assertThrows(PasswordLoginException.class,()->service.login(restricted.getEmail(),passphrase,"restricted-ip",null));
        assertEquals(403,login(restricted.getEmail(),passphrase,null,true).statusCode());
        assertEquals(0,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=?",Integer.class,restricted.getApplicantId()));
        var enrolled=member(false,true,false);var p=new ApplicantSessionPrincipal(enrolled.getApplicantId(),ApplicantSessionScope.AUTHENTICATED,sessions.createFor(enrolled,ApplicantSessionScope.AUTHENTICATED));
        String encoded=new PasswordCreationConfiguration().applicantPasswordEncoder().encode(passphrase);
        assertEquals(401,login(enrolled.getEmail(),passphrase,null,true).statusCode());
        var bypass=get("/api/v1/applicants/me/payments/create-order","TEST_SESSION="+p.sessionToken());
        assertEquals(403,bypass.statusCode());assertTrue(bypass.body().contains("PASSWORD_SETUP_REQUIRED"));
        var request=HttpRequest.newBuilder(URI.create(origin+"/api/v1/applicants/me/password")).header("X-Zaylope-Request","1").header("Origin","http://localhost:5173")
            .header("Content-Type","application/json").header("Cookie","TEST_SESSION="+p.sessionToken()).POST(HttpRequest.BodyPublishers.ofString(new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("password",passphrase)))).build();
        assertEquals(201,http.send(request,HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals("PAYMENT",service.login(enrolled.getEmail(),passphrase,"created-ip",null).eligibleStep());
        assertThrows(PasswordCreationException.class,()->fixture.tx.execute(s->fixture.writer(fixture.clock).create(p,encoded)));
    }
    @Test void credentialEnrollmentRacingLoginHasNoDuplicateOrUnverifiedSuccess()throws Exception {
        var a=member(false,true,false);var principal=new ApplicantSessionPrincipal(a.getApplicantId(),ApplicantSessionScope.AUTHENTICATED,sessions.createFor(a,ApplicantSessionScope.AUTHENTICATED));
        var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);String encoded=new PasswordCreationConfiguration().applicantPasswordEncoder().encode(passphrase);
        try {
            var creation=pool.submit(()->{start.await();return fixture.tx.execute(s->fixture.writer(fixture.clock).create(principal,encoded));});
            var login=pool.submit(()->{start.await();try{return service.login(a.getEmail(),passphrase,"enrollment-race",null).eligibleStep();}catch(PasswordLoginException unavailable){assertEquals(401,unavailable.status.value());return "RETRY";}});
            start.countDown();creation.get(20,TimeUnit.SECONDS);assertTrue(Set.of("PAYMENT","RETRY").contains(login.get(20,TimeUnit.SECONDS)));
            assertEquals("PAYMENT",service.login(a.getEmail(),passphrase,"enrollment-retry",null).eligibleStep());
            assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_password_credentials WHERE applicant_id=?",Integer.class,a.getApplicantId()));
        }finally{pool.shutdownNow();}
    }
    @Test void actualMembershipAndPendingOrderDetermineHttpDestination()throws Exception {
        var active=member(true,true,false);
        fixture.tx.executeWithoutResult(s->{
            var a=fixture.applicants.findByIdForUpdate(active.getApplicantId()).orElseThrow();a.markPaymentPaid();a.markRegistrationSubmitted(PasswordCreationMySqlTest.NOW);
            fixture.memberships.saveAndFlush(new AffiliateMembership(a.getApplicantId(),"FIXTURE-AFF-"+a.getApplicantId(),"FIXTURE-REF-"+a.getApplicantId(),null,PasswordCreationMySqlTest.NOW));
        });
        var dashboard=login(active.getEmail(),passphrase,null,true);assertEquals(200,dashboard.statusCode());assertTrue(dashboard.body().contains("DASHBOARD"));
        var restored=get("/api/v1/auth/session",cookie(dashboard));assertEquals(200,restored.statusCode());assertTrue(restored.body().contains("\"canAccessDashboard\":true"));
        var pending=member(true,true,false);
        fixture.tx.executeWithoutResult(s->fixture.orders.saveAndFlush(new com.zaylope.registration.payment.PaymentOrder(pending.getApplicantId(),"fixture-order-"+pending.getApplicantId(),59900L,"INR","fixture-receipt-"+pending.getApplicantId())));
        var payment=login(pending.getEmail(),passphrase,null,true);assertEquals(200,payment.statusCode());assertTrue(payment.body().contains("PAYMENT_STATUS"));
    }
    @Test void failedAuditRollsBackSessionRotation(){
        var a=member(true,true,false);String previous=sessions.createFor(a,ApplicantSessionScope.AUTHENTICATED);
        var brokenJdbc=mock(org.springframework.jdbc.core.JdbcTemplate.class);
        when(brokenJdbc.update(anyString(),any(Object[].class))).thenThrow(new IllegalStateException("Fixture audit failure"));
        var broken=transactional(new PasswordLoginWriter(fixture.applicants,fixture.credentials,identity,fixture.memberships,new MembershipActivationPolicy(),fixture.orders,sessions,brokenJdbc,fixture.clock));
        var credential=fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow();
        assertThrows(IllegalStateException.class,()->broken.finish(a.getApplicantId(),a.getEmail(),credential.encodedForVerification(),1,previous));
        assertTrue(sessions.findActiveSession(previous).isPresent());
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=? AND revoked_at IS NULL",Integer.class,a.getApplicantId()));
    }
    @AfterAll void close() throws Exception {if(tomcat!=null){tomcat.stop();tomcat.destroy();}if(web!=null)web.close();fixture.close();}
}
