package com.zaylope.registration.affiliate;

import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.exception.AffiliateAccessDeniedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DailyPromotionService {
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private final DailyPromotionRepository deliveries;
    private final ApplicantRepository applicants;
    private final AffiliateMembershipRepository memberships;
    private final MembershipActivationPolicy policy;
    private final Clock clock;

    public DailyPromotionService(DailyPromotionRepository deliveries, ApplicantRepository applicants,
            AffiliateMembershipRepository memberships, MembershipActivationPolicy policy, Clock clock) {
        this.deliveries = deliveries; this.applicants = applicants; this.memberships = memberships;
        this.policy = policy; this.clock = clock;
    }

    private void requireMember(long applicant) {
        if (!policy.canAccessMembershipBenefits(applicants.findById(applicant).orElse(null),
                memberships.findByApplicantId(applicant))) {
            throw new AffiliateAccessDeniedException("An active affiliate membership is required.");
        }
    }

    @Transactional
    public Claim claim(long applicant) {
        requireMember(applicant);
        Instant now = clock.instant();
        LocalDate day = now.atZone(ZONE).toLocalDate();
        String token = UUID.randomUUID().toString();
        String hash = hash(token);
        Instant expires = now.plusSeconds(30);
        deliveries.ensureRow(applicant, day, hash, expires);
        var row = deliveries.lock(applicant, day);
        if (row == null || !day.equals(clock.instant().atZone(ZONE).toLocalDate())) return new Claim(false, null, day);
        if (row.authorized() != null) return new Claim(false, null, day);
        if (!row.hash().equals(hash)) {
            if (row.expires().isAfter(now)) return new Claim(false, null, day);
            deliveries.reclaim(applicant, day, hash, expires);
        }
        return new Claim(true, token, day);
    }

    @Transactional
    public Authorization authorize(long applicant, Token request) {
        requireMember(applicant);
        Instant now = clock.instant();
        if (!request.day().equals(now.atZone(ZONE).toLocalDate())) return new Authorization(false, 0);
        // A token is issued only after a row exists. Unknown dates/tokens are rejected without insertion.
        var row = deliveries.lock(applicant, request.day());
        now = clock.instant();
        if (row == null || !request.day().equals(now.atZone(ZONE).toLocalDate())
                || !row.hash().equals(hash(request.token())) || !row.expires().isAfter(now)) return new Authorization(false, 0);
        if (row.authorized() == null) deliveries.authorize(applicant, request.day(), now);
        long remaining = Duration.between(now, request.day().plusDays(1).atStartOfDay(ZONE).toInstant()).toMillis();
        return new Authorization(true, remaining);
    }

    @Transactional
    public void acknowledge(long applicant, Token request) {
        requireMember(applicant);
        Instant now = clock.instant();
        if (!request.day().equals(now.atZone(ZONE).toLocalDate())) return;
        var row = deliveries.lock(applicant, request.day());
        if (row != null && request.day().equals(clock.instant().atZone(ZONE).toLocalDate())
                && row.authorized() != null && row.hash().equals(hash(request.token()))) {
            deliveries.acknowledge(applicant, request.day(), now);
        }
    }

    private static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    public record Claim(boolean eligible, String token, LocalDate day) {}
    public record Authorization(boolean authorized, long remainingDayMs) {}
    public record Token(@jakarta.validation.constraints.NotNull LocalDate day,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(
                regexp = "[0-9a-fA-F-]{36}") String token) {}
}
