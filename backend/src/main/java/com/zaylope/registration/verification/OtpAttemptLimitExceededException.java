package com.zaylope.registration.verification;

import java.time.Duration;
import java.time.Instant;

public class OtpAttemptLimitExceededException extends RuntimeException {
	private final Instant serverTime;
	private final Instant retryAt;
	private final long retryAfterSeconds;

	public OtpAttemptLimitExceededException() {
		this.serverTime = null;
		this.retryAt = null;
		this.retryAfterSeconds = 60;
	}

	public OtpAttemptLimitExceededException(Instant serverTime, Instant retryAt) {
		this.serverTime = serverTime;
		this.retryAt = retryAt;
		this.retryAfterSeconds = Math.max(1, (Duration.between(serverTime, retryAt).toMillis() + 999) / 1000);
	}

	public Instant serverTime() {
		return serverTime;
	}

	public Instant retryAt() {
		return retryAt;
	}

	public long retryAfterSeconds() {
		return retryAfterSeconds;
	}
}
