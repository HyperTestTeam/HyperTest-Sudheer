package com.zaylope.registration.affiliate;

import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.exception.AffiliateAccessDeniedException;
import java.time.*;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DailyPromotionServiceTest {
    final DailyPromotionRepository repository = mock(DailyPromotionRepository.class);
    final ApplicantRepository applicants = mock(ApplicantRepository.class);
    final AffiliateMembershipRepository memberships = mock(AffiliateMembershipRepository.class);
    final MembershipActivationPolicy policy = mock(MembershipActivationPolicy.class);
    final AtomicReference<Instant> time = new AtomicReference<>(Instant.parse("2026-11-28T18:29:59Z"));
    final Clock clock = new Clock() {
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return time.get(); }
    };
    final DailyPromotionService service = new DailyPromotionService(repository, applicants, memberships, policy, clock);
    final AtomicReference<DailyPromotionRepository.Delivery> stored = new AtomicReference<>();
    @BeforeEach void setup() {
        when(applicants.findById(anyLong())).thenReturn(Optional.of(mock(Applicant.class)));
        when(memberships.findByApplicantId(anyLong())).thenReturn(Optional.empty());
        when(policy.canAccessMembershipBenefits(any(), any())).thenReturn(true);
        doAnswer(call -> {
            stored.compareAndSet(null, new DailyPromotionRepository.Delivery(call.getArgument(2), call.getArgument(3), null, null));
            return null;
        }).when(repository).ensureRow(anyLong(), any(), anyString(), any());
        when(repository.lock(anyLong(), any())).thenAnswer(call -> stored.get());
        doAnswer(call -> {
            stored.set(new DailyPromotionRepository.Delivery(call.getArgument(2), call.getArgument(3), null, null)); return null;
        }).when(repository).reclaim(anyLong(), any(), anyString(), any());
        doAnswer(call -> {
            var row = stored.get(); stored.set(new DailyPromotionRepository.Delivery(row.hash(), row.expires(), call.getArgument(2), null)); return null;
        }).when(repository).authorize(anyLong(), any(), any());
    }
    DailyPromotionService.Token token(DailyPromotionService.Claim claim) {
        return new DailyPromotionService.Token(claim.day(), claim.token());
    }
    @Test void claimUsesKolkataDayAndStoresHashInsteadOfToken() {
        var claim = service.claim(42);
        assertTrue(claim.eligible()); assertEquals(LocalDate.parse("2026-11-28"), claim.day());
        assertEquals(64, stored.get().hash().length()); assertNotEquals(claim.token(), stored.get().hash());
        verify(repository).ensureRow(eq(42L), eq(claim.day()), anyString(), eq(time.get().plusSeconds(30)));
    }
    @Test void liveClaimRejectsAnotherTabOrDevice() {
        assertTrue(service.claim(42).eligible()); assertFalse(service.claim(42).eligible());
    }
    @Test void expiredAbandonedClaimCanBeReclaimedAndOldTokenIsRejected() {
        time.set(Instant.parse("2026-11-28T10:00:00Z"));
        var old = service.claim(42); time.set(time.get().plusSeconds(31));
        var replacement = service.claim(42); assertTrue(replacement.eligible());
        assertFalse(service.authorize(42, token(old)).authorized());
        assertTrue(service.authorize(42, token(replacement)).authorized());
    }
    @Test void authorizationConsumesDayEvenIfDisplayAcknowledgementIsLost() {
        var claim = service.claim(42);
        assertTrue(service.authorize(42, token(claim)).authorized());
        assertFalse(service.claim(42).eligible());
        verify(repository, never()).acknowledge(anyLong(), any(), any());
    }
    @Test void authorizationRetryIsIdempotentAndReportsMidnightDeadline() {
        var claim = service.claim(42);
        assertEquals(1000, service.authorize(42, token(claim)).remainingDayMs());
        assertTrue(service.authorize(42, token(claim)).authorized());
        verify(repository, times(1)).authorize(eq(42L), any(), any());
    }
    @Test void midnightRejectsPreviousDayClaim() {
        var claim = service.claim(42); time.set(Instant.parse("2026-11-28T18:30:00Z"));
        assertFalse(service.authorize(42, token(claim)).authorized());
        service.acknowledge(42, token(claim));
        verify(repository, never()).acknowledge(anyLong(), any(), any());
        stored.set(null); assertEquals(LocalDate.parse("2026-11-29"), service.claim(42).day());
    }
    @Test void expiredClaimCannotAuthorize() {
        time.set(Instant.parse("2026-11-28T10:00:00Z"));
        var claim = service.claim(42); time.set(time.get().plusSeconds(30));
        assertFalse(service.authorize(42, token(claim)).authorized());
    }
    @Test void acknowledgementRequiresAuthorization() {
        var claim = service.claim(42); service.acknowledge(42, token(claim));
        verify(repository, never()).acknowledge(anyLong(), any(), any());
        service.authorize(42, token(claim)); service.acknowledge(42, token(claim));
        verify(repository).acknowledge(eq(42L), eq(claim.day()), any());
    }
    @Test void foreignOwnerOrUnknownTokenCannotAuthorizeOrAcknowledge() {
        var claim = service.claim(42);
        when(repository.lock(eq(99L), any())).thenReturn(null);
        assertFalse(service.authorize(99, token(claim)).authorized()); service.acknowledge(99, token(claim));
        var invalid = new DailyPromotionService.Token(claim.day(), "00000000-0000-0000-0000-000000000000");
        assertFalse(service.authorize(42, invalid).authorized());
        verify(repository, never()).authorize(anyLong(), any(), any());
    }
    @Test void membershipIsRecheckedForEveryMutation() {
        var claim = service.claim(42);
        when(policy.canAccessMembershipBenefits(any(), any())).thenReturn(false);
        assertThrows(AffiliateAccessDeniedException.class, () -> service.claim(42));
        assertThrows(AffiliateAccessDeniedException.class, () -> service.authorize(42, token(claim)));
        assertThrows(AffiliateAccessDeniedException.class, () -> service.acknowledge(42, token(claim)));
    }
    @Test void databaseFailurePropagatesWithoutAlteringMembership() {
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"))
            .when(repository).ensureRow(anyLong(), any(), anyString(), any());
        assertThrows(org.springframework.dao.DataAccessException.class, () -> service.claim(42));
        verify(applicants, never()).save(any()); verify(memberships, never()).save(any());
    }
}
