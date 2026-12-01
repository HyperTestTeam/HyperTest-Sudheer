package com.zaylope.registration.affiliate;

import com.zaylope.registration.session.ApplicantSessionPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/applicants/me/promotions/daily")
public class DailyPromotionController {
    private final DailyPromotionService service;
    public DailyPromotionController(DailyPromotionService service) { this.service = service; }

    @PostMapping("/claim")
    public DailyPromotionService.Claim claim(
            @RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal) {
        return service.claim(principal.applicantId());
    }

    @PostMapping("/authorize")
    public DailyPromotionService.Authorization authorize(
            @RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal,
            @Valid @RequestBody DailyPromotionService.Token request) {
        return service.authorize(principal.applicantId(), request);
    }

    @PostMapping("/displayed")
    public ResponseEntity<Void> displayed(
            @RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal,
            @Valid @RequestBody DailyPromotionService.Token request) {
        service.acknowledge(principal.applicantId(), request);
        return ResponseEntity.noContent().build();
    }
}
