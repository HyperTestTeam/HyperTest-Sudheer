package com.zaylope.registration.credentials;

import com.zaylope.registration.config.ApplicantSessionProperties;
import com.zaylope.registration.session.ApplicantSessionPrincipal;
import com.zaylope.registration.session.ApplicantSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PasswordRecoveryControllerTest {

	private final PasswordRecoveryService service = mock(PasswordRecoveryService.class);
	private final ApplicantSessionService sessions = mock(ApplicantSessionService.class);
	private final ApplicantSessionProperties properties = mock(ApplicantSessionProperties.class);
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new PasswordRecoveryController(service, sessions, properties))
				.build();
	}

	@Test
	void passwordChangeClearsTheSessionInsteadOfIssuingAnother() throws Exception {
		ApplicantSessionPrincipal principal = new ApplicantSessionPrincipal(42L);
		when(service.change(principal, "current passphrase", "new passphrase", "new passphrase", "127.0.0.1"))
				.thenReturn(new PasswordRecoveryWriter.Changed("DASHBOARD"));

		mockMvc.perform(post("/api/v1/applicants/me/password/change")
						.requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE, principal)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"currentPassword\":\"current passphrase\",\"password\":\"new passphrase\",\"confirmPassword\":\"new passphrase\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.updated").value(true))
				.andExpect(jsonPath("$.eligibleStep").value("DASHBOARD"))
				.andExpect(jsonPath("$.sessionToken").doesNotExist());

		verify(sessions).clearSessionCookie(any());
		verify(sessions).clearOnboardingCookie(any());
		verify(sessions, never()).issueSessionCookie(any(), any());
	}
}
