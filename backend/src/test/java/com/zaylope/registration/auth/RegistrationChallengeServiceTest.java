package com.zaylope.registration.auth;

import com.zaylope.registration.affiliate.AffiliateMembershipRepository;
import com.zaylope.registration.affiliate.MembershipActivationPolicy;
import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.exception.InvalidAuthChallengeException;
import com.zaylope.registration.config.VerificationProperties;
import com.zaylope.registration.session.ApplicantSessionScope;
import com.zaylope.registration.session.ApplicantSessionService;
import com.zaylope.registration.verification.*;
import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RegistrationChallengeServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-29T03:00:00Z");
    private final ApplicantRepository applicants = mock(ApplicantRepository.class);
    private final ApplicantAuthChallengeRepository challenges = mock(ApplicantAuthChallengeRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ApplicantSessionService sessions = mock(ApplicantSessionService.class);
    private final VerificationProperties properties = new VerificationProperties(true, true,
            "isolated-test-hash-secret-at-least-32-bytes", Duration.ofMinutes(5),
            Duration.ofSeconds(30), Duration.ofMinutes(15), 5, 5);
    private final ApplicantAuthChallengeService service = new ApplicantAuthChallengeService(applicants,
            mock(AffiliateMembershipRepository.class), new MembershipActivationPolicy(), challenges, events,
            properties, mock(MobileOtpDelivery.class), mock(EmailOtpDelivery.class),
            new ApplicantOtpHasher(properties), mock(OtpAbuseGuard.class), sessions, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void onlyMatchingUnexpiredDraftReceivesRegistrationCodeAndEmailProofCreatesRestrictedSession() {
        Applicant draft = draft();
        when(applicants.findByActiveEmailKey(draft.getEmail())).thenReturn(Optional.of(draft));
        when(applicants.findByIdForUpdate(17L)).thenReturn(Optional.of(draft));

        var eligible = service.requestRegistrationOtp(draft.getEmail(), draft.getMobileNumber());
        var wrongMobile = service.requestRegistrationOtp(draft.getEmail(), "+919876543211");
        var unknown = service.requestRegistrationOtp("unknown@custom-domain.dev", "+919876543211");
        assertEquals(eligible.message(), wrongMobile.message());
        assertEquals(eligible.message(), unknown.message());
        assertEquals(eligible.expiresAt(), unknown.expiresAt());
        verify(events, times(1)).publishEvent(any(Object.class));

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(eventCaptor.capture());
        var event = (LoginOtpDispatchEvent) eventCaptor.getValue();
        assertEquals("REGISTRATION", event.purpose());
        var challengeCaptor = org.mockito.ArgumentCaptor.forClass(ApplicantAuthChallenge.class);
        verify(challenges).saveAndFlush(challengeCaptor.capture());
        var challenge = challengeCaptor.getValue();
        when(challenges.findApplicantIdByIssuanceId(event.issuanceId())).thenReturn(Optional.of(17L));
        when(challenges.findByIssuanceIdForUpdate(event.issuanceId())).thenReturn(Optional.of(challenge));
        when(sessions.rotateSession(eq(draft), eq(ApplicantSessionScope.ONBOARDING), isNull()))
                .thenReturn("restricted-token");

        assertThrows(InvalidAuthChallengeException.class,
                () -> service.verifyRegistrationRecoveryOtp(event.issuanceId(), draft.getEmail(), event.code(), null));
        var result = service.verifyRegistrationOtp(event.issuanceId(), draft.getEmail(), event.code(), null);
        assertEquals(ApplicantSessionScope.ONBOARDING, result.sessionScope());
        assertTrue(result.applicant().isTrustedEmailVerified());
        assertFalse(result.applicant().isMobileVerified());
        assertEquals(draft.getMobileNumber(), result.applicant().getPendingMobileKey());
        assertThrows(InvalidAuthChallengeException.class,
                () -> service.verifyRegistrationOtp(event.issuanceId(), draft.getEmail(), event.code(), null));
    }

    private Applicant draft() {
        Applicant applicant = new Applicant("Test Member", "+919876543210", "new@custom-domain.dev");
        ReflectionTestUtils.setField(applicant, "applicantId", 17L);
        applicant.preparePendingRegistration(applicant.getMobileNumber(), NOW.plusSeconds(1800));
        return applicant;
    }
}
