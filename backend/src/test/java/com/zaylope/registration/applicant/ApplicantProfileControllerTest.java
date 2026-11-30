package com.zaylope.registration.applicant;

import com.zaylope.registration.common.exception.GlobalExceptionHandler;
import com.zaylope.registration.session.ApplicantSessionPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApplicantProfileControllerTest {

	private final ApplicantProfileService profileService = mock(ApplicantProfileService.class);
	private LocalValidatorFactoryBean validator;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		validator = new LocalValidatorFactoryBean();
		validator.afterPropertiesSet();
		mockMvc = MockMvcBuilders.standaloneSetup(new ApplicantProfileController(profileService))
				.setControllerAdvice(new GlobalExceptionHandler())
				.setValidator(validator)
				.build();
	}

	@AfterEach
	void tearDown() {
		validator.close();
	}

	@Test
	void readsOnlyTheApplicantFromTheAuthenticatedSession() throws Exception {
		when(profileService.get(42L)).thenReturn(new ApplicantProfileResponse(
				"Arjun K Nair", "+919876543210", "arjun@example.test", true, false));

		mockMvc.perform(get("/api/v1/applicants/me/profile")
						.requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE, new ApplicantSessionPrincipal(42L)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fullName").value("Arjun K Nair"))
				.andExpect(jsonPath("$.mobileNumber").value("+919876543210"))
				.andExpect(jsonPath("$.emailAddress").value("arjun@example.test"))
				.andExpect(jsonPath("$.mobileVerified").value(true))
				.andExpect(jsonPath("$.emailVerified").value(false))
				.andExpect(jsonPath("$.applicantId").doesNotExist());

		verify(profileService).get(42L);
	}

	@Test
	void updatesOnlyTheNameAndRejectsInvalidNameInput() throws Exception {
		when(profileService.updateFullName(42L, "Arjun K Nair")).thenReturn(new ApplicantProfileResponse(
				"Arjun K Nair", "+919876543210", "arjun@example.test", true, false));

		mockMvc.perform(put("/api/v1/applicants/me/profile")
						.requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE, new ApplicantSessionPrincipal(42L))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"fullName\":\"Arjun K Nair\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fullName").value("Arjun K Nair"));

		mockMvc.perform(put("/api/v1/applicants/me/profile")
						.requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE, new ApplicantSessionPrincipal(42L))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"fullName\":\"Arjun 123\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

		verify(profileService).updateFullName(42L, "Arjun K Nair");
	}
}
