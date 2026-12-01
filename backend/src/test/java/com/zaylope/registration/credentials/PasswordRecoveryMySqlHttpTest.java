package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.auth.*;
import com.zaylope.registration.config.*;
import com.zaylope.registration.session.*;
import com.zaylope.registration.verification.*;
import com.zaylope.registration.common.exception.GlobalExceptionHandler;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import com.zaylope.registration.email.BrevoEmailService;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="PHASE5_MYSQL_TEST",matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PasswordRecoveryMySqlHttpTest {
    final PasswordLoginMySqlHttpTest http=new PasswordLoginMySqlHttpTest();
    final PasswordCreationMySqlTest fixture=http.fixture;
    ApplicantAuthChallengeRepository challenges;ApplicantAuthChallengeService otp;
    PasswordRecoveryWriter writer;PasswordRecoveryService recovery;
    EmailOtpDelivery email;MobileOtpDelivery mobile;DevelopmentOtpDelivery developmentOtpDelivery;
    final BrevoEmailService mail=mock(BrevoEmailService.class);
    final Map<String,String> codes=new ConcurrentHashMap<>();
    final AtomicBoolean screeningDown=new AtomicBoolean();
    final String replacement="fixture renewed password river phrase";
    ApplicantOtpHasher hasher;
    ch.qos.logback.classic.Logger developmentOtpLogger;
    ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> developmentOtpLogs;
    boolean developmentOtpLoggerAdditive;
    final List<String> sanitizedOtpEvidence=new CopyOnWriteArrayList<>();
    @Configuration @EnableAsync @EnableTransactionManagement(proxyTargetClass=true) static class Events {}
    @BeforeAll void prepare()throws Exception {
        http.prepare("zaylope_phase5_test_",web->{
            challenges=new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(
                org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(fixture.factory.getObject())).getRepository(ApplicantAuthChallengeRepository.class);
            boolean browserRun="true".equals(System.getenv("PHASE_B_BROWSER_TEST"));
            var properties=new VerificationProperties(browserRun,true,"fixture-only-hmac-key-with-at-least-32-bytes",Duration.ofMinutes(5),Duration.ofSeconds(30),Duration.ofMinutes(15),5,5);
            hasher=new ApplicantOtpHasher(properties);
            var otpAbuse=http.transactional(new OtpAbuseGuard(fixture.jdbc,hasher,properties,fixture.clock,15,100,200));
            if(browserRun){
                developmentOtpLogger=(ch.qos.logback.classic.Logger)org.slf4j.LoggerFactory.getLogger(DevelopmentOtpDelivery.class);
                developmentOtpLoggerAdditive=developmentOtpLogger.isAdditive();
                developmentOtpLogger.setAdditive(false);
                developmentOtpLogs=new ch.qos.logback.core.read.ListAppender<>();
                developmentOtpLogs.start();
                developmentOtpLogger.addAppender(developmentOtpLogs);
                developmentOtpDelivery=new DevelopmentOtpDelivery(fixture.clock,true);
                mobile=developmentOtpDelivery;
                email=developmentOtpDelivery;
            } else {
                email=mock(EmailOtpDelivery.class);
                mobile=mock(MobileOtpDelivery.class);
                doAnswer(call->{codes.put(call.getArgument(0),call.getArgument(1));return null;}).when(email).sendCode(anyString(),anyString());
                doAnswer(call->{codes.put(call.getArgument(0),call.getArgument(1));return null;}).when(mobile).sendCode(anyString(),anyString());
            }
            ApplicationEventPublisher publisher=web::publishEvent;
            var actualOtp=new ApplicantAuthChallengeService(fixture.applicants,fixture.memberships,new com.zaylope.registration.affiliate.MembershipActivationPolicy(),challenges,publisher,properties,mobile,email,hasher,otpAbuse,http.sessions,fixture.clock);
            actualOtp.configurePasswordRecovery(http.identity,fixture.credentials,http.abuse);otp=http.transactional(actualOtp);
            web.registerBean("session",ApplicantLoginController.class,()->new ApplicantLoginController(fixture.applicants,http.sessions,org.mockito.Mockito.mock(ApplicantOnboardingSessionService.class),otp,fixture.memberships,new com.zaylope.registration.affiliate.MembershipActivationPolicy(),fixture.orders));
            writer=http.transactional(new PasswordRecoveryWriter(otp,challenges,fixture.applicants,fixture.credentials,http.transactional(fixture.writer(fixture.clock)),fixture.sessionRows,http.sessions,hasher,fixture.jdbc,publisher,fixture.clock));
            recovery=new PasswordRecoveryService(new PasswordRecoveryConfiguration.Feature(true),otp,writer,http.transactional(fixture.writer(fixture.clock)),fixture.credentials,http.abuse,
                new ApplicantPasswordPolicy(),value->{if(screeningDown.get())throw new PasswordCreationException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"PASSWORD_SCREENING_UNAVAILABLE","Unavailable");},new PasswordCreationConfiguration().applicantPasswordEncoder());
            new AnnotatedBeanDefinitionReader(web).register(Events.class);
            web.registerBean("transactionManager",org.springframework.transaction.PlatformTransactionManager.class,()->fixture.tx.getTransactionManager());
            web.registerBean("loginOtpExecutor",java.util.concurrent.Executor.class,()->new org.springframework.core.task.SyncTaskExecutor());
            web.registerBean("recovery",PasswordRecoveryController.class,()->new PasswordRecoveryController(recovery,http.sessions,new ApplicantSessionProperties("TEST_SESSION",Duration.ofMinutes(30),false)));
            web.registerBean("errors",GlobalExceptionHandler.class,GlobalExceptionHandler::new);
            web.registerBean("otpDelivery",LoginOtpDeliveryDispatcher.class,()->new LoginOtpDeliveryDispatcher(http.transactional(new LoginOtpDeliveryStateService(challenges,fixture.clock)),mobile,email,fixture.clock));
            if(browserRun){
                fixture.jdbc.execute("CREATE TABLE `applicant_verification_codes` LIKE `zaylope`.`applicant_verification_codes`");
                var contactCodes=new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(
                    org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(fixture.factory.getObject()))
                        .getRepository(ApplicantVerificationCodeRepository.class);
                var contactService=new ApplicantVerificationService(fixture.applicants,contactCodes,properties,mobile,email,hasher,
                    fixture.clock,otpAbuse,null,new RegistrationProperties(Duration.ofMinutes(30)));
                contactService.configureContactValidation(mock(com.zaylope.registration.common.validation.EmailContactPolicy.class),
                    mock(com.zaylope.registration.common.validation.EmailDomainValidator.class),fixture.tx.getTransactionManager(),
                    challenges,publisher);
                var contactStates=http.transactional(new ContactOtpDeliveryStateService(contactCodes,hasher,fixture.clock));
                web.registerBean("contactOtpDelivery",ContactOtpDeliveryDispatcher.class,
                    ()->new ContactOtpDeliveryDispatcher(contactStates,mobile,email,fixture.clock));
                web.registerBean("verification",ApplicantVerificationController.class,
                    ()->new ApplicantVerificationController(http.transactional(contactService),http.sessions,fixture.applicants));
            }
            when(mail.isConfigured()).thenReturn(true);
            var providers=new StaticListableBeanFactory();providers.addBean("mail",mail);
            web.registerBean("notices",PasswordSecurityNotifier.class,()->new PasswordSecurityNotifier(fixture.applicants,providers.getBeanProvider(BrevoEmailService.class),fixture.jdbc,fixture.clock,true,false));
        });
    }
    HttpResponse<String> post(String path,Map<String,?>body,String cookie)throws Exception{
        var request=HttpRequest.newBuilder(URI.create(http.origin+path)).timeout(Duration.ofSeconds(25)).header("Content-Type","application/json")
            .header("Origin","http://localhost:5173").header("X-Zaylope-Request","1");if(cookie!=null)request.header("Cookie",cookie);
        return http.http.send(request.POST(HttpRequest.BodyPublishers.ofString(new tools.jackson.databind.ObjectMapper().writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
    }
    Map<String,Object> json(HttpResponse<String>response){return new tools.jackson.databind.ObjectMapper().readValue(response.body(),new tools.jackson.core.type.TypeReference<Map<String,Object>>(){});}
    String codeFor(String destination) {
        if(developmentOtpDelivery!=null) return developmentOtpDelivery.peekLatestForTesting(destination).map(DevelopmentOtpDelivery.CapturedOtp::code).orElse(null);
        return codes.get(destination);
    }
    String issuance(Applicant applicant)throws Exception {
        var requested=post("/api/v1/auth/password/reset/request",Map.of("identifier",applicant.getEmail()),null);assertEquals(200,requested.statusCode());return(String)json(requested).get("challengeId");
    }
    String authorize(Applicant applicant)throws Exception {
        String issuance=issuance(applicant);assertNotNull(codeFor(applicant.getEmail()));
        var verified=post("/api/v1/auth/password/reset/verify",Map.of("identifier",applicant.getEmail(),"challengeId",issuance,"code",codeFor(applicant.getEmail())),null);
        assertEquals(200,verified.statusCode());assertFalse(verified.body().contains("token"));assertFalse(verified.body().contains("TEST_SESSION"));
        return verified.headers().allValues("set-cookie").stream().filter(c->c.startsWith("ZAYLOPE_PASSWORD_RESET=")).findFirst().orElseThrow().split(";",2)[0];
    }
    private void assertMockOtpLogged(String channel,String purpose,String code) {
        assertNotNull(developmentOtpLogs,"console mock logging is enabled only for the isolated browser fixture");
        assertTrue(developmentOtpLogs.list.stream().map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                .anyMatch(message->message.contains("channel="+channel)&&message.contains("purpose="+purpose)&&message.contains("code="+code)),
                "mock adapter log did not contain the expected channel and purpose");
        sanitizedOtpEvidence.add("channel="+channel+" purpose="+purpose+" recipient=[MASKED] code=[REDACTED]");
    }

    @Test @EnabledIfEnvironmentVariable(named="PHASE_B_BROWSER_TEST",matches="true")
    void registrationMobileVerificationUsesTheRestrictedMockAdapterOverHttp()throws Exception {
        var applicant=http.member(false,false,false);
        String session=http.sessions.createFor(applicant,ApplicantSessionScope.ONBOARDING);
        var sent=post("/api/v1/applicants/me/verification/mobile/send",Map.of(),"TEST_SESSION="+session);
        assertEquals(200,sent.statusCode());
        String code=codeFor(applicant.getMobileNumber());
        assertNotNull(code);
        assertFalse(sent.body().contains(code));
        assertMockOtpLogged("MOBILE","CONTACT_VERIFICATION",code);

        var verified=post("/api/v1/applicants/me/verification/mobile/verify",Map.of("code",code),"TEST_SESSION="+session);
        assertEquals(200,verified.statusCode());
        assertTrue(Boolean.TRUE.equals(json(verified).get("mobileVerified")));
        assertTrue(fixture.applicants.findById(applicant.getApplicantId()).orElseThrow().isMobileVerified());
    }

    @Test @EnabledIfEnvironmentVariable(named="PHASE_B_BROWSER_TEST",matches="true")
    void verifiedMobileMockSupportsOtpLoginAndPasswordRecoveryOverHttp()throws Exception {
        var applicant=http.member(true,false,true);
        try {
            String nationalMobile=applicant.getMobileNumber().substring(3);
            var loginRequest=post("/api/v1/auth/login/otp/request",Map.of("identifier",nationalMobile),null);
            assertEquals(200,loginRequest.statusCode());
            String loginCode=codeFor(applicant.getMobileNumber());
            assertNotNull(loginCode);
            assertFalse(loginRequest.body().contains(loginCode));
            assertMockOtpLogged("MOBILE","LOGIN",loginCode);

            var login=post("/api/v1/auth/login/otp/verify",Map.of("identifier",nationalMobile,
                    "challengeId",json(loginRequest).get("challengeId"),"code",loginCode),null);
            assertEquals(200,login.statusCode());
            String session=http.cookie(login);
            assertEquals(applicant.getApplicantId(),http.sessions.findActiveSession(session.substring("TEST_SESSION=".length()))
                    .orElseThrow().applicantId());
            var eligibility=json(http.get("/api/v1/auth/session",session));
            assertEquals(Boolean.FALSE,eligibility.get("canAccessDashboard"));

            fixture.clock.advance(Duration.ofSeconds(31));
            var recoveryRequest=post("/api/v1/auth/password/reset/request",Map.of("identifier",nationalMobile),null);
            assertEquals(200,recoveryRequest.statusCode());
            String recoveryCode=codeFor(applicant.getMobileNumber());
            assertNotNull(recoveryCode);
            assertFalse(recoveryRequest.body().contains(recoveryCode));
            assertMockOtpLogged("MOBILE","PASSWORD_RESET",recoveryCode);

            var proof=post("/api/v1/auth/password/reset/verify",Map.of("identifier",nationalMobile,
                    "challengeId",json(recoveryRequest).get("challengeId"),"code",recoveryCode),null);
            assertEquals(200,proof.statusCode());
            String grant=proof.headers().allValues("set-cookie").stream()
                    .filter(cookie->cookie.startsWith("ZAYLOPE_PASSWORD_RESET=")).findFirst().orElseThrow().split(";",2)[0];
            assertEquals(200,http.get("/api/v1/auth/password/reset/status",grant).statusCode());
            assertEquals(200,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode());
            assertEquals(401,http.login(applicant.getMobileNumber(),http.passphrase,null,true).statusCode());
            assertEquals(200,http.login(applicant.getMobileNumber(),replacement,null,true).statusCode());
        } finally {
            fixture.clock.reset();
        }
    }
    String session(Applicant a){return "TEST_SESSION="+http.sessions.createFor(a,ApplicantSessionScope.AUTHENTICATED);}
    @Test void unknownNoPasswordAndUnverifiedContactHaveSameGenericResponse()throws Exception {
        var known=http.member(true,true,false);var noPassword=http.member(false,true,false);var secondary=http.member(true,false,true);
        var responses=new ArrayList<Map<String,Object>>();
        for(String identifier:List.of(known.getEmail(),noPassword.getEmail(),secondary.getEmail(),"unknown-recovery@example.dev")){
            var result=post("/api/v1/auth/password/reset/request",Map.of("identifier",identifier),null);assertEquals(200,result.statusCode());
            var body=json(result);assertFalse(body.containsKey("configured"));assertFalse(body.containsKey("destination"));assertFalse(result.body().contains(identifier));body.remove("challengeId");responses.add(body);
        }
        assertEquals(responses.getFirst(),responses.get(1));assertEquals(responses.getFirst(),responses.get(2));assertEquals(responses.getFirst(),responses.get(3));
        assertNotNull(codeFor(known.getEmail()));assertNull(codeFor(noPassword.getEmail()));assertNull(codeFor(secondary.getEmail()));
        if(developmentOtpDelivery==null)clearInvocations(mobile);
        var sms=post("/api/v1/auth/password/reset/request",Map.of("identifier",secondary.getMobileNumber()),null);
        if("true".equals(System.getenv("PHASE_B_BROWSER_TEST"))){assertEquals(200,sms.statusCode());assertNotNull(codeFor(secondary.getMobileNumber()));}
        else{assertEquals(503,sms.statusCode());verifyNoInteractions(mobile);}
    }
    @Test void actualHttpResetRevokesSessionsAndOldPasswordAndDoesNotAuthenticate()throws Exception {
        var a=http.member(true,true,false);String old=session(a);String grant=authorize(a);
        assertEquals(200,http.get("/api/v1/auth/password/reset/status",grant).statusCode());
        assertTrue(http.sessions.findActiveSession(old.substring("TEST_SESSION=".length())).isPresent());
        var result=post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement,"applicantId",99999),grant);
        assertEquals(200,result.statusCode());assertTrue(Boolean.TRUE.equals(json(result).get("updated")));assertFalse(result.body().contains("authenticated"));
        assertTrue(result.headers().allValues("set-cookie").stream().filter(c->c.startsWith("TEST_SESSION=")).allMatch(c->c.contains("Max-Age=0")));
        assertTrue(http.sessions.findActiveSession(old.substring("TEST_SESSION=".length())).isEmpty());
        assertEquals(401,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode());
        assertEquals(401,http.login(a.getEmail(),http.passphrase,null,true).statusCode());assertEquals(200,http.login(a.getEmail(),replacement,null,true).statusCode());
        assertEquals(2,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        Files.writeString(Path.of("target/phase5-http-evidence.json"),"{\"transport\":\"real loopback Tomcat HTTP\",\"database\":\"fresh isolated MySQL\",\"recoveryRequest\":200,\"trustedOtpVerification\":200,\"reset\":200,\"replay\":401,\"oldPasswordLogin\":401,\"newPasswordLogin\":200,\"automaticAuthentication\":false,\"externalProviders\":\"mocked\",\"secretsRecorded\":false}");
    }
    @Test void invalidOtpLocksAtFiveAndCooldownCannotBeBypassed()throws Exception {
        var a=http.member(true,true,false);String id=issuance(a);String wrong="000000".equals(codeFor(a.getEmail()))?"111111":"000000";
        for(int i=1;i<=5;i++)assertEquals(i<5?400:429,post("/api/v1/auth/password/reset/verify",Map.of("identifier",a.getEmail(),"challengeId",id,"code",wrong),null).statusCode());
        assertEquals(429,post("/api/v1/auth/password/reset/verify",Map.of("identifier",a.getEmail(),"challengeId",id,"code",codeFor(a.getEmail())),null).statusCode());
        assertEquals(429,post("/api/v1/auth/password/reset/request",Map.of("identifier",a.getEmail()),null).statusCode());
    }
    @Test void crossPurposeCrossContactExpiredAndReplayedOtpFail()throws Exception {
        var a=http.member(true,true,false);String id=issuance(a);String code=codeFor(a.getEmail());
        assertEquals(400,post("/api/v1/auth/password/reset/verify",Map.of("identifier","different@example.dev","challengeId",id,"code",code),null).statusCode());
        assertThrows(com.zaylope.registration.common.exception.InvalidAuthChallengeException.class,()->otp.verifyLoginOtp(id,a.getEmail(),code,null));
        fixture.jdbc.update("UPDATE applicant_auth_challenges SET purpose='LOGIN' WHERE issuance_id=?",id);
        assertEquals(400,post("/api/v1/auth/password/reset/verify",Map.of("identifier",a.getEmail(),"challengeId",id,"code",code),null).statusCode());
        fixture.jdbc.update("UPDATE applicant_auth_challenges SET purpose='PASSWORD_RESET',expires_at=? WHERE issuance_id=?",java.sql.Timestamp.from(PasswordCreationMySqlTest.NOW.minusSeconds(1)),id);
        assertEquals(400,post("/api/v1/auth/password/reset/verify",Map.of("identifier",a.getEmail(),"challengeId",id,"code",code),null).statusCode());
        var b=http.member(true,true,false);String grant=authorize(b);
        String used=fixture.tx.execute(s->challenges.findByApplicantAndPurposeForUpdate(b.getApplicantId(),ApplicantAuthChallenge.Purpose.PASSWORD_RESET).orElseThrow().getIssuanceId());
        assertEquals(400,post("/api/v1/auth/password/reset/verify",Map.of("identifier",b.getEmail(),"challengeId",used,"code",codeFor(b.getEmail())),null).statusCode());
        String tampered=grant.substring(0,grant.length()-1)+(grant.endsWith("A")?"B":"A");
        assertEquals(401,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),tampered).statusCode());
    }
    @Test void expiredGrantAndMissingCookieCannotReset()throws Exception {
        var a=http.member(true,true,false);String grant=authorize(a);
        fixture.jdbc.update("UPDATE applicant_auth_challenges SET expires_at=? WHERE applicant_id=? AND purpose='PASSWORD_RESET_AUTH'",java.sql.Timestamp.from(PasswordCreationMySqlTest.NOW.minusSeconds(1)),a.getApplicantId());
        assertEquals(401,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode());
        assertEquals(401,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),null).statusCode());
        assertEquals(1,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
    }
    @Test void simultaneousConfirmHasOneWinner()throws Exception {
        var a=http.member(true,true,false);String grant=authorize(a);var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try{var calls=new ArrayList<Future<Integer>>();for(int i=0;i<2;i++)calls.add(pool.submit(()->{start.await();return post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode();}));
            start.countDown();var results=new ArrayList<Integer>();for(var call:calls)results.add(call.get(30,TimeUnit.SECONDS));Collections.sort(results);assertEquals(List.of(200,401),results);
            assertEquals(2,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        }finally{pool.shutdownNow();}
    }
    @Test void concurrentOtpConsumptionIssuesExactlyOneResetAuthorization()throws Exception {
        var a=http.member(true,true,false);String id=issuance(a);String code=codeFor(a.getEmail());
        var pool=Executors.newFixedThreadPool(3);var start=new CountDownLatch(1);
        try{var calls=new ArrayList<Future<Integer>>();for(int i=0;i<3;i++)calls.add(pool.submit(()->{start.await();return post("/api/v1/auth/password/reset/verify",Map.of("identifier",a.getEmail(),"challengeId",id,"code",code),null).statusCode();}));
            start.countDown();var results=new ArrayList<Integer>();for(var call:calls)results.add(call.get(30,TimeUnit.SECONDS));Collections.sort(results);assertEquals(List.of(200,400,400),results);
            assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_auth_challenges WHERE applicant_id=? AND purpose='PASSWORD_RESET_AUTH'",Integer.class,a.getApplicantId()));
        }finally{pool.shutdownNow();}
    }
    @Test void changeRejectsWrongCurrentReuseAndStaleSessionAndRevokesOthers()throws Exception {
        var a=http.member(true,true,false);var b=http.member(true,true,false);String active=session(a),other=session(a);String grant=authorize(a);
        var original=fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow();
        assertEquals(400,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword","fixture mismatch confirmation"),active).statusCode());
        assertEquals(original.versionForVerification(),fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        assertEquals(400,post("/api/v1/applicants/me/password/change",Map.of("currentPassword","wrong current password phrase","password",replacement,"confirmPassword",replacement),active).statusCode());
        assertEquals(400,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",http.passphrase,"confirmPassword",http.passphrase),active).statusCode());
        screeningDown.set(true);
        try{assertEquals(503,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),active).statusCode());}finally{screeningDown.set(false);}
        String stale=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        fixture.tx.executeWithoutResult(s->fixture.sessionRows.saveAndFlush(new ApplicantAccessSession(fixture.applicants.findById(a.getApplicantId()).orElseThrow(),ApplicantSessionService.hashToken(stale),ApplicantSessionScope.AUTHENTICATED,PasswordCreationMySqlTest.NOW.minusSeconds(360),PasswordCreationMySqlTest.NOW.plusSeconds(300))));
        assertEquals(428,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),"TEST_SESSION="+stale).statusCode());
        assertEquals(401,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),null).statusCode());
        var result=post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement,"applicantId",b.getApplicantId()),active);
        assertEquals(200,result.statusCode());
        assertTrue(result.headers().allValues("Set-Cookie").stream()
            .anyMatch(value->value.startsWith("TEST_SESSION=")&&value.contains("Max-Age=0")));
        assertEquals(401,http.get("/api/v1/applicants/me/password/status",active).statusCode());
        assertEquals(401,http.get("/api/v1/applicants/me/password/status",other).statusCode());
        assertEquals(401,http.get("/api/v1/auth/password/reset/status",grant).statusCode());
        assertEquals(0,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_access_sessions WHERE applicant_id=? AND revoked_at IS NULL",Integer.class,a.getApplicantId()));
        assertEquals(2,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        assertEquals(1,fixture.credentials.findByApplicantId(b.getApplicantId()).orElseThrow().versionForVerification());
    }
    @Test void resetAndLoginRaceNeverLeavesOldCredentialSessionActive()throws Exception {
        var a=http.member(true,true,false);String grant=authorize(a);var before=fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow();
        var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try{var login=pool.submit(()->{start.await();try{return http.service.login(a.getEmail(),http.passphrase,"reset-login-race",null).token();}catch(PasswordLoginException invalid){return null;}});
            var reset=pool.submit(()->{start.await();return post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode();});
            start.countDown();assertEquals(200,reset.get(30,TimeUnit.SECONDS));String oldToken=login.get(30,TimeUnit.SECONDS);if(oldToken!=null)assertTrue(http.sessions.findActiveSession(oldToken).isEmpty());
            assertThrows(PasswordLoginException.class,()->http.writer.finish(a.getApplicantId(),a.getEmail(),before.encodedForVerification(),before.versionForVerification(),null));
        }finally{pool.shutdownNow();}
    }
    @Test void passwordChangeRacingResetCommitsOnlyOneCredentialUpdate()throws Exception {
        var a=http.member(true,true,false);String active=session(a),grant=authorize(a);var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        try{var change=pool.submit(()->{start.await();return post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),active).statusCode();});
            var reset=pool.submit(()->{start.await();return post("/api/v1/auth/password/reset/confirm",Map.of("password","fixture alternate recovery phrase"),grant).statusCode();});
            start.countDown();var outcomes=new ArrayList<>(List.of(change.get(30,TimeUnit.SECONDS),reset.get(30,TimeUnit.SECONDS)));Collections.sort(outcomes);assertEquals(List.of(200,401),outcomes);
            assertEquals(2,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
            assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=? AND event_type IN ('PASSWORD_RESET','PASSWORD_CHANGED')",Integer.class,a.getApplicantId()));
        }finally{pool.shutdownNow();}
    }
    @Test void failedTransactionRollsBackCredentialGrantAndSessions()throws Exception {
        var a=http.member(true,true,false);String active=session(a),grant=authorize(a);String token=grant.substring(grant.indexOf('=')+1);
        var broken=mock(org.springframework.jdbc.core.JdbcTemplate.class);when(broken.update(anyString(),any(Object[].class))).thenThrow(new IllegalStateException("Fixture audit failure"));
        var failing=http.transactional(new PasswordRecoveryWriter(otp,challenges,fixture.applicants,fixture.credentials,http.transactional(fixture.writer(fixture.clock)),fixture.sessionRows,http.sessions,hasher,broken,http.web::publishEvent,fixture.clock));
        assertThrows(IllegalStateException.class,()->failing.reset(token,new PasswordCreationConfiguration().applicantPasswordEncoder().encode(replacement)));
        assertEquals(1,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());assertTrue(writer.resetState(token).authorized());
        assertEquals(200,http.get("/api/v1/applicants/me/password/status",active).statusCode());
    }
    @Test void notificationFailureDoesNotRollBackCommittedUpdate()throws Exception {
        var a=http.member(true,true,false);String grant=authorize(a);
        doThrow(new VerificationDeliveryUnavailableException(VerificationDeliveryUnavailableException.Reason.TEMPORARY_UNAVAILABLE)).when(mail).sendEmail(anyString(),anyString(),anyString());
        try{assertEquals(200,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode());}
        finally{reset(mail);when(mail.isConfigured()).thenReturn(true);}
        assertEquals(2,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=? AND event_type='PASSWORD_NOTICE_FAILED'",Integer.class,a.getApplicantId()));
    }
    @Test void resetPolicyAndScreeningFailurePreserveAuthorizationUntilValidUnicodeUpdate()throws Exception {
        var a=http.member(true,true,false);String grant=authorize(a);
        assertEquals(400,post("/api/v1/auth/password/reset/confirm",Map.of("password","short"),grant).statusCode());
        screeningDown.set(true);
        try{assertEquals(503,post("/api/v1/auth/password/reset/confirm",Map.of("password",replacement),grant).statusCode());}finally{screeningDown.set(false);}
        assertEquals(1,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().versionForVerification());
        String unicode="é".repeat(64)+" unique space ";
        assertEquals(200,post("/api/v1/auth/password/reset/confirm",Map.of("password",unicode),grant).statusCode());
        assertEquals(200,http.login(a.getEmail(),"e\u0301".repeat(64)+" unique space ",null,true).statusCode());
    }
    @Test void noPasswordChangeIsNotCredentialCreationAndMobileOnlyNoticeIsHonest()throws Exception {
        var none=http.member(false,true,false);
        var noCredentialChange=post("/api/v1/applicants/me/password/change",
            Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),session(none));
        assertEquals(403,noCredentialChange.statusCode());
        assertTrue(noCredentialChange.body().contains("PASSWORD_SETUP_REQUIRED"));
        assertFalse(fixture.credentials.existsByApplicantId(none.getApplicantId()));
        var phone=http.member(true,false,true);
        assertEquals(200,post("/api/v1/applicants/me/password/change",Map.of("currentPassword",http.passphrase,"password",replacement,"confirmPassword",replacement),session(phone)).statusCode());
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_security_events WHERE applicant_id=? AND event_type='PASSWORD_NOTICE_UNAVAILABLE'",Integer.class,phone.getApplicantId()));
    }
    @Test void databaseAvailabilityIntegrityAndConcurrentCreationThroughHttp()throws Exception{
        var a=http.member(false,true,true);String cookie=session(a);
        assertEquals(Boolean.FALSE,json(http.get("/api/v1/applicants/me/password/status",cookie)).get("configured"));
        assertEquals(401,http.get("/api/v1/applicants/me/password/status",null).statusCode());
        var ready=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(3);
        try{
            var futures=new ArrayList<Future<HttpResponse<String>>>();
            for(int i=0;i<3;i++)futures.add(pool.submit(()->{ready.await();return post("/api/v1/applicants/me/password",Map.of("password",replacement),cookie);}));
            ready.countDown();int winners=0;String rotated=null;
            for(var future:futures){var response=future.get(30,TimeUnit.SECONDS);if(response.statusCode()==201){winners++;rotated=http.cookie(response);}else assertTrue(Set.of(401,409,429).contains(response.statusCode()));}
            assertEquals(1,winners);assertNotNull(rotated);
            assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM applicant_password_credentials WHERE applicant_id=?",Integer.class,a.getApplicantId()));
            assertEquals(Boolean.TRUE,json(http.get("/api/v1/applicants/me/password/status",rotated)).get("configured"));
            var before=fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow();String original=before.encodedForVerification();
            assertTrue(before.isUsableForAuthentication());assertEquals(1,before.versionForVerification());
            assertEquals(409,post("/api/v1/applicants/me/password",Map.of("password","different fixture unique phrase"),rotated).statusCode());
            assertEquals(original,fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().encodedForVerification());
            assertEquals(200,http.login(a.getEmail(),replacement,null,true).statusCode());
            assertEquals(200,http.login(a.getMobileNumber(),replacement,null,true).statusCode());
            fixture.jdbc.update("UPDATE applicant_password_credentials SET password_hash='damaged' WHERE applicant_id=?",a.getApplicantId());
            // Existing rows must never be treated as a missing credential and overwritten by creation.
            String fresh=session(a);assertEquals(503,http.get("/api/v1/applicants/me/password/status",fresh).statusCode());
            assertEquals(503,post("/api/v1/applicants/me/password",Map.of("password",replacement),fresh).statusCode());
            var corrupt=http.login(a.getEmail(),replacement,null,true);var unknown=http.login("unknown-integrity@example.dev",replacement,null,true);
            assertEquals(401,corrupt.statusCode());assertEquals(unknown.body(),corrupt.body());
            assertEquals("damaged",fixture.credentials.findByApplicantId(a.getApplicantId()).orElseThrow().encodedForVerification());
        }finally{pool.shutdownNow();}
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND table_name='applicant_password_credentials' AND constraint_name='uk_applicant_password_owner' AND constraint_type='UNIQUE'",Integer.class));
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema=DATABASE() AND constraint_name='fk_applicant_password_owner' AND referenced_table_name='applicants'",Integer.class));
    }
    @Test void resentLoginOtpRetiresOldIssuanceAndSecondaryLookupStillRequiresTrustedEmail()throws Exception{
        var a=http.member(true,true,false);
        try{
            var first=post("/api/v1/auth/login/otp/request",Map.of("identifier",a.getMobileNumber()),null);assertEquals(200,first.statusCode());
            String oldId=(String)json(first).get("challengeId"),oldCode=codeFor(a.getEmail());assertNotNull(oldCode);assertNull(codeFor(a.getMobileNumber()));
            assertEquals(429,post("/api/v1/auth/login/otp/request",Map.of("identifier",a.getMobileNumber()),null).statusCode());
            fixture.clock.advance(Duration.ofSeconds(31));
            var resent=post("/api/v1/auth/login/otp/request",Map.of("identifier",a.getMobileNumber()),null);assertEquals(200,resent.statusCode());
            String newId=(String)json(resent).get("challengeId");assertNotEquals(oldId,newId);
            assertEquals(400,post("/api/v1/auth/login/otp/verify",Map.of("identifier",a.getMobileNumber(),"challengeId",oldId,"code",oldCode),null).statusCode());
            var valid=post("/api/v1/auth/login/otp/verify",Map.of("identifier",a.getMobileNumber(),"challengeId",newId,"code",codeFor(a.getEmail())),null);assertEquals(200,valid.statusCode());
            assertEquals(a.getApplicantId(),http.sessions.findActiveSession(http.cookie(valid).substring("TEST_SESSION=".length())).orElseThrow().applicantId());
            assertFalse(fixture.applicants.findById(a.getApplicantId()).orElseThrow().isMobileVerified());
            assertEquals(401,http.login(a.getMobileNumber(),http.passphrase,null,true).statusCode());
            assertEquals(200,http.login(a.getEmail(),http.passphrase,null,true).statusCode());
            assertEquals(400,post("/api/v1/auth/login/otp/verify",Map.of("identifier",a.getMobileNumber(),"challengeId",newId,"code",codeFor(a.getEmail())),null).statusCode());
        }finally{fixture.clock.reset();}
    }
    @Test @EnabledIfEnvironmentVariable(named="PHASE_B_BROWSER_TEST",matches="true")
    void approvedUiUsesRealHttpAndIsolatedCredentials()throws Exception{
        var create=http.member(false,true,true);var recover=http.member(true,true,true);
        var loginTarget=http.member(false,true,true);
        var noPasswordSignIn=http.member(false,true,true);var existingSignIn=http.member(true,true,true);
        var otpCases=new ArrayList<Map<String,Object>>();
        for(var target:List.of(noPasswordSignIn,existingSignIn,recover)){
            var issued=post("/api/v1/auth/login/otp/request",Map.of("identifier",target.getEmail()),null);assertEquals(200,issued.statusCode());
            otpCases.add(Map.of("identifier",target.getEmail(),"data",json(issued),"code",codeFor(target.getEmail()),
                "create",target==recover,"configured",target!=noPasswordSignIn));
        }
        var loginRequest=post("/api/v1/auth/login/otp/request",Map.of("identifier",loginTarget.getMobileNumber()),null);
        assertEquals(200,loginRequest.statusCode());var loginData=json(loginRequest);assertNotNull(codeFor(loginTarget.getMobileNumber()));
        fixture.clock.advance(Duration.ofSeconds(31)); // Cross-purpose sends share the real contact cooldown.
        String recoveryId=issuance(recover);assertNotNull(codeFor(recover.getEmail()));
        var input=new LinkedHashMap<String,Object>();input.put("origin",http.origin);input.put("createIdentifier",create.getEmail());input.put("createCookie",session(create));
        input.put("otpCases",otpCases);
        input.put("recoverIdentifier",recover.getEmail());input.put("recoveryId",recoveryId);input.put("recoveryCode",codeFor(recover.getEmail()));
        input.put("loginIdentifier",loginTarget.getMobileNumber());input.put("loginCode",codeFor(loginTarget.getMobileNumber()));input.put("loginData",loginData);
        var builder=new ProcessBuilder("node","../frontend/qa/unified-auth-http-check.cjs").redirectErrorStream(true)
            .redirectOutput(Path.of("target/password-availability-browser-http.log").toFile());
        String evidencePath=System.getenv("ZAYLOPE_AUTH_HTTP_EVIDENCE");
        builder.environment().put("ZAYLOPE_AUTH_HTTP_EVIDENCE",
            evidencePath==null||evidencePath.isBlank()?Path.of("target/password-recovery-http-evidence").toAbsolutePath().toString():evidencePath);
        var process=builder.start();
        try(var stream=process.getOutputStream()){stream.write(new tools.jackson.databind.ObjectMapper().writeValueAsBytes(input));}
        try{
            assertTrue(process.waitFor(120,TimeUnit.SECONDS),"Browser HTTP check exceeded timeout; inspect private local log");
            assertEquals(0,process.exitValue(),"Browser HTTP check failed; inspect private local log");
        }finally{if(process.isAlive())process.destroyForcibly();}
        assertTrue(fixture.credentials.existsByApplicantId(loginTarget.getApplicantId()));
        // Advance only the isolated fixture clock; never weaken or bypass the real resend cooldown.
        for(String identifier:List.of(loginTarget.getMobileNumber(),loginTarget.getEmail())){
            fixture.clock.advance(Duration.ofSeconds(31));
            var issued=post("/api/v1/auth/login/otp/request",Map.of("identifier",identifier),null);assertEquals(200,issued.statusCode());
            var verified=post("/api/v1/auth/login/otp/verify",Map.of("identifier",identifier,"challengeId",json(issued).get("challengeId"),"code",codeFor(identifier)),null);
            assertEquals(200,verified.statusCode());String cookie=http.cookie(verified);
            assertEquals(loginTarget.getApplicantId(),http.sessions.findActiveSession(cookie.substring(cookie.indexOf('=')+1)).orElseThrow().applicantId());
            assertEquals(400,post("/api/v1/auth/login/otp/verify",Map.of("identifier",identifier,"challengeId",json(issued).get("challengeId"),"code",codeFor(identifier)),null).statusCode());
        }
        fixture.clock.reset();
    }
    @AfterAll void close()throws Exception{
        if(developmentOtpLogs!=null){
            for(String evidence:sanitizedOtpEvidence)System.out.println("SANITIZED_MOCK_OTP_EVIDENCE "+evidence);
            developmentOtpLogger.detachAppender(developmentOtpLogs);
            developmentOtpLogs.stop();
            developmentOtpLogger.setAdditive(developmentOtpLoggerAdditive);
        }
        http.close();
    }
}
