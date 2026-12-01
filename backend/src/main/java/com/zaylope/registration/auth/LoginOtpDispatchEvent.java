package com.zaylope.registration.auth;

import com.zaylope.registration.verification.ApplicantVerificationChannel;

public record LoginOtpDispatchEvent(
		String issuanceId,
		ApplicantVerificationChannel channel,
		String destination,
		String code,
		String purpose) {
	public LoginOtpDispatchEvent(
			String issuanceId,
			ApplicantVerificationChannel channel,
			String destination,
			String code) {
		this(issuanceId, channel, destination, code, "AUTH_CHALLENGE");
	}

	@Override public String toString() { return "LoginOtpDispatchEvent[redacted]"; }
}
