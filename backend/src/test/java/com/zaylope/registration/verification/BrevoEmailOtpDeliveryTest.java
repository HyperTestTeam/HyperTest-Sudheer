package com.zaylope.registration.verification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.zaylope.registration.email.BrevoEmailService;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException.Reason;
import org.junit.jupiter.api.Test;

class BrevoEmailOtpDeliveryTest {

	@Test
	void missingProviderConfigurationIsReportedWithoutCallingBrevoSend() {
		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(false);
		var delivery = new BrevoEmailOtpDelivery(emailService);

		var failure = assertThrows(
				VerificationDeliveryUnavailableException.class,
				() -> delivery.sendCode("applicant@example.test", "001234"));

		assertEquals(Reason.NOT_CONFIGURED, failure.reason());
		verify(emailService).isConfigured();
		verifyNoMoreInteractions(emailService);
	}

	@Test
	void sendsOtpWithPreservedSubjectAndFiveMinuteExpiryMessage() {
		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(true);
		var delivery = new BrevoEmailOtpDelivery(emailService);

		delivery.sendCode("applicant@example.test", "001234");

		verify(emailService).sendEmail(
				"applicant@example.test",
				"Your ZAYLOPE verification code",
				"Your six-digit verification code is 001234. It expires in five minutes. Do not share this code with anyone.");
	}

	@Test
	void providerRejectionAndTemporaryFailurePropagateWithoutSensitiveDetails() {
		BrevoEmailService emailService = mock(BrevoEmailService.class);
		when(emailService.isConfigured()).thenReturn(true);
		doThrow(new VerificationDeliveryUnavailableException(Reason.PROVIDER_REJECTED))
				.when(emailService)
				.sendEmail(
						"applicant@example.test",
						"Your ZAYLOPE verification code",
						"Your six-digit verification code is 001234. It expires in five minutes. Do not share this code with anyone.");

		var delivery = new BrevoEmailOtpDelivery(emailService);
		var failure = assertThrows(
				VerificationDeliveryUnavailableException.class,
				() -> delivery.sendCode("applicant@example.test", "001234"));

		assertEquals(Reason.PROVIDER_REJECTED, failure.reason());
		assertNull(failure.getCause());
		assertNull(failure.getMessage());
	}
}
