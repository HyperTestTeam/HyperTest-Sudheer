package com.zaylope.registration.verification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development-only OTP capture adapter.
 * Never active in production or staging; captures random, expiring OTPs in memory for isolated local testing.
 * Console display requires explicit dev/test profile, mock-delivery=true, mock-console-enabled=true,
 * and an isolated test datasource or explicit loopback-only local application preview.
 */
public final class DevelopmentOtpDelivery implements MobileOtpDelivery, EmailOtpDelivery {
    private static final Logger LOGGER = LoggerFactory.getLogger(DevelopmentOtpDelivery.class);
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final int MAX_ENTRIES = 100;

    public record CapturedOtp(
            String destination,
            String channel,
            String purpose,
            String code,
            Instant capturedAt,
            Instant expiresAt) {}

    private final Clock clock;
    private final boolean consoleDisplayEnabled;
    private final Map<String, CapturedOtp> capturedByDestination = new ConcurrentHashMap<>();

    public DevelopmentOtpDelivery() {
        this(Clock.systemUTC(), false);
    }

    DevelopmentOtpDelivery(Clock clock) {
        this(clock, false);
    }

    public DevelopmentOtpDelivery(Clock clock, boolean consoleDisplayEnabled) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.consoleDisplayEnabled = consoleDisplayEnabled;
    }

    @Override
    public boolean isMock() {
        return true;
    }

    public boolean isConsoleDisplayEnabled() {
        return consoleDisplayEnabled;
    }

    @Override
    public void sendCode(String destination, String code) {
        sendCode(destination, code, "CONTACT_VERIFICATION", null);
    }

    public void sendCode(String destination, String code, String purpose, Instant authoritativeExpiresAt) {
        ApplicantVerificationChannel channel = destination != null && destination.contains("@")
                ? ApplicantVerificationChannel.EMAIL
                : ApplicantVerificationChannel.MOBILE;
        sendCode(channel, destination, code, purpose, authoritativeExpiresAt);
    }

    public void sendCode(
            ApplicantVerificationChannel channel,
            String destination,
            String code,
            String purpose,
            Instant authoritativeExpiresAt) {
        Objects.requireNonNull(channel, "channel");
        if (destination == null || destination.isBlank() || code == null || code.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        evictExpired(now);
        if (capturedByDestination.size() >= MAX_ENTRIES) {
            capturedByDestination.clear();
        }
        String trimmed = destination.trim();
        String channelName = channel.name();
        String effectivePurpose = (purpose == null || purpose.isBlank()) ? "CONTACT_VERIFICATION" : purpose.trim();
        Instant expiresAt = authoritativeExpiresAt != null ? authoritativeExpiresAt : now.plus(OTP_TTL);
        String key = trimmed.toLowerCase();
        capturedByDestination.put(key, new CapturedOtp(trimmed, channelName, effectivePurpose, code, now, expiresAt));

        if (consoleDisplayEnabled) {
            String masked = channel == ApplicantVerificationChannel.EMAIL
                    ? ApplicantContactMasker.maskEmail(trimmed)
                    : ApplicantContactMasker.maskMobile(trimmed);
            LOGGER.info(
                    "LOCAL DEV MOCK OTP | channel={} | purpose={} | recipient={} | code={} | expiresAt={}",
                    channelName,
                    effectivePurpose,
                    masked,
                    code,
                    expiresAt);
        } else {
            LOGGER.info("LOCAL DEVELOPMENT OTP captured in memory for channel={} purpose={}; no external provider connected",
                    channelName, effectivePurpose);
        }
    }

    public Optional<CapturedOtp> peekLatestForTesting(String destination) {
        if (destination == null || destination.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        evictExpired(now);
        return Optional.ofNullable(capturedByDestination.get(destination.trim().toLowerCase()));
    }

    public Optional<CapturedOtp> consumeLatestForTesting(String destination) {
        if (destination == null || destination.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        evictExpired(now);
        return Optional.ofNullable(capturedByDestination.remove(destination.trim().toLowerCase()));
    }

    private void evictExpired(Instant now) {
        capturedByDestination.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    }
}
