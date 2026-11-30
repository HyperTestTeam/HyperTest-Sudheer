package com.zaylope.registration.verification;

import org.springframework.mail.MailException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public class SmtpEmailOtpDelivery implements EmailOtpDelivery {

	private final JavaMailSender mailSender;
	private final String fromAddress;
	private final boolean configured;

	public SmtpEmailOtpDelivery(JavaMailSender mailSender, String fromAddress) {
		this(mailSender, fromAddress, true);
	}

	public SmtpEmailOtpDelivery(JavaMailSender mailSender, String fromAddress, boolean configured) {
		this.mailSender = mailSender;
		this.fromAddress = fromAddress;
		this.configured = configured && fromAddress != null && !fromAddress.isBlank();
	}

	@Override
	public void sendCode(String emailAddress, String code) {
		if (!configured) {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.NOT_CONFIGURED);
		}
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(fromAddress);
		message.setTo(emailAddress);
		message.setSubject("Your ZAYLOPE verification code");
		message.setText("Your six-digit verification code is " + code
				+ ". It expires in five minutes. Do not share this code with anyone.");
		try {
			mailSender.send(message);
		} catch (MailAuthenticationException exception) {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.PROVIDER_REJECTED);
		} catch (MailException exception) {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.TEMPORARY_UNAVAILABLE);
		}
	}
}
