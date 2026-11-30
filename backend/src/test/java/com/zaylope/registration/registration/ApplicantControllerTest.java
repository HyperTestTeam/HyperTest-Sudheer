package com.zaylope.registration.registration;

import com.zaylope.registration.common.exception.DuplicateEmailException;
import com.zaylope.registration.common.exception.GlobalExceptionHandler;
import com.zaylope.registration.common.exception.MobileAlreadyVerifiedException;
import com.zaylope.registration.verification.OtpAbuseGuard;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApplicantControllerTest {

	private ApplicantService applicantService;
	private OtpAbuseGuard abuseGuard;
	private LocalValidatorFactoryBean validator;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		applicantService = org.mockito.Mockito.mock(ApplicantService.class);
		abuseGuard = Mockito.mock(OtpAbuseGuard.class);
		validator = new LocalValidatorFactoryBean();
		validator.afterPropertiesSet();
		mockMvc = MockMvcBuilders.standaloneSetup(new ApplicantController(
						applicantService, abuseGuard))
				.setControllerAdvice(new GlobalExceptionHandler())
				.setValidator(validator)
				.build();
	}

	@AfterEach
	void tearDown() {
		validator.close();
	}

	@Test
	void registrationReturnsGenericAcceptedResponseWithoutApplicantIdOrSessionCookie() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenReturn(new ApplicantRegistrationResult(
						new ApplicantRegistrationResponse("Registration draft created successfully", "DRAFT")));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "fullName": "Sai Sudheer",
								  "mobileNumber": "9876543210",
								  "email": "Kishore.Test+Work@EXAMPLE.COM"
								}
								""")
						.with(request -> {
							request.setRemoteAddr("203.0.113.9");
							return request;
						}))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If an eligible account matches, use sign-in or unfinished-registration recovery to continue."))
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.applicantId").doesNotExist())
				.andExpect(header().doesNotExist("Set-Cookie"));

		ArgumentCaptor<ApplicantRegistrationRequest> requestCaptor =
				ArgumentCaptor.forClass(ApplicantRegistrationRequest.class);
		verify(applicantService).register(requestCaptor.capture());
		org.junit.jupiter.api.Assertions.assertEquals("Sai Sudheer", requestCaptor.getValue().fullName());
		org.junit.jupiter.api.Assertions.assertEquals("9876543210", requestCaptor.getValue().mobileNumber());
		org.junit.jupiter.api.Assertions.assertEquals(
				"Kishore.Test+Work@EXAMPLE.COM", requestCaptor.getValue().email());
		verify(abuseGuard).checkRegistrationAttempt("Kishore.Test+Work@example.com", "203.0.113.9");
	}

	@Test
	void blankNameReturnsFieldValidationError() throws Exception {
		assertInvalidRequest("""
				{
				  "fullName": " ",
				  "mobileNumber": "9876543210",
				  "email": "kishore.test@example.com"
				}
				""", "fullName");
	}

	@Test
	void missingNameReturnsFieldValidationError() throws Exception {
		assertInvalidRequest("""
				{
				  "mobileNumber": "9876543210",
				  "email": "rahul@example.com"
				}
				""", "fullName");
	}

	@Test
	void malformedMobileReturnsFieldValidationError() throws Exception {
		assertInvalidRequest("""
				{
				  "fullName": "Rahul Kumar",
				  "mobileNumber": "not-a-number",
				  "email": "rahul@example.com"
				}
				""", "mobileNumber");
	}

	@Test
	void malformedEmailReturnsFieldValidationError() throws Exception {
		assertInvalidRequest("""
				{
				  "fullName": "Rahul Kumar",
				  "mobileNumber": "9876543210",
				  "email": "not-an-email"
				}
				""", "email");
	}

	@Test
	void databaseFailureReturnsServiceUnavailable() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new DataAccessResourceFailureException("database unavailable"));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"));
	}

	@Test
	void transactionCreationFailureReturnsSafeServiceUnavailableResponse() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new CannotCreateTransactionException("database authentication failed"));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
						containsString("authentication failed"))));
	}

	@Test
	void schemaMismatchIsNotReportedAsDatabaseUnavailableOrExposed() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new InvalidDataAccessResourceUsageException(
						"Table 'zaylope.mobile_registration_locks' doesn't exist"));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("DATABASE_CONFIGURATION_ERROR"))
				.andExpect(jsonPath("$.detail").value("The database schema is incompatible with this request."))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
						containsString("mobile_registration_locks"))));
	}

	@Test
	void databaseConstraintViolationReturnsTheSameGenericResponse() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new DataIntegrityViolationException(
						"duplicate key", new SQLException("duplicate key", "23000", 1062)));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If an eligible account matches, use sign-in or unfinished-registration recovery to continue."));
	}

	@Test
	void unrelatedDataIntegrityFailureIsNotMaskedAsAcceptedRegistration() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new DataIntegrityViolationException("invalid persisted state"));

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("REGISTRATION_CONFLICT"));
	}

	@Test
	void verifiedMobileRegistrationReturnsTheGenericResponse() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new MobileAlreadyVerifiedException());

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("PENDING"));
	}

	@Test
	void pendingMobileLockReturnsTheGenericResponse() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new com.zaylope.registration.common.exception.MobileNumberAlreadyUsedException());

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If an eligible account matches, use sign-in or unfinished-registration recovery to continue."));
	}

	@Test
	void duplicateEmailReturnsTheSameGenericResponse() throws Exception {
		when(applicantService.register(any(ApplicantRegistrationRequest.class)))
				.thenThrow(new DuplicateEmailException());

		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(validRequest()))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If an eligible account matches, use sign-in or unfinished-registration recovery to continue."));
	}

	private void assertInvalidRequest(String request, String field) throws Exception {
		mockMvc.perform(post("/api/v1/applicants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[?(@.field == '" + field + "')]").isNotEmpty());

		verify(applicantService, never()).register(any(ApplicantRegistrationRequest.class));
	}

	private String validRequest() {
		return """
				{
				  "fullName": "Sai Sudheer",
				  "mobileNumber": "9876543210",
				  "email": "kishore.test@example.com"
				}
				""";
	}
}
