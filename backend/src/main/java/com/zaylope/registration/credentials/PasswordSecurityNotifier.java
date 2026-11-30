package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.ApplicantRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import org.springframework.transaction.annotation.*;

/** Best-effort post-commit security notice. No SMS adapter is invented and no delivery claim is fabricated. */
@Component
public class PasswordSecurityNotifier {
    private final ApplicantRepository applicants;private final ObjectProvider<JavaMailSender> sender;
    private final JdbcTemplate jdbc;private final Clock clock;private final String from;private final boolean available;
    public PasswordSecurityNotifier(ApplicantRepository applicants,ObjectProvider<JavaMailSender> sender,JdbcTemplate jdbc,Clock clock,
            @Value("${app.verification.email-from:}")String from,@Value("${app.verification.email-enabled:false}")boolean enabled,
            @Value("${app.verification.mock-delivery:false}")boolean mock){
        this.applicants=applicants;this.sender=sender;this.jdbc=jdbc;this.clock=clock;this.from=from;available=enabled&&!mock&&from!=null&&!from.isBlank();
    }
    @Async("loginOtpExecutor")
    @Transactional(propagation=Propagation.NOT_SUPPORTED)
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void notify(PasswordSecurityEvent event){
        String outcome="PASSWORD_NOTICE_UNAVAILABLE";
        try {
            var applicant=applicants.findById(event.applicantId()).orElse(null);var mail=sender.getIfAvailable();
            if(available&&mail!=null&&applicant!=null&&applicant.isTrustedEmailVerified()){
                var message=new SimpleMailMessage();message.setFrom(from);message.setTo(applicant.getEmail());
                message.setSubject("ZayloPe password security notice");
                message.setText("Your ZayloPe password was updated. If you did not make this change, contact ZayloPe support immediately. This message contains no password or sign-in link.");
                mail.send(message);outcome="PASSWORD_NOTICE_ACCEPTED";
            }
        }catch(RuntimeException failure){outcome="PASSWORD_NOTICE_FAILED";}
        try {jdbc.update("INSERT INTO applicant_security_events (event_id,applicant_id,event_type,occurred_at) VALUES (?,?,?,?)",
            UUID.randomUUID().toString(),event.applicantId(),outcome,Timestamp.from(clock.instant()));}
        catch(RuntimeException auditUnavailable){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Password notification outcome could not be recorded");}
    }
}
