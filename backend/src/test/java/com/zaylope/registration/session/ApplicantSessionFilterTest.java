package com.zaylope.registration.session;

import com.zaylope.registration.config.ApplicantSessionProperties;
import jakarta.servlet.FilterChain;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.mockito.Mockito;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicantSessionFilterTest {

	@Test void expiredAndAnonymousLogoutReachCookieCleanupButLogoutAllRemainsProtected() throws Exception {
		for (boolean cookie : new boolean[]{false, true}) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
			request.setServletPath("/api/v1/auth/logout");
			if (cookie) request.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "expired"));
			MockHttpServletResponse response = new MockHttpServletResponse();
			filter.doFilter(request, response, filterChain);
			assertEquals(200, response.getStatus());
		}
		Mockito.verify(filterChain, Mockito.times(2)).doFilter(Mockito.any(), Mockito.any());
		MockHttpServletRequest all = new MockHttpServletRequest("POST", "/api/v1/auth/logout-all");
		all.setServletPath("/api/v1/auth/logout-all");
		MockHttpServletResponse denied = new MockHttpServletResponse(); filter.doFilter(all, denied, filterChain);
		assertEquals(401, denied.getStatus());
	}

	@Test void idOnlyLegacyLookupCannotUpgradeAnUnknownSession() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		when(applicantSessionService.findActiveApplicantId("legacy")).thenReturn(Optional.of(42L));
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/applicants/me/membership");
		request.setServletPath("/api/v1/applicants/me/membership");
		request.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "legacy"));
		MockHttpServletResponse response = new MockHttpServletResponse(); filter.doFilter(request, response, filterChain);
		assertEquals(401, response.getStatus()); verify(filterChain, never()).doFilter(request, response);
	}

	private final ApplicantSessionService applicantSessionService = Mockito.mock(ApplicantSessionService.class);
	private final ApplicantSessionProperties properties = Mockito.mock(ApplicantSessionProperties.class);
	private final com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository passwordCredentials =
			Mockito.mock(com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository.class);
	private final FilterChain filterChain = Mockito.mock(FilterChain.class);
	private final ApplicantSessionFilter filter =
			new ApplicantSessionFilter(applicantSessionService, properties, new ObjectMapper(), passwordCredentials,
					new com.zaylope.registration.credentials.PasswordCreationConfiguration.PasswordCreationFeature(false));

	@Test
	void requiresAnActiveSessionForApplicantOwnedRoutes() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/me/documents");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
		org.junit.jupiter.api.Assertions.assertTrue(
				response.getContentAsString().contains("\"code\":\"UNAUTHENTICATED\""));
		verify(filterChain, never()).doFilter(request, response);
	}

	@Test
	void requiresAnActiveSessionToRetrieveDocumentContent() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/me/documents/document-1/content");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
		verify(filterChain, never()).doFilter(request, response);
	}

	@Test
	void requiresAnActiveApplicantSessionForVerificationEndpoints() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/me/verification/email/send");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
		verify(filterChain, never()).doFilter(request, response);
	}

	@Test
	void providesApplicantIdentityOnlyForAnActiveSessionCookie() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		when(applicantSessionService.findActiveSession("active-session")).thenReturn(Optional.of(
				new ApplicantAccessSessionRepository.ActiveSessionProjection(42L, ApplicantSessionScope.AUTHENTICATED)));
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/me/documents");
		request.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "active-session"));
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		ApplicantSessionPrincipal principal = assertInstanceOf(
				ApplicantSessionPrincipal.class,
				request.getAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE));
		assertEquals(42L, principal.applicantId());
		verify(applicantSessionService).findActiveSession("active-session");
		verify(filterChain).doFilter(request, response);
	}

	@Test
	void registrationEndpointDoesNotRequireAnApplicantSession() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/register");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.OK.value(), response.getStatus());
		verify(applicantSessionService, never()).findActiveApplicantId(Mockito.any());
		verify(filterChain).doFilter(request, response);
	}

	@Test
	void sessionDiscoveryEndpointDoesNotRequireAnApplicantSession() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/auth/session");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.OK.value(), response.getStatus());
		verify(filterChain).doFilter(request, response);
	}

	@Test
	void distinguishesMissingCookieFromAnExpiredOrInvalidCookie() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		when(applicantSessionService.findActiveApplicantId("expired-session")).thenReturn(Optional.empty());
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setServletPath("/api/v1/applicants/me/verification/status");
		request.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "expired-session"));
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, filterChain);
		assertEquals(401, response.getStatus());
		org.junit.jupiter.api.Assertions.assertTrue(response.getContentAsString().contains("EXPIRED_OR_INVALID"));
		verify(filterChain, never()).doFilter(request, response);
	}

	@Test
	void onboardingScopedSessionCannotAccessProtectedFinancialOrSubmissionEndpoints() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		when(applicantSessionService.findActiveSession("onboarding-session"))
				.thenReturn(Optional.of(new ApplicantAccessSessionRepository.ActiveSessionProjection(
						42L, ApplicantSessionScope.ONBOARDING)));

		for (String blockedPath : java.util.List.of(
				"/api/v1/applicants/me/bank-details",
				"/api/v1/applicants/me/payments/create-order",
				"/api/v1/applicants/me/submit",
				"/api/v1/applicants/me/membership")) {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", blockedPath);
			request.setServletPath(blockedPath);
			request.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "onboarding-session"));
			MockHttpServletResponse response = new MockHttpServletResponse();

			filter.doFilter(request, response, filterChain);

			assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
			org.junit.jupiter.api.Assertions.assertTrue(
					response.getContentAsString().contains("RESTRICTED_SESSION_SCOPE"));
		}
		verify(filterChain, never()).doFilter(Mockito.any(), Mockito.any());
	}

	@Test
	void enabledPasswordSetupBlocksDirectApplicantOperationsUntilCredentialExists() throws Exception {
		when(properties.cookieName()).thenReturn("ZAYLOPE_APPLICANT");
		when(applicantSessionService.findActiveSession("verified-session")).thenReturn(Optional.of(
				new ApplicantAccessSessionRepository.ActiveSessionProjection(42L, ApplicantSessionScope.AUTHENTICATED)));
		when(passwordCredentials.existsByApplicantId(42L)).thenReturn(false);
		var gated = new ApplicantSessionFilter(applicantSessionService, properties, new ObjectMapper(), passwordCredentials,
				new com.zaylope.registration.credentials.PasswordCreationConfiguration.PasswordCreationFeature(true));

		MockHttpServletRequest payment = new MockHttpServletRequest("POST", "/api/v1/applicants/me/payments/create-order");
		payment.setServletPath("/api/v1/applicants/me/payments/create-order");
		payment.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "verified-session"));
		MockHttpServletResponse denied = new MockHttpServletResponse();
		gated.doFilter(payment, denied, filterChain);
		assertEquals(HttpStatus.FORBIDDEN.value(), denied.getStatus());
		org.junit.jupiter.api.Assertions.assertTrue(denied.getContentAsString().contains("\"code\":\"PASSWORD_SETUP_REQUIRED\""));
		assertTrue(denied.getContentAsString().contains("\"sessionState\":\"PASSWORD_SETUP_REQUIRED\""));

		MockHttpServletRequest verification = new MockHttpServletRequest("GET", "/api/v1/applicants/me/verification/status");
		verification.setServletPath("/api/v1/applicants/me/verification/status");
		verification.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "verified-session"));
		MockHttpServletResponse verificationDenied = new MockHttpServletResponse();
		gated.doFilter(verification, verificationDenied, filterChain);
		assertEquals(HttpStatus.FORBIDDEN.value(), verificationDenied.getStatus());
		assertTrue(verificationDenied.getContentAsString().contains("\"code\":\"PASSWORD_SETUP_REQUIRED\""));

		MockHttpServletRequest setup = new MockHttpServletRequest("GET", "/api/v1/applicants/me/password/status");
		setup.setServletPath("/api/v1/applicants/me/password/status");
		setup.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "verified-session"));
		MockHttpServletResponse allowed = new MockHttpServletResponse();
		gated.doFilter(setup, allowed, filterChain);
		assertEquals(HttpStatus.OK.value(), allowed.getStatus());
		MockHttpServletRequest createPassword = new MockHttpServletRequest("POST", "/api/v1/applicants/me/password");
		createPassword.setServletPath("/api/v1/applicants/me/password");
		createPassword.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "verified-session"));
		MockHttpServletResponse passwordAllowed = new MockHttpServletResponse();
		gated.doFilter(createPassword, passwordAllowed, filterChain);
		assertEquals(HttpStatus.OK.value(), passwordAllowed.getStatus());

		MockHttpServletRequest wrongMethod = new MockHttpServletRequest("POST", "/api/v1/applicants/me/password/status");
		wrongMethod.setServletPath("/api/v1/applicants/me/password/status");
		wrongMethod.setCookies(new jakarta.servlet.http.Cookie("ZAYLOPE_APPLICANT", "verified-session"));
		MockHttpServletResponse wrongMethodDenied = new MockHttpServletResponse();
		gated.doFilter(wrongMethod, wrongMethodDenied, filterChain);
		assertEquals(HttpStatus.FORBIDDEN.value(), wrongMethodDenied.getStatus());

		Mockito.verify(filterChain).doFilter(setup, allowed);
		Mockito.verify(filterChain).doFilter(createPassword, passwordAllowed);
	}

	@Test
	void allowsPreflightRequestsForApplicantOwnedRoutes() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/applicants/me/documents");
		request.setServletPath("/api/v1/applicants/me/documents");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, filterChain);

		assertEquals(HttpStatus.OK.value(), response.getStatus());
		verify(applicantSessionService, never()).findActiveApplicantId(Mockito.any());
		verify(filterChain).doFilter(request, response);
	}
}
