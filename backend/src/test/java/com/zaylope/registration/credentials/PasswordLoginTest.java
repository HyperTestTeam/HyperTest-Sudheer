package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordLoginTest {
    @Test void corruptCredentialUsesGenericFailureAndNeverFinishesLogin(){
        var a=applicant(true,true);trustedEmail(a);
        when(credentials.findByApplicantId(42)).thenReturn(Optional.of(new ApplicantPasswordCredential(42,"damaged",Instant.now())));
        var failure=assertThrows(PasswordLoginException.class,()->service(true).login(a.getEmail(),"fixture unique river phrase","ip",null));
        assertEquals("INVALID_CREDENTIALS",failure.code);
        verify(writer,never()).finish(anyLong(),any(),any(),anyLong(),any());
        verify(encoder).matches(eq("fixture unique river phrase"),startsWith("$argon2id$"));
    }
    final ApplicantRepository applicants=mock(ApplicantRepository.class);
    final ApplicantPasswordCredentialRepository credentials=mock(ApplicantPasswordCredentialRepository.class);
    final PasswordLoginAbuseGuard abuse=mock(PasswordLoginAbuseGuard.class);
    final PasswordLoginWriter writer=mock(PasswordLoginWriter.class);
    final PasswordLoginDiagnostics diagnostics=mock(PasswordLoginDiagnostics.class);
    final PasswordLoginIdentity identity=new PasswordLoginIdentity(applicants);
    final Argon2PasswordEncoder encoder=spy(new PasswordCreationConfiguration().applicantPasswordEncoder());
    PasswordLoginService service(boolean enabled){return new PasswordLoginService(new PasswordLoginConfiguration.Feature(enabled),identity,credentials,abuse,writer,encoder,diagnostics);}
    void trustedEmail(Applicant a){
        when(applicants.findTrustedEmailLoginCandidates(eq(a.getEmail()),eq(Applicant.EMAIL_METHOD_OTP),eq(Applicant.EMAIL_METHOD_GOOGLE),any()))
                .thenReturn(List.of(a));
    }
    Applicant applicant(boolean email,boolean mobile){
        var a=spy(new Applicant("Fixture Account","+919876543210","Owner@example.dev"));
        when(a.getApplicantId()).thenReturn(42L);if(email)a.markEmailVerified(Instant.now(),Applicant.EMAIL_METHOD_OTP);if(mobile)a.markMobileVerified(Instant.now());return a;
    }
    @Test void verifiedEmailAndMobileOnlyAndCaseRulesArePreserved(){
        var a=applicant(true,false);trustedEmail(a);
        when(applicants.findTop2ByMobileNumberOrderByApplicantIdAsc(a.getMobileNumber())).thenReturn(List.of(a));
        assertTrue(identity.resolve("Owner@example.dev").isPresent());assertTrue(identity.resolve(a.getMobileNumber()).isEmpty());
        assertFalse(identity.trusted(a,"owner@example.dev"));a.markMobileVerified(Instant.now());
        when(applicants.findTop2ByMobileNumberAndMobileVerifiedTrueOrderByApplicantIdAsc(a.getMobileNumber())).thenReturn(List.of(a));
        assertTrue(identity.resolve(a.getMobileNumber()).isPresent());
    }
    @Test void ambiguousContactFailsClosed(){
        var first=applicant(true,false);var second=applicant(true,true);
        when(applicants.findTrustedEmailLoginCandidates(eq("Owner@example.dev"),eq(Applicant.EMAIL_METHOD_OTP),eq(Applicant.EMAIL_METHOD_GOOGLE),any()))
                .thenReturn(List.of(first,second));
        assertTrue(identity.resolve("Owner@example.dev").isEmpty());
    }
    @Test void verifiedOwnerWinsOverUnverifiedDuplicateAndUnverifiedOnlyIsRejected(){
        var verified=applicant(true,false);var unverified=applicant(false,false);
        when(applicants.findTrustedEmailLoginCandidates(eq(verified.getEmail()),eq(Applicant.EMAIL_METHOD_OTP),eq(Applicant.EMAIL_METHOD_GOOGLE),any()))
                .thenReturn(List.of(verified),List.of());
        when(applicants.findEmailLoginCandidates(eq(verified.getEmail()),any())).thenReturn(List.of(verified,unverified));
        assertEquals(42L,identity.resolve(verified.getEmail()).orElseThrow().getApplicantId());

        var unverifiedOnly=new Applicant("Fixture Account","+919876543211","unverified@example.dev");
        when(applicants.findTrustedEmailLoginCandidates(eq(unverifiedOnly.getEmail()),eq(Applicant.EMAIL_METHOD_OTP),eq(Applicant.EMAIL_METHOD_GOOGLE),any()))
                .thenReturn(List.of());
        when(applicants.findEmailLoginCandidates(eq(unverifiedOnly.getEmail()),any())).thenReturn(List.of(unverifiedOnly));
        var rejected=identity.resolveForLogin(unverifiedOnly.getEmail());
        assertTrue(rejected.applicant().isEmpty());
        assertEquals(PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_VERIFIED,rejected.failureReason());
    }
    @Test void normalizesIdentifiersWithoutTruncation(){
        assertEquals("Owner@example.dev",identity.normalize(" Owner@EXAMPLE.DEV "));
        assertEquals("+919876543210",identity.normalize("9876543210"));
        assertNull(identity.normalize("invalid"));assertNull(identity.normalize("a".repeat(255)));
    }
    @Test void unknownWrongAndMissingCredentialsAreIndistinguishableAndVerifyAHash(){
        var service=service(true);
        var unknown=assertThrows(PasswordLoginException.class,()->service.login("Nobody@example.dev","fixture unique phrase","ip",null));
        verify(encoder).matches(eq("fixture unique phrase"),startsWith("$argon2id$"));
        var a=applicant(true,false);trustedEmail(a);
        var missing=assertThrows(PasswordLoginException.class,()->service.login(a.getEmail(),"fixture unique phrase","ip",null));
        String encoded=encoder.encode("a different fixture phrase");
        when(credentials.findByApplicantId(42)).thenReturn(Optional.of(new ApplicantPasswordCredential(42,encoded,Instant.now())));
        var wrong=assertThrows(PasswordLoginException.class,()->service.login(a.getEmail(),"fixture unique phrase","ip",null));
        for(var error:List.of(unknown,missing,wrong)){assertEquals(HttpStatus.UNAUTHORIZED,error.status);assertEquals("INVALID_CREDENTIALS",error.code);assertEquals(PasswordLoginException.FAILURE,error.getMessage());}
        verify(writer,never()).finish(anyLong(),any(),any(),anyLong(),any());
    }
    @Test void validLoginPassesVersionAndHashToLockedWriterWithoutChangingContacts(){
        var a=applicant(true,false);trustedEmail(a);
        String encoded=encoder.encode("é".repeat(15));when(credentials.findByApplicantId(42)).thenReturn(Optional.of(new ApplicantPasswordCredential(42,encoded,Instant.now())));
        when(writer.finish(42,a.getEmail(),encoded,1,"old-token")).thenReturn(new PasswordLoginWriter.Result("new-token","PAYMENT"));
        assertEquals("PAYMENT",service(true).login(a.getEmail(),"e\u0301".repeat(15),"ip","old-token").eligibleStep());assertFalse(a.isMobileVerified());
        verify(abuse).account(42);verify(writer).finish(42,a.getEmail(),encoded,1,"old-token");
    }
    @Test void throttledRequestCannotVerifyOrCreateSession(){
        var service=service(true);doThrow(new PasswordLoginException(HttpStatus.TOO_MANY_REQUESTS,"PASSWORD_LOGIN_THROTTLED","Retry",Instant.now().plusSeconds(60))).when(abuse).beforeLookup(any(),any());
        assertThrows(PasswordLoginException.class,()->service.login("Owner@example.dev","fixture unique phrase","ip",null));verifyNoInteractions(writer,credentials);verify(encoder,never()).matches(any(),any());
    }
    @Test void disabledPreviewNeverLooksUpOrChargesBudget(){
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(PasswordLoginException.class,()->service(false).login("Owner@example.dev","fixture unique phrase","ip",null)).status);
        verifyNoInteractions(applicants,credentials,abuse,writer);
    }
    @Test void passwordLoginRequiresCreationAndRecoveryInEveryProfile() throws Exception {
        var config=new PasswordLoginConfiguration();
        var enabled=new PasswordLoginConfiguration.Feature(true);
        var creation=new PasswordCreationConfiguration.PasswordCreationFeature(true);
        var recovery=new PasswordRecoveryConfiguration.Feature(true);
        config.validatePasswordLoginRelease(enabled,creation,recovery).afterPropertiesSet();
        assertThrows(IllegalStateException.class,()->config.validatePasswordLoginRelease(enabled,
            new PasswordCreationConfiguration.PasswordCreationFeature(false),recovery).afterPropertiesSet());
        assertThrows(IllegalStateException.class,()->config.validatePasswordLoginRelease(enabled,creation,
            new PasswordRecoveryConfiguration.Feature(false)).afterPropertiesSet());
    }
    @Test void passwordNormalizationPreservesExistingCredentialsAndHasNoSecretToString(){
        assertEquals("é".repeat(8),PasswordLoginService.normalizePassword("e\u0301".repeat(8)));
        assertEquals("eightchr",PasswordLoginService.normalizePassword("eightchr"));
        assertEquals(" a long unique phrase ",PasswordLoginService.normalizePassword(" a long unique phrase "));
        assertEquals("x".repeat(129),PasswordLoginService.normalizePassword("x".repeat(129)));
        for(String value:new String[]{"","   ","x".repeat(8)+"\ud800","x".repeat(8)+"\n",null})assertNull(PasswordLoginService.normalizePassword(value));
        assertFalse(new PasswordLoginController.Request("fixture-owner","fixture-secret").toString().contains("fixture"));
    }
}
