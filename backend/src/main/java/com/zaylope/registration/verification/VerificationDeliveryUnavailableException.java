package com.zaylope.registration.verification;

public class VerificationDeliveryUnavailableException extends RuntimeException {
	public enum Reason {
		NOT_CONFIGURED("DELIVERY_NOT_CONFIGURED"),
		PROVIDER_REJECTED("DELIVERY_REJECTED"),
		TEMPORARY_UNAVAILABLE("DELIVERY_TEMPORARY");

		private final String challengeStatus;

		Reason(String challengeStatus) {
			this.challengeStatus = challengeStatus;
		}

		public String challengeStatus() {
			return challengeStatus;
		}
	}

	private final Reason reason;

	public VerificationDeliveryUnavailableException() {
		this(Reason.TEMPORARY_UNAVAILABLE);
	}

	public VerificationDeliveryUnavailableException(Reason reason) {
		super(null, null, false, false);
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}
}
