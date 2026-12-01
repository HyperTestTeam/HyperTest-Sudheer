package com.zaylope.registration.credentials;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.email.BrevoEmailService;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException.Reason;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;

class PasswordSecurityNotifierTest {

	private static final Instant NOW = Instant.parse("2026-12-01T04:00:00Z");

	@Test
	void sendsPasswordSecurityNoticeThroughBrevoWhenVerifiedAndConfigured() {
		ApplicantRepository applicants = mock(ApplicantRepository.class);
		Applicant applicant = new Applicant("Test User", "+919876543210", "verified@example.com");
		applicant.markEmailVerified(NOW, Applicant.EMAIL_METHOD_OTP);
		when(applicants.findById(42L)).thenReturn(Optional.of(applicant));

		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(true);
		StaticListableBeanFactory beans = new StaticListableBeanFactory();
		beans.addBean("brevoEmailService", emailService);

		JdbcTemplate jdbc = mock(JdbcTemplate.class);
		PasswordSecurityNotifier notifier = new PasswordSecurityNotifier(
				applicants,
				beans.getBeanProvider(BrevoEmailService.class),
				jdbc,
				Clock.fixed(NOW, ZoneOffset.UTC),
				true,
				false);

		notifier.notify(new PasswordSecurityEvent(42L));

		verify(emailService).sendEmail(
				"verified@example.com",
				PasswordSecurityNotifier.SUBJECT,
				PasswordSecurityNotifier.BODY);
		verify(jdbc).update(anyString(), anyString(), eq(42L), eq("PASSWORD_NOTICE_ACCEPTED"), any());
	}

	@Test
	void recordsFailedOutcomeWhenBrevoDeliveryFails() {
		ApplicantRepository applicants = mock(ApplicantRepository.class);
		Applicant applicant = new Applicant("Test User", "+919876543210", "verified@example.com");
		applicant.markEmailVerified(NOW, Applicant.EMAIL_METHOD_OTP);
		when(applicants.findById(42L)).thenReturn(Optional.of(applicant));

		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(true);
		doThrow(new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE))
				.when(emailService).sendEmail(anyString(), anyString(), anyString());

		StaticListableBeanFactory beans = new StaticListableBeanFactory();
		beans.addBean("brevoEmailService", emailService);

		JdbcTemplate jdbc = mock(JdbcTemplate.class);
		PasswordSecurityNotifier notifier = new PasswordSecurityNotifier(
				applicants,
				beans.getBeanProvider(BrevoEmailService.class),
				jdbc,
				Clock.fixed(NOW, ZoneOffset.UTC),
				true,
				false);

		notifier.notify(new PasswordSecurityEvent(42L));

		verify(jdbc).update(anyString(), anyString(), eq(42L), eq("PASSWORD_NOTICE_FAILED"), any());
	}

	@Test
	void recordsUnavailableWithoutCallingBrevoWhenUnconfiguredOrDisabled() {
		ApplicantRepository applicants = mock(ApplicantRepository.class);
		Applicant applicant = new Applicant("Test User", "+919876543210", "verified@example.com");
		applicant.markEmailVerified(NOW, Applicant.EMAIL_METHOD_OTP);
		when(applicants.findById(42L)).thenReturn(Optional.of(applicant));

		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(false);
		StaticListableBeanFactory beans = new StaticListableBeanFactory();
		beans.addBean("brevoEmailService", emailService);

		JdbcTemplate jdbc = mock(JdbcTemplate.class);
		PasswordSecurityNotifier notifier = new PasswordSecurityNotifier(
				applicants,
				beans.getBeanProvider(BrevoEmailService.class),
				jdbc,
				Clock.fixed(NOW, ZoneOffset.UTC),
				true,
				false);

		notifier.notify(new PasswordSecurityEvent(42L));

		verify(emailService).isConfigured();
		verifyNoMoreInteractions(emailService);
		verify(jdbc).update(anyString(), anyString(), eq(42L), eq("PASSWORD_NOTICE_UNAVAILABLE"), any());
	}
}
