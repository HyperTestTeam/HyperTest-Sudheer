package com.zaylope.registration.credentials;

import com.zaylope.registration.auth.ApplicantAuthChallengeService;
import com.zaylope.registration.session.*;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordRecoveryTest {
    final ApplicantAuthChallengeService otp=mock(ApplicantAuthChallengeService.class);
    final PasswordRecoveryWriter writer=mock(PasswordRecoveryWriter.class);
    final ApplicantPasswordWriter status=mock(ApplicantPasswordWriter.class);
    final ApplicantPasswordCredentialRepository credentials=mock(ApplicantPasswordCredentialRepository.class);
    final PasswordLoginAbuseGuard abuse=mock(PasswordLoginAbuseGuard.class);
    final PasswordBreachChecker breaches=mock(PasswordBreachChecker.class);
    final ApplicantSessionPrincipal principal=new ApplicantSessionPrincipal(42,ApplicantSessionScope.AUTHENTICATED,"a".repeat(43));
    PasswordRecoveryService service(boolean enabled){return new PasswordRecoveryService(new PasswordRecoveryConfiguration.Feature(enabled),otp,writer,status,credentials,abuse,new ApplicantPasswordPolicy(),breaches,new PasswordCreationConfiguration().applicantPasswordEncoder());}
    @Test void coordinatedReleaseRequiresAllAuthenticationFeaturesInEveryProfile()throws Exception {
        var config=new PasswordRecoveryConfiguration();
        var enabled=new PasswordRecoveryConfiguration.Feature(true);var login=new PasswordLoginConfiguration.Feature(true);var create=new PasswordCreationConfiguration.PasswordCreationFeature(true);
        config.validatePasswordRecoveryRelease(enabled,login,create).afterPropertiesSet();
        assertThrows(IllegalStateException.class,()->config.validatePasswordRecoveryRelease(enabled,new PasswordLoginConfiguration.Feature(false),create).afterPropertiesSet());
        assertThrows(IllegalStateException.class,()->config.validatePasswordRecoveryRelease(enabled,login,new PasswordCreationConfiguration.PasswordCreationFeature(false)).afterPropertiesSet());
    }
    @Test void disabledFeatureDoesNotTouchAuthenticationOrPersistence(){
        var service=service(false);
        assertThrows(PasswordCreationException.class,()->service.request("fixture@example.dev"));
        assertThrows(PasswordCreationException.class,()->service.verify("id","fixture@example.dev","123456"));
        assertThrows(PasswordCreationException.class,()->service.state("secret"));
        assertThrows(PasswordCreationException.class,()->service.reset("secret","fixture renewed phrase","ip"));
        assertThrows(PasswordCreationException.class,()->service.change(principal,"fixture old phrase","fixture renewed phrase","fixture renewed phrase","ip"));
        verifyNoInteractions(otp,writer,status,credentials,abuse,breaches);
    }
    void configured(){when(status.status(principal)).thenReturn(new ApplicantPasswordWriter.Status(true,true,Instant.now(),Instant.now().plusSeconds(300),"PAYMENT"));}
    @Test void noPasswordAndStaleAuthenticationNeverReachHashOrWrite(){
        var service=service(true);
        when(status.status(principal)).thenReturn(new ApplicantPasswordWriter.Status(false,true,Instant.now(),Instant.now(),"PAYMENT"));
        assertEquals("PASSWORD_NOT_CONFIGURED",assertThrows(PasswordCreationException.class,()->service.change(principal,"old","new","new","ip")).code());
        when(status.status(principal)).thenReturn(new ApplicantPasswordWriter.Status(true,false,Instant.now(),Instant.now(),"PAYMENT"));
        assertEquals("RECENT_AUTHENTICATION_REQUIRED",assertThrows(PasswordCreationException.class,()->service.change(principal,"old","new","new","ip")).code());
        verifyNoInteractions(credentials,breaches,abuse,writer);
    }
    @Test void currentPasswordAndReuseAreCheckedBeforeBreachOrUpdate(){
        configured();var encoder=new PasswordCreationConfiguration().applicantPasswordEncoder();String old="fixture current unique phrase";
        when(credentials.findByApplicantId(42)).thenReturn(Optional.of(new ApplicantPasswordCredential(42,encoder.encode(old),Instant.now())));
        var service=service(true);
        assertEquals("CURRENT_PASSWORD_INVALID",assertThrows(PasswordCreationException.class,()->service.change(principal,"incorrect current password", "fixture renewed unique phrase","fixture renewed unique phrase","ip")).code());
        assertEquals("PASSWORD_REUSE",assertThrows(PasswordCreationException.class,()->service.change(principal,old,old,old,"ip")).code());
        verifyNoInteractions(breaches,writer);
    }
    @Test void changeRejectsMismatchedConfirmationBeforeBreachScreeningOrUpdate(){
        configured();var encoder=new PasswordCreationConfiguration().applicantPasswordEncoder();String old="fixture current unique phrase";
        when(credentials.findByApplicantId(42)).thenReturn(Optional.of(new ApplicantPasswordCredential(42,encoder.encode(old),Instant.now())));
        var error=assertThrows(PasswordCreationException.class,()->service(true).change(principal,old,
            "fixture renewed unique phrase","fixture different unique phrase","ip"));
        assertEquals("PASSWORD_CONFIRMATION_MISMATCH",error.code());
        verifyNoInteractions(breaches,writer);
    }
    @Test void successfulChangeReturnsOnlyTheNextStepAfterRevokingTheSession(){
        configured();var encoder=new PasswordCreationConfiguration().applicantPasswordEncoder();String old="fixture current unique phrase";
        var credential=new ApplicantPasswordCredential(42,encoder.encode(old),Instant.now());
        when(credentials.findByApplicantId(42)).thenReturn(Optional.of(credential));
        when(writer.change(eq(principal),anyString(),eq(credential.versionForVerification()),anyString()))
            .thenReturn(new PasswordRecoveryWriter.Changed("DASHBOARD"));

        assertEquals("DASHBOARD",service(true).change(principal,old,"fixture renewed unique phrase","fixture renewed unique phrase","ip").eligibleStep());

        verify(writer).change(eq(principal),anyString(),eq(credential.versionForVerification()),anyString());
    }
    @Test void unavailableScreeningCannotReachResetWrite(){
        doThrow(new PasswordCreationException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"PASSWORD_SCREENING_UNAVAILABLE","Unavailable")).when(breaches).requireUncompromised(anyString());
        assertThrows(PasswordCreationException.class,()->service(true).reset("fixture-token","fixture unique long phrase","ip"));
        verify(writer).resetState("fixture-token");verify(writer,never()).reset(any(),any());
    }
    @Test void authorizationAndRequestDiagnosticStringsAreRedacted(){
        for(Object value:new Object[]{new PasswordRecoveryController.Request("fixture-contact"),new PasswordRecoveryController.Verify("fixture-contact","fixture-id","123456"),
            new PasswordRecoveryController.Reset("fixture-secret"),new PasswordRecoveryController.Change("fixture-current","fixture-new","fixture-confirmation"),new PasswordRecoveryWriter.Authorization("fixture-token",Instant.now())}){
            assertFalse(value.toString().contains("fixture"));assertFalse(value.toString().contains("123456"));
        }
    }
}
