package com.zaylope.registration.credentials;

import com.zaylope.registration.session.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordCreationTest {
    final ApplicantPasswordPolicy policy = new ApplicantPasswordPolicy();
    @Test void credentialAvailabilityRequiresSupportedArgon2AndPositiveVersion() {
        String encoded = new PasswordCreationConfiguration().applicantPasswordEncoder().encode("fixture integrity unique phrase");
        var row = new ApplicantPasswordCredential(1, encoded, Instant.now());
        assertTrue(row.isUsableForAuthentication());
        for (String corrupt : new String[]{"", "plaintext", encoded.replace("argon2id", "argon2i"),
                encoded.replace("m=19456", "m=999999"), encoded.replace("t=2", "t=99"), encoded.replace("p=1", "p=0"),
                encoded.substring(0, encoded.lastIndexOf('$') + 1) + "short"}) {
            assertFalse(new ApplicantPasswordCredential(1, corrupt, Instant.now()).isUsableForAuthentication());
        }
        org.springframework.test.util.ReflectionTestUtils.setField(row, "credentialVersion", 0L);
        assertFalse(row.isUsableForAuthentication());
    }
    @Test void lengthUnicodeSpacesAndNormalization() {
        for (String invalid : new String[]{"", "short77", "a".repeat(129), " ".repeat(8), "a".repeat(8)+"\n", "a".repeat(8)+"\ud800"})
            assertThrows(PasswordCreationException.class, () -> policy.normalizeAndValidate(invalid));
        assertThrows(PasswordCreationException.class, () -> policy.normalizeAndValidate(null));
        assertEquals("eight888", policy.normalizeAndValidate("eight888"));
        assertEquals(" 界".repeat(32), policy.normalizeAndValidate(" 界".repeat(32)));
        assertEquals("é".repeat(8), policy.normalizeAndValidate("e\u0301".repeat(8)));
        assertEquals("é".repeat(15), policy.normalizeAndValidate("e\u0301".repeat(15)));
        assertEquals(128, policy.normalizeAndValidate("界".repeat(128)).length());
        for (String common : new String[]{"password", "Password", "12345678", "passwordpassword", "qwerty123"})
            assertEquals("PASSWORD_COMPROMISED", assertThrows(PasswordCreationException.class, () -> policy.normalizeAndValidate(common)).code());
    }
    @Test void realArgon2idIsSaltedAndVerifiable() {
        var encoder = new PasswordCreationConfiguration().applicantPasswordEncoder();
        String value = policy.normalizeAndValidate("fixture unique phrase for hashing");
        String first = encoder.encode(value), second = encoder.encode(value);
        assertTrue(first.startsWith("$argon2id$v=19$m=19456,t=2,p=1$"));
        assertNotEquals(first, second); assertTrue(encoder.matches(value, first));
        assertFalse(encoder.matches("different fixture", first));
    }
    @Test void rangeLookupOnlyReceivesPrefixAndRejectsCompromised() throws Exception {
        String value = "fixture unique screening phrase";
        String digest = HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8)));
        var checker = new PwnedPasswordChecker(prefix -> {
            assertEquals(digest.substring(0,5), prefix); assertEquals(5, prefix.length());
            return digest.substring(5)+":1";
        });
        assertEquals("PASSWORD_COMPROMISED", assertThrows(PasswordCreationException.class, () -> checker.requireUncompromised(value)).code());
        assertDoesNotThrow(() -> new PwnedPasswordChecker(prefix -> digest.substring(5)+":0").requireUncompromised(value));
    }
    @Test void screeningFailsClosedForMalformedAndUnavailableResponses() {
        for (String body : new String[]{"", "untrusted response", "F".repeat(35)+":99999999999999999999"})
            assertEquals("PASSWORD_SCREENING_UNAVAILABLE", assertThrows(PasswordCreationException.class,
                () -> new PwnedPasswordChecker(prefix -> body).requireUncompromised("fixture long phrase")).code());
        assertEquals("PASSWORD_SCREENING_UNAVAILABLE", assertThrows(PasswordCreationException.class,
            () -> new PwnedPasswordChecker(prefix -> { throw new java.io.IOException(); }).requireUncompromised("fixture long phrase")).code());
    }
    @Test void releaseRequiresLoginAndRecoveryAndProductionNeedsStrongerPolicyApproval() throws Exception {
        var config = new PasswordCreationConfiguration();
        var feature = new PasswordCreationConfiguration.PasswordCreationFeature(true);
        var login = new PasswordLoginConfiguration.Feature(true);
        var recovery = new PasswordRecoveryConfiguration.Feature(true);
        var env = new MockEnvironment().withProperty("spring.profiles.active", "production");
        assertThrows(IllegalStateException.class, () -> config.validatePasswordCreationRelease(feature,
            new PasswordLoginConfiguration.Feature(false), recovery, env).afterPropertiesSet());
        config.validatePasswordCreationRelease(feature, login, recovery, env).afterPropertiesSet();
        assertThrows(IllegalStateException.class, () -> config.restrictShortStandalonePasswordInProduction(
            feature, 8, false, env).afterPropertiesSet());
        config.restrictShortStandalonePasswordInProduction(feature, 15, false, env).afterPropertiesSet();
        config.restrictShortStandalonePasswordInProduction(feature, 8, true, env).afterPropertiesSet();
    }
    @Test void disabledFeatureNeverQueriesCredentials() {
        var writer = mock(ApplicantPasswordWriter.class);
        var service = new ApplicantPasswordService(new PasswordCreationConfiguration.PasswordCreationFeature(false), writer, policy,
            mock(PasswordBreachChecker.class), new PasswordCreationConfiguration().applicantPasswordEncoder());
        assertThrows(PasswordCreationException.class, () -> service.status(null));
        assertThrows(PasswordCreationException.class, () -> service.create(null, "fixture long phrase"));
        verifyNoInteractions(writer);
    }
    @Test void staleConfiguredAndRestrictedCannotReachHashingOrWrite() {
        var writer = mock(ApplicantPasswordWriter.class); var breaches = mock(PasswordBreachChecker.class);
        var service = new ApplicantPasswordService(new PasswordCreationConfiguration.PasswordCreationFeature(true), writer, policy,
            breaches, new PasswordCreationConfiguration().applicantPasswordEncoder());
        var principal = new ApplicantSessionPrincipal(12, ApplicantSessionScope.AUTHENTICATED, "a".repeat(43));
        for (var state : new ApplicantPasswordWriter.Status[]{
            new ApplicantPasswordWriter.Status(false,false,Instant.now(),Instant.now(),"PAYMENT"),
            new ApplicantPasswordWriter.Status(true,true,Instant.now(),Instant.now(),"DASHBOARD"),
            new ApplicantPasswordWriter.Status(false,true,Instant.now(),Instant.now(),"RESTRICTED")}) {
            when(writer.status(principal)).thenReturn(state);
            assertThrows(PasswordCreationException.class, () -> service.create(principal, "fixture unique phrase"));
        }
        verifyNoInteractions(breaches); verify(writer, never()).create(any(), any());
    }
    @Test void serviceScreensNormalizedValueAndPassesOnlyHashToWriter() {
        var writer = mock(ApplicantPasswordWriter.class); var breaches = mock(PasswordBreachChecker.class);
        var encoder = new PasswordCreationConfiguration().applicantPasswordEncoder();
        var service = new ApplicantPasswordService(new PasswordCreationConfiguration.PasswordCreationFeature(true), writer, policy, breaches, encoder);
        var principal = new ApplicantSessionPrincipal(12, ApplicantSessionScope.AUTHENTICATED, "a".repeat(43));
        when(writer.status(principal)).thenReturn(new ApplicantPasswordWriter.Status(false,true,Instant.now(),Instant.now().plusSeconds(300),"PAYMENT"));
        when(writer.create(eq(principal), any())).thenAnswer(call -> {
            assertTrue(encoder.matches("é".repeat(15), call.getArgument(1))); return new ApplicantPasswordWriter.Created("b".repeat(43),"PAYMENT");
        });
        assertEquals("PAYMENT", service.create(principal, "e\u0301".repeat(15)).eligibleStep());
        verify(breaches).requireUncompromised("é".repeat(15));
        assertFalse(new ApplicantPasswordController.CreateRequest("fixture secret").toString().contains("fixture secret"));
    }
}
