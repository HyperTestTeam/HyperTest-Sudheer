package com.zaylope.registration.auth;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.config.VerificationProperties;
import com.zaylope.registration.session.*;
import com.zaylope.registration.verification.*;
import com.zaylope.registration.common.exception.InvalidAuthChallengeException;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AuthenticationFoundationTest {
    static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    final ApplicantRepository applicants = mock(ApplicantRepository.class);
    final ApplicantAuthChallengeRepository challenges = mock(ApplicantAuthChallengeRepository.class);
    final ApplicantSessionService sessions = mock(ApplicantSessionService.class);
    final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    final VerificationProperties properties = new VerificationProperties(true, true,
        "phase-two-isolated-test-hash-key-32-bytes", Duration.ofMinutes(5), Duration.ofSeconds(30), Duration.ofMinutes(15), 5, 5);
    final ApplicantAuthChallengeService service = new ApplicantAuthChallengeService(applicants,
        mock(AffiliateMembershipRepository.class), new MembershipActivationPolicy(), challenges, events, properties,
        mock(MobileOtpDelivery.class), mock(EmailOtpDelivery.class), new ApplicantOtpHasher(properties),
        mock(OtpAbuseGuard.class), sessions, Clock.fixed(NOW, ZoneOffset.UTC));
    final List<LoginOtpDispatchEvent> deliveries = new ArrayList<>();
    final Map<String, ApplicantAuthChallenge> stored = new HashMap<>();
    Applicant applicant(boolean email, boolean mobile) {
        Applicant a = new Applicant("Phase Two Member", "+919876543210", "Owner@example.dev");
        ReflectionTestUtils.setField(a, "applicantId", 71L);
        if (email) a.markEmailVerified(NOW, Applicant.EMAIL_METHOD_OTP);
        if (mobile) a.markMobileVerified(NOW);
        when(applicants.findByIdForUpdate(71L)).thenReturn(Optional.of(a));
        when(applicants.findEmailLoginCandidates(eq(a.getEmail()), any())).thenReturn(List.of(a));
        when(applicants.findTop2ByMobileNumberOrderByApplicantIdAsc(a.getMobileNumber())).thenReturn(List.of(a));
        if (email) {
            when(applicants.findTrustedEmailLoginCandidates(eq(a.getEmail()), eq(Applicant.EMAIL_METHOD_OTP),
                    eq(Applicant.EMAIL_METHOD_GOOGLE), any())).thenReturn(List.of(a));
            when(applicants.findByEmailAndEmailVerifiedAtIsNotNull(a.getEmail())).thenReturn(Optional.of(a));
        }
        if (mobile) {
            when(applicants.findTop2ByMobileNumberAndMobileVerifiedTrueOrderByApplicantIdAsc(a.getMobileNumber()))
                    .thenReturn(List.of(a));
            when(applicants.findByMobileNumberAndMobileVerifiedTrue(a.getMobileNumber())).thenReturn(Optional.of(a));
        }
        doAnswer(call -> { deliveries.add(call.getArgument(0)); return null; }).when(events).publishEvent(any(Object.class));
        when(challenges.saveAndFlush(any())).thenAnswer(call -> {
            ApplicantAuthChallenge c = call.getArgument(0); stored.put(c.getIssuanceId(), c); return c;
        });
        when(challenges.findApplicantIdByIssuanceId(anyString())).thenAnswer(call -> stored.containsKey(call.getArgument(0)) ? Optional.of(71L) : Optional.empty());
        when(challenges.findByIssuanceIdForUpdate(anyString())).thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
        return a;
    }
    @Test void explicitDevelopmentCaptureSupportsPasswordRecoveryWithoutNormalLoginSession() {
        Applicant a = applicant(true, false);
        var capture = new DevelopmentOtpDelivery(Clock.fixed(NOW, ZoneOffset.UTC), true);
        var recovery = new ApplicantAuthChallengeService(applicants, mock(AffiliateMembershipRepository.class),
            new MembershipActivationPolicy(), challenges, events, properties, capture, capture,
            new ApplicantOtpHasher(properties), mock(OtpAbuseGuard.class), sessions, Clock.fixed(NOW, ZoneOffset.UTC));
        var credentials = mock(com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository.class);
        when(credentials.existsByApplicantId(71L)).thenReturn(true);
        recovery.configurePasswordRecovery(new com.zaylope.registration.credentials.PasswordLoginIdentity(applicants), credentials,
            mock(com.zaylope.registration.credentials.PasswordLoginAbuseGuard.class));
        var request = recovery.requestPasswordResetOtp(a.getEmail());
        assertEquals(1, deliveries.size());
        assertEquals(ApplicantAuthChallenge.Purpose.PASSWORD_RESET, stored.get(request.challengeId()).getPurpose());
        assertEquals(a, recovery.verifyPasswordResetOtp(request.challengeId(), a.getEmail(), deliveries.getFirst().code()));
        verifyNoInteractions(sessions);
    }
    @Test void silentDevelopmentSinkDoesNotPromisePasswordRecoveryDelivery() {
        applicant(true, false);
        var capture = new DevelopmentOtpDelivery();
        var recovery = new ApplicantAuthChallengeService(applicants, mock(AffiliateMembershipRepository.class),
            new MembershipActivationPolicy(), challenges, events, properties, capture, capture,
            new ApplicantOtpHasher(properties), mock(OtpAbuseGuard.class), sessions, Clock.fixed(NOW, ZoneOffset.UTC));
        recovery.configurePasswordRecovery(new com.zaylope.registration.credentials.PasswordLoginIdentity(applicants),
            mock(com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository.class),
            mock(com.zaylope.registration.credentials.PasswordLoginAbuseGuard.class));
        assertThrows(VerificationDeliveryUnavailableException.class, () -> recovery.requestPasswordResetOtp("Owner@example.dev"));
        assertTrue(deliveries.isEmpty());
    }
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void otpLoginNeverRedirectsAnUnverifiedIdentifierToAnotherStoredContact(boolean emailTrusted) {
        Applicant a = applicant(emailTrusted, !emailTrusted);
        String unverifiedIdentifier = emailTrusted ? a.getMobileNumber() : a.getEmail();
        var response = service.requestLoginOtp(unverifiedIdentifier);
        var unknown = service.requestLoginOtp(emailTrusted ? "9876543211" : "unknown@example.dev");
        assertEquals(unknown.message(), response.message());
        assertEquals(unknown.expiresAt(), response.expiresAt());
        assertTrue(deliveries.isEmpty());
        verifyNoInteractions(events, sessions);
    }
    @Test void recoveryOtpCanRestoreAnIncompleteDraftAndEstablishItsSession() {
        Applicant a = applicant(false, false);
        a.preparePendingRegistration(a.getMobileNumber(), NOW.plus(Duration.ofMinutes(30)));
        when(applicants.findByActiveEmailKey(a.getEmail())).thenReturn(Optional.of(a));

        var request = service.requestRegistrationRecoveryOtp(a.getEmail());
        var event = deliveries.getFirst();
        assertEquals(ApplicantAuthChallenge.Purpose.DRAFT_RECOVERY, stored.get(request.challengeId()).getPurpose());

        var result = service.verifyRegistrationRecoveryOtp(
            request.challengeId(), a.getEmail(), event.code(), null);

        assertTrue(result.draftRecovered());
        assertTrue(a.isEmailVerified());
        assertEquals(ApplicantSessionScope.AUTHENTICATED, result.sessionScope());
        verify(sessions).rotateSession(a, ApplicantSessionScope.AUTHENTICATED, null);
    }
    @Test void recoveryOtpCanAuthenticateAnExistingTrustedEmailAccount() {
        Applicant a = applicant(true, false);

        var request = service.requestRegistrationRecoveryOtp(a.getEmail());
        var event = deliveries.getFirst();
        assertEquals(ApplicantAuthChallenge.Purpose.LOGIN, stored.get(request.challengeId()).getPurpose());

        var result = service.verifyRegistrationRecoveryOtp(
            request.challengeId(), a.getEmail(), event.code(), null);

        assertFalse(result.draftRecovered());
        assertEquals(ApplicantSessionScope.AUTHENTICATED, result.sessionScope());
        verify(sessions).rotateSession(a, ApplicantSessionScope.AUTHENTICATED, null);
    }
    @Test void otpChallengeMustMatchTheIdentifierChannel() {
        Applicant a = applicant(true, true);
        var request = service.requestLoginOtp(a.getEmail());
        String code = deliveries.getFirst().code();
        assertThrows(InvalidAuthChallengeException.class,
            () -> service.verifyLoginOtp(request.challengeId(), a.getMobileNumber(), code, null));
        verifyNoInteractions(sessions);
    }
    @Test void ambiguousUnverifiedContactAndNeitherVerifiedNeverIssueCodeOrRevealAccount() {
        Applicant a = applicant(false, false);
        var unknown = service.requestLoginOtp("unknown@example.dev");
        var unverified = service.requestLoginOtp(a.getEmail());
        assertEquals(unknown.message(), unverified.message()); assertEquals(unknown.expiresAt(), unverified.expiresAt());
        a.markMobileVerified(NOW);
        when(applicants.findEmailLoginCandidates(eq(a.getEmail()), any())).thenReturn(List.of(a, new Applicant("Other", "+919111111111", a.getEmail())));
        service.requestLoginOtp(a.getEmail()); verifyNoInteractions(events, sessions);
    }
    @Test void exactlyFiveWrongCodesLockTheChallengeWithoutChangingResendDeadline() {
        Applicant a = applicant(true, true); var request = service.requestLoginOtp(a.getEmail());
        var event = deliveries.getFirst(); String wrong = event.code().equals("000000") ? "111111" : "000000";
        var c = stored.get(request.challengeId()); Instant resend = c.getResendAvailableAt();
        for (int i = 0; i < 4; i++) assertThrows(InvalidAuthChallengeException.class,
            () -> service.verifyLoginOtp(request.challengeId(), a.getEmail(), wrong, null));
        assertThrows(OtpAttemptLimitExceededException.class, () -> service.verifyLoginOtp(request.challengeId(), a.getEmail(), wrong, null));
        assertThrows(OtpAttemptLimitExceededException.class, () -> service.verifyLoginOtp(request.challengeId(), a.getEmail(), event.code(), null));
        assertEquals(resend, c.getResendAvailableAt()); verifyNoInteractions(sessions);
    }
    @Test void oldCrossChannelChallengeCannotAuthenticate() {
        Applicant a = applicant(true, false);
        String id = "old-issuance";
        var hasher = new ApplicantOtpHasher(properties);
        var old = new ApplicantAuthChallenge(a, ApplicantAuthChallenge.Purpose.LOGIN, ApplicantVerificationChannel.EMAIL,
            hasher.fingerprint("DESTINATION:EMAIL:" + a.getEmail()),
            hasher.fingerprint("AUTH:LOGIN\u0000" + id + "\u000071\u0000EMAIL\u0000" + a.getEmail() + "\u0000123456"),
            id, NOW, NOW.plusSeconds(300), NOW.plusSeconds(30));
        stored.put(id, old);
        assertThrows(InvalidAuthChallengeException.class, () -> service.verifyLoginOtp(id, a.getMobileNumber(), "123456", null));
        assertFalse(a.isMobileVerified()); verifyNoInteractions(sessions);
    }
    @Test void lockedChallengeStillHonorsOriginalResendCooldown() {
        Applicant a = applicant(true, true); var request = service.requestLoginOtp(a.getEmail());
        var c = stored.get(request.challengeId());
        for (int i = 0; i < 5; i++) c.recordFailedAttempt(5);
        assertThrows(OtpRateLimitException.class, () -> c.reissue(ApplicantVerificationChannel.EMAIL,
            "destination", "hash", "new-issuance", NOW.plusSeconds(5), NOW.plusSeconds(305),
            NOW.plusSeconds(35), Duration.ofMinutes(15), 5));
        assertEquals("LOCKED", c.getStatus());
    }
}
