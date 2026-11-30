package com.zaylope.registration.verification;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ContactOtpDeliveryDispatcher {
    private final ContactOtpDeliveryStateService states;
    private final MobileOtpDelivery mobile;
    private final EmailOtpDelivery email;
    private final Clock clock;
    private final ConcurrentHashMap<String, Instant> dispatched = new ConcurrentHashMap<>();
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ContactOtpDeliveryDispatcher.class);
    public ContactOtpDeliveryDispatcher(ContactOtpDeliveryStateService states, MobileOtpDelivery mobile, EmailOtpDelivery email, Clock clock) {
        this.states = states; this.mobile = mobile; this.email = email; this.clock = clock;
    }
    @Async("loginOtpExecutor")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void dispatch(ContactOtpDispatchEvent event) {
        var expiration = states.expiration(event);
        if (expiration.isEmpty()) return;
        Instant now = clock.instant();
        dispatched.entrySet().removeIf(entry -> !now.isBefore(entry.getValue()));
        if (!now.isBefore(expiration.get()) || dispatched.putIfAbsent(event.issuanceId(), expiration.get()) != null) return;
        try {
            if (event.channel() == ApplicantVerificationChannel.MOBILE) {
                if (mobile instanceof DevelopmentOtpDelivery dev) dev.sendCode(event.channel(), event.destination(), event.code(), "CONTACT_VERIFICATION", expiration.get());
                else mobile.sendCode(event.destination(), event.code());
            } else {
                if (email instanceof DevelopmentOtpDelivery dev) dev.sendCode(event.channel(), event.destination(), event.code(), "CONTACT_VERIFICATION", expiration.get());
                else email.sendCode(event.destination(), event.code());
            }
        } catch (VerificationDeliveryUnavailableException failure) {
            markFailed(event, failure.reason().challengeStatus());
            LOGGER.warn("Contact verification delivery failed for channel={} reason={}", event.channel(), failure.reason().name());
            return;
        } catch (RuntimeException failure) {
            markFailed(event, VerificationDeliveryUnavailableException.Reason.TEMPORARY_UNAVAILABLE.challengeStatus());
            LOGGER.warn("Contact verification delivery failed for channel={} reason={}", event.channel(), VerificationDeliveryUnavailableException.Reason.TEMPORARY_UNAVAILABLE.name());
            return;
        }
        try {
            states.accepted(event);
        } catch (RuntimeException stateFailure) {
            LOGGER.error("Provider accepted contact verification delivery but the challenge state could not be updated for channel={}", event.channel());
        }
        String adapter;
        boolean mock;
        if (event.channel() == ApplicantVerificationChannel.MOBILE) {
            adapter = org.springframework.aop.support.AopUtils.getTargetClass(mobile).getName();
            mock = mobile.isMock();
        } else {
            adapter = org.springframework.aop.support.AopUtils.getTargetClass(email).getName();
            mock = email.isMock();
        }
        LOGGER.info("Contact verification delivery accepted: channel={} adapter={} mock={}", event.channel(), adapter, mock);
    }
    private void markFailed(ContactOtpDispatchEvent event, String failureStatus) {
            try { states.failed(event, failureStatus); }
            catch (RuntimeException stateFailure) { LOGGER.error("Could not persist failed contact delivery state for channel={}", event.channel()); }
    }
}
