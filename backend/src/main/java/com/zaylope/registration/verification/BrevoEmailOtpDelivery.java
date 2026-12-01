package com.zaylope.registration.verification;

import com.zaylope.registration.email.BrevoEmailService;

/**
 * Email OTP delivery adapter backed by {@link BrevoEmailService}.
 */
public class BrevoEmailOtpDelivery implements EmailOtpDelivery {

	static final String OTP_SUBJECT = "Your ZAYLOPE verification code";

	private final BrevoEmailService brevoEmailService;

	public BrevoEmailOtpDelivery(BrevoEmailService brevoEmailService) {
		this.brevoEmailService = brevoEmailService;
	}

	@Override
	public void sendCode(String emailAddress, String code) {
		if (brevoEmailService == null || !brevoEmailService.isConfigured()) {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.NOT_CONFIGURED);
		}
		brevoEmailService.sendEmail(emailAddress, OTP_SUBJECT, formatOtpMessage(code));
	}

	static String formatOtpMessage(String code) {
		return "Your six-digit verification code is " + code
				+ ". It expires in five minutes. Do not share this code with anyone.";
	}
}
