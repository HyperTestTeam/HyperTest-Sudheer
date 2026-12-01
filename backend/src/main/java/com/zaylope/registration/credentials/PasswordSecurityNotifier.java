package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.email.BrevoEmailService;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Best-effort post-commit security notice via Brevo. No SMS adapter is invented and no delivery claim is fabricated. */
@Component
public class PasswordSecurityNotifier {
    static final String SUBJECT = "ZayloPe password security notice";
    static final String BODY = "Your ZayloPe password was updated. If you did not make this change, contact ZayloPe support immediately. This message contains no password or sign-in link.";

    private final ApplicantRepository applicants;
    private final ObjectProvider<BrevoEmailService> emailServiceProvider;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final boolean available;

    public PasswordSecurityNotifier(
            ApplicantRepository applicants,
            ObjectProvider<BrevoEmailService> emailServiceProvider,
            JdbcTemplate jdbc,
            Clock clock,
            @Value("${app.verification.email-enabled:false}") boolean enabled,
            @Value("${app.verification.mock-delivery:false}") boolean mock) {
        this.applicants = applicants;
        this.emailServiceProvider = emailServiceProvider;
        this.jdbc = jdbc;
        this.clock = clock;
        this.available = enabled && !mock;
    }

    @Async("loginOtpExecutor")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notify(PasswordSecurityEvent event) {
        String outcome = "PASSWORD_NOTICE_UNAVAILABLE";
        try {
            var applicant = applicants.findById(event.applicantId()).orElse(null);
            var emailService = emailServiceProvider.getIfAvailable();
            if (available && emailService != null && emailService.isConfigured()
                    && applicant != null && applicant.isTrustedEmailVerified()) {
                emailService.sendEmail(applicant.getEmail(), SUBJECT, BODY);
                outcome = "PASSWORD_NOTICE_ACCEPTED";
            }
        } catch (RuntimeException failure) {
            outcome = "PASSWORD_NOTICE_FAILED";
        }
        try {
            jdbc.update(
                    "INSERT INTO applicant_security_events (event_id,applicant_id,event_type,occurred_at) VALUES (?,?,?,?)",
                    UUID.randomUUID().toString(),
                    event.applicantId(),
                    outcome,
                    Timestamp.from(clock.instant()));
        } catch (RuntimeException auditUnavailable) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Password notification outcome could not be recorded");
        }
    }
}
