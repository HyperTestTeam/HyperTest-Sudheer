package com.zaylope.registration.applicant;

import com.zaylope.registration.common.exception.ApplicantNotFoundException;
import com.zaylope.registration.common.exception.InvalidRegistrationInputException;
import com.zaylope.registration.common.validation.ApplicantInputValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicantProfileService {

	private final ApplicantRepository applicantRepository;

	public ApplicantProfileService(ApplicantRepository applicantRepository) {
		this.applicantRepository = applicantRepository;
	}

	@Transactional(readOnly = true)
	public ApplicantProfileResponse get(long applicantId) {
		return response(requireApplicant(applicantId));
	}

	@Transactional
	public ApplicantProfileResponse updateFullName(long applicantId, String requestedFullName) {
		Applicant applicant = applicantRepository.findByIdForUpdate(applicantId)
				.orElseThrow(ApplicantNotFoundException::new);
		String fullName = ApplicantInputValidator.normalizeFullName(requestedFullName);
		if (fullName == null) {
			throw new InvalidRegistrationInputException(
					"fullName",
					ApplicantInputValidator.FULL_NAME_MESSAGE);
		}
		applicant.updateFullName(fullName);
		return response(applicantRepository.saveAndFlush(applicant));
	}

	private Applicant requireApplicant(long applicantId) {
		return applicantRepository.findById(applicantId)
				.orElseThrow(ApplicantNotFoundException::new);
	}

	private static ApplicantProfileResponse response(Applicant applicant) {
		return new ApplicantProfileResponse(
				applicant.getFullName(),
				applicant.getMobileNumber(),
				applicant.getEmail(),
				applicant.isMobileVerified(),
				applicant.isTrustedEmailVerified());
	}
}
