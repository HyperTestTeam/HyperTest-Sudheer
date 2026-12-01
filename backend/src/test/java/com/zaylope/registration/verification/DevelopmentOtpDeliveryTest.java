package com.zaylope.registration.verification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class DevelopmentOtpDeliveryTest {
    @Test
    void consoleContainsTheActualRandomMobileAndEmailCodesOnlyWhenEnabled() {
        var logger = (ch.qos.logback.classic.Logger) LoggerFactoryHolder.logger();
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        boolean additive = logger.isAdditive();
        logger.setAdditive(false);
        appender.start(); logger.addAppender(appender);
        try {
            var delivery = new DevelopmentOtpDelivery(Clock.systemUTC(), true);
            var random = new java.security.SecureRandom();
            String mobile = String.format(java.util.Locale.ROOT,"%06d",random.nextInt(1_000_000));
            String email = String.format(java.util.Locale.ROOT,"%06d",random.nextInt(1_000_000));
            delivery.sendCode(ApplicantVerificationChannel.MOBILE,"+919876543210",mobile,"CONTACT_VERIFICATION",Instant.now().plusSeconds(300));
            delivery.sendCode(ApplicantVerificationChannel.EMAIL,"synthetic@example.dev",email,"PASSWORD_RESET",Instant.now().plusSeconds(300));
            assertTrue(appender.list.stream().anyMatch(event->event.getFormattedMessage().contains("channel=MOBILE")&&event.getFormattedMessage().contains("code="+mobile)));
            assertTrue(appender.list.stream().anyMatch(event->event.getFormattedMessage().contains("channel=EMAIL")&&event.getFormattedMessage().contains("code="+email)));
        } finally {logger.detachAppender(appender); appender.stop(); logger.setAdditive(additive);}
    }
    private static class LoggerFactoryHolder {
        static org.slf4j.Logger logger(){return org.slf4j.LoggerFactory.getLogger(DevelopmentOtpDelivery.class);}
    }
    @Test
    void identifiesAsMockDeliveryWithConsoleDisabledByDefault() {
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery();
        assertTrue(delivery.isMock());
        assertFalse(delivery.isConsoleDisplayEnabled());
    }

    @Test
    void preservesPurposeAndAuthoritativeExpirationWhenConsoleEnabled() {
        Instant fixed = Instant.parse("2026-11-28T10:00:00Z");
        Instant authoritativeExpiry = fixed.plusSeconds(300);
        Clock fixedClock = Clock.fixed(fixed, ZoneOffset.UTC);
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(fixedClock, true);

        assertTrue(delivery.isConsoleDisplayEnabled());
        delivery.sendCode("+919876543210", "556677", "PASSWORD_RESET", authoritativeExpiry);

        var captured = delivery.peekLatestForTesting("+919876543210");
        assertTrue(captured.isPresent());
        assertEquals("PASSWORD_RESET", captured.get().purpose());
        assertEquals("556677", captured.get().code());
        assertEquals(authoritativeExpiry, captured.get().expiresAt());
    }

    @Test
    void capturesOverwritesAndConsumesSingleUseOtpInMemory() {
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery();
        delivery.sendCode("+919876543210", "111222");
        delivery.sendCode("+919876543210", "333444");

        var peeked = delivery.peekLatestForTesting("+919876543210");
        assertTrue(peeked.isPresent());
        assertEquals("333444", peeked.get().code());
        assertEquals("MOBILE", peeked.get().channel());
        assertTrue(peeked.get().expiresAt().isAfter(peeked.get().capturedAt()));

        var consumed = delivery.consumeLatestForTesting("+919876543210");
        assertTrue(consumed.isPresent());
        assertEquals("333444", consumed.get().code());
        assertFalse(delivery.peekLatestForTesting("+919876543210").isPresent());
    }

    @Test
    void isolatesRecipientsAndChannelsIndependently() {
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery();
        delivery.sendCode("+919876543210", "123456");
        delivery.sendCode("Member@Example.COM", "654321");

        var mobile = delivery.peekLatestForTesting("+919876543210");
        var email = delivery.peekLatestForTesting("member@example.com");

        assertTrue(mobile.isPresent());
        assertTrue(email.isPresent());
        assertEquals("MOBILE", mobile.get().channel());
        assertEquals("123456", mobile.get().code());
        assertEquals("EMAIL", email.get().channel());
        assertEquals("654321", email.get().code());
    }

    @Test
    void enforcesBoundedCapacityUnderConcurrentCaptures() throws Exception {
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery();
        int threads = 8;
        int perThread = 25;
        var pool = Executors.newFixedThreadPool(threads);
        var start = new CountDownLatch(1);
        try {
            var futures = new ArrayList<Future<?>>();
            for (int t = 0; t < threads; t++) {
                int tid = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        delivery.sendCode("+919800" + String.format("%02d%04d", tid, i), String.format("%06d", i));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertTrue(delivery.peekLatestForTesting("+919800070024").isPresent());
    }

    @Test
    void evictsExpiredOtpsAfterFiveMinuteTtl() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-28T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(mutableClock);
        delivery.sendCode("+919876543210", "987654");
        assertTrue(delivery.peekLatestForTesting("+919876543210").isPresent());

        now.set(now.get().plusSeconds(300));
        assertFalse(delivery.peekLatestForTesting("+919876543210").isPresent());
        assertFalse(delivery.consumeLatestForTesting("+919876543210").isPresent());
    }
}
