package com.zaylope.registration.registration;

import com.zaylope.registration.auth.LoginOtpResponseTiming;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.exception.DuplicateEmailException;
import com.zaylope.registration.common.exception.MobileAlreadyVerifiedException;
import com.zaylope.registration.common.exception.MobileNumberAlreadyUsedException;
import com.zaylope.registration.common.validation.ApplicantInputValidator;
import com.zaylope.registration.verification.OtpAbuseGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.sql.SQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zaylope.registration.session.ApplicantSessionService;

@RestController
@RequestMapping("/api/v1/applicants")
public class ApplicantController {

	private static final Logger LOGGER = LoggerFactory.getLogger(ApplicantController.class);
	private static final ApplicantRegistrationResponse GENERIC_RESPONSE = new ApplicantRegistrationResponse(
			"If an eligible account matches, use sign-in or unfinished-registration recovery to continue.",
			"PENDING");

	private final ApplicantService applicantService;
	private final OtpAbuseGuard abuseGuard;
	private final ApplicantRepository applicantRepository;
	private final ApplicantSessionService sessionService;

	public ApplicantController(
			ApplicantService applicantService,
			OtpAbuseGuard abuseGuard) {
		this.applicantService = applicantService;
		this.abuseGuard = abuseGuard;
		this.applicantRepository = null;
		this.sessionService = null;
	}

	@Autowired
	public ApplicantController(
			ApplicantService applicantService,
			OtpAbuseGuard abuseGuard,
			ApplicantRepository applicantRepository,
			ApplicantSessionService sessionService) {
		this.applicantService = applicantService;
		this.abuseGuard = abuseGuard;
		this.applicantRepository = applicantRepository;
		this.sessionService = sessionService;
	}

	@PostMapping("/register")
	public ResponseEntity<ApplicantRegistrationResponse> register(
			@Valid @RequestBody ApplicantRegistrationRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		LoginOtpResponseTiming timing = LoginOtpResponseTiming.start();
		try {
			String email = ApplicantInputValidator.normalizeEmail(request.email());
			abuseGuard.checkRegistrationAttempt(email, httpRequest.getRemoteAddr());
			try {
				applicantService.register(request);
			} catch (DuplicateEmailException | MobileAlreadyVerifiedException
					| MobileNumberAlreadyUsedException conflict) {
				return ResponseEntity.status(HttpStatus.ACCEPTED).body(GENERIC_RESPONSE);
			} catch (DataIntegrityViolationException conflict) {
				if (isUniqueConstraintViolation(conflict)) {
					LOGGER.warn("Applicant registration uniqueness conflict; returning a generic response.");
					return ResponseEntity.status(HttpStatus.ACCEPTED).body(GENERIC_RESPONSE);
				}
				throw conflict;
			}
			if (applicantRepository != null && sessionService != null) {
				String normalizedMobile = IndianMobileNumber.normalize(request.mobileNumber());
				applicantRepository.findByMobileNumber(normalizedMobile).ifPresent(applicant ->
						sessionService.issueSessionCookie(
								httpResponse,
								sessionService.createFor(applicant)));
			}
			return ResponseEntity.status(HttpStatus.ACCEPTED).body(GENERIC_RESPONSE);
		} finally {
			timing.awaitDeadline();
		}
	}

	private static boolean isUniqueConstraintViolation(Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException
					&& (sqlException.getErrorCode() == 1062 || "23505".equals(sqlException.getSQLState()))) {
				return true;
			}
		}
		return false;
	}
}
