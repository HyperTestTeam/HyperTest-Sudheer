package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.payment.PaymentOrderRepository;
import com.zaylope.registration.session.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicantPasswordWriter {
    static final Duration RECENT_WINDOW = ApplicantSessionService.RECENT_AUTHENTICATION_WINDOW;
    private final ApplicantRepository applicants;
    private final ApplicantAccessSessionRepository sessionRows;
    private final ApplicantPasswordCredentialRepository credentials;
    private final AffiliateMembershipRepository memberships;
    private final MembershipActivationPolicy policy;
    private final PaymentOrderRepository orders;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public ApplicantPasswordWriter(ApplicantRepository applicants, ApplicantAccessSessionRepository sessionRows,
            ApplicantPasswordCredentialRepository credentials,
            AffiliateMembershipRepository memberships, MembershipActivationPolicy policy,
            PaymentOrderRepository orders, JdbcTemplate jdbc, Clock clock) {
        this.applicants = applicants; this.sessionRows = sessionRows; this.credentials = credentials;
        this.memberships = memberships; this.policy = policy; this.orders = orders; this.jdbc = jdbc; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Status status(ApplicantSessionPrincipal principal) {
        requireScope(principal);
        Applicant applicant = applicants.findById(principal.applicantId()).orElseThrow(ApplicantPasswordWriter::unauthenticated);
        var row = sessionRows.findByTokenHash(ApplicantSessionService.hashToken(principal.sessionToken())).orElseThrow(ApplicantPasswordWriter::unauthenticated);
        requireSession(row, applicant, principal);
        return statusFor(applicant, row);
    }

    @Transactional
    public Created create(ApplicantSessionPrincipal principal, String encodedPassword) {
        requireScope(principal);
        // Match the existing applicant -> session lock order, including first-time creation across nodes.
        Applicant applicant = applicants.findByIdForUpdate(principal.applicantId()).orElseThrow(ApplicantPasswordWriter::unauthenticated);
        var row = sessionRows.findByTokenHashForUpdate(ApplicantSessionService.hashToken(principal.sessionToken())).orElseThrow(ApplicantPasswordWriter::unauthenticated);
        requireSession(row, applicant, principal);
        Status status = statusFor(applicant, row);
		if (!applicant.isContactVerified())
			throw new PasswordCreationException(HttpStatus.FORBIDDEN, "CONTACT_VERIFICATION_REQUIRED", "Verify a mobile number or email address before setting a password.");
        if (status.configured()) throw new PasswordCreationException(HttpStatus.CONFLICT, "PASSWORD_ALREADY_CONFIGURED", "A password is already configured. It cannot be overwritten here.");
        if ("RESTRICTED".equals(status.eligibleStep())) throw new PasswordCreationException(HttpStatus.FORBIDDEN, "ACCOUNT_RESTRICTED", "This account cannot create a password. Contact support.");
        if (!status.recentAuthentication()) throw new PasswordCreationException(HttpStatus.PRECONDITION_REQUIRED, "RECENT_AUTHENTICATION_REQUIRED", "Sign in again using OTP or Google before creating a password.");
        Instant now = clock.instant();
        credentials.saveAndFlush(new ApplicantPasswordCredential(principal.applicantId(), encodedPassword, now));
        jdbc.update("INSERT INTO applicant_security_events (event_id,applicant_id,event_type,occurred_at) VALUES (?,?,'PASSWORD_CREATED',?)",
            UUID.randomUUID().toString(), principal.applicantId(), Timestamp.from(now));
        // Keep the already-authenticated cookie valid so a client can reconcile status after a lost response.
        return new Created(principal.sessionToken(), status.eligibleStep());
    }

    private Status statusFor(Applicant applicant, ApplicantAccessSession row) {
        Instant now = clock.instant();
        Instant deadline = row.getCreatedAt().plus(RECENT_WINDOW);
        var membership = memberships.findByApplicantId(applicant.getApplicantId());
        boolean pending = !applicant.isPaymentPaid() && orders.findTopByApplicantIdAndStatusOrderByCreatedAtDesc(applicant.getApplicantId(), "CREATED").isPresent();
        var credential = credentials.findByApplicantId(applicant.getApplicantId());
        // A damaged row is not an absent credential: fail closed rather than permitting overwrite.
        if (credential.isPresent() && !credential.get().isUsableForAuthentication()) {
            throw new PasswordCreationException(HttpStatus.SERVICE_UNAVAILABLE, "PASSWORD_STATUS_UNAVAILABLE", "Password availability cannot be confirmed. Please retry later.");
        }
        return new Status(credential.isPresent(),
            !row.getCreatedAt().isAfter(now) && now.isBefore(deadline), now, deadline,
            policy.resolveDestination(applicant, membership, pending));
    }
    private void requireSession(ApplicantAccessSession row, Applicant applicant, ApplicantSessionPrincipal principal) {
        if (!row.authorizes(principal.applicantId(), clock.instant()) || !applicant.isContactVerified()) throw unauthenticated();
    }
    private static void requireScope(ApplicantSessionPrincipal principal) {
        if (principal == null || principal.sessionScope() != ApplicantSessionScope.AUTHENTICATED
                || principal.sessionToken() == null || principal.sessionToken().length() != 43) throw unauthenticated();
    }
    private static PasswordCreationException unauthenticated() {
        return new PasswordCreationException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Trusted authentication is required.");
    }
    public record Status(boolean configured, boolean recentAuthentication, Instant serverTime,
            Instant recentAuthenticationExpiresAt, String eligibleStep) {}
    public record Created(String sessionToken, String eligibleStep) {
        @Override public String toString() { return "Created[sessionToken=REDACTED]"; }
    }
}
