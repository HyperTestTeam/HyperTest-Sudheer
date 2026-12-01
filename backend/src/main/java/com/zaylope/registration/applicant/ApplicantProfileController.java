package com.zaylope.registration.applicant;

import com.zaylope.registration.common.validation.ApplicantInputValidator;
import com.zaylope.registration.common.validation.ValidFullName;
import com.zaylope.registration.session.ApplicantSessionPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/applicants/me/profile")
public class ApplicantProfileController {

	private final ApplicantProfileService profileService;

	public ApplicantProfileController(ApplicantProfileService profileService) {
		this.profileService = profileService;
	}

	@GetMapping
	public ApplicantProfileResponse profile(
			@RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal) {
		return profileService.get(principal.applicantId());
	}

	@PutMapping
	public ApplicantProfileResponse update(
			@RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal,
			@Valid @RequestBody UpdateProfileRequest request) {
		return profileService.updateFullName(principal.applicantId(), request.fullName());
	}

	public record UpdateProfileRequest(
			@NotBlank(message = ApplicantInputValidator.FULL_NAME_MESSAGE)
			@Size(max = ApplicantInputValidator.MAX_FULL_NAME_LENGTH,
					message = ApplicantInputValidator.FULL_NAME_MESSAGE)
			@ValidFullName
			String fullName) {

		@Override
		public String toString() {
			return "UpdateProfileRequest[REDACTED]";
		}
	}
}
