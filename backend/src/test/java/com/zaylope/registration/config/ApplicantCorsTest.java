package com.zaylope.registration.config;

import com.zaylope.registration.session.ApplicantRequestSecurityFilter;
import com.zaylope.registration.session.ApplicantSessionFilter;
import com.zaylope.registration.session.ApplicantSessionService;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApplicantCorsTest {
    private static final String ORIGIN = "http://localhost:5173";
    private static final String PATH = "/api/v1/applicants/me/verification/status";
    private final WebConfiguration config = new WebConfiguration(ORIGIN);
    private final ApplicantSessionService sessions = mock(ApplicantSessionService.class);
    private final com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository passwordCredentials =
            mock(com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository.class);
    private final ApplicantSessionFilter sessionFilter = new ApplicantSessionFilter(sessions,
            new ApplicantSessionProperties("ZAYLOPE_APPLICANT", Duration.ofMinutes(30), false), new ObjectMapper(), passwordCredentials,
            new com.zaylope.registration.credentials.PasswordCreationConfiguration.PasswordCreationFeature(false));

    private MockHttpServletResponse request(String method, String origin, Cookie cookie) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, PATH);
        request.setServletPath(PATH);
        request.addHeader("Origin", origin);
        if (cookie != null) request.setCookies(cookie);
        if (method.equals("OPTIONS")) {
            request.addHeader("Access-Control-Request-Method", "GET");
            request.addHeader("Access-Control-Request-Headers", "content-type,x-zaylope-request");
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        config.applicantCorsFilter().getFilter().doFilter(request, response,
                (req, res) -> new ApplicantRequestSecurityFilter(ORIGIN).doFilter(req, res,
                        (r, s) -> sessionFilter.doFilter(r, s, new MockFilterChain())));
        return response;
    }

    @Test void corsRunsBeforeSessionAndRequestSecurityFilters() {
        assertTrue(config.applicantCorsFilter().getOrder() < Ordered.HIGHEST_PRECEDENCE + 10);
    }

    @Test void missingSessionRemainsUnauthorizedButBrowserCanReadIt() throws Exception {
        var response = request("GET", ORIGIN, null);
        assertEquals(401, response.getStatus());
        assertEquals(ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
        assertTrue(response.getContentAsString().contains("\"sessionState\":\"NONE\""));
        assertEquals("no-store, private", response.getHeader("Cache-Control"));
        verifyNoInteractions(sessions);
    }

    @Test void invalidSessionHasReadableSecureRecoveryState() throws Exception {
        when(sessions.findActiveApplicantId("invalid")).thenReturn(Optional.empty());
        var response = request("GET", ORIGIN, new Cookie("ZAYLOPE_APPLICANT", "invalid"));
        assertEquals(401, response.getStatus());
        assertEquals(ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        assertTrue(response.getContentAsString().contains("EXPIRED_OR_INVALID"));
    }

    @Test void activeSessionStillPassesValidation() throws Exception {
        String token = "a".repeat(43);
        when(sessions.findActiveSession(token)).thenReturn(Optional.of(
                new com.zaylope.registration.session.ApplicantAccessSessionRepository.ActiveSessionProjection(
                        42L, com.zaylope.registration.session.ApplicantSessionScope.AUTHENTICATED)));
        var response = request("GET", ORIGIN, new Cookie("ZAYLOPE_APPLICANT", token));
        assertEquals(200, response.getStatus());
        assertEquals(ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        verify(sessions).findActiveSession(token);
    }

    @Test void preflightSupportsCredentialedClientHeadersWithoutSession() throws Exception {
        var response = request("OPTIONS", ORIGIN, null);
        assertEquals(200, response.getStatus());
        assertEquals(ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("x-zaylope-request"));
        verifyNoInteractions(sessions);
    }

    @Test void otherOriginsAreRejectedBeforeAnySessionLookup() throws Exception {
        var response = request("GET", "https://untrusted.example", null);
        assertEquals(403, response.getStatus());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        verifyNoInteractions(sessions);
    }

    @Test void supportsMultipleNormalizedAndPatternOrigins() throws Exception {
        String multiOrigin = "http://localhost:5173, https://hyper-test-sudheer.vercel.app/, https://*.vercel.app";
        WebConfiguration multiConfig = new WebConfiguration(multiOrigin);
        ApplicantRequestSecurityFilter securityFilter = new ApplicantRequestSecurityFilter(multiOrigin);

        MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", PATH);
        preflight.setServletPath(PATH);
        preflight.addHeader("Origin", "https://hyper-test-sudheer.vercel.app");
        preflight.addHeader("Access-Control-Request-Method", "POST");
        preflight.addHeader("Access-Control-Request-Headers", "content-type,x-zaylope-request");
        MockHttpServletResponse preflightRes = new MockHttpServletResponse();
        multiConfig.applicantCorsFilter().getFilter().doFilter(preflight, preflightRes,
                (req, res) -> securityFilter.doFilter(req, res, new MockFilterChain()));

        assertEquals(200, preflightRes.getStatus());
        assertEquals("https://hyper-test-sudheer.vercel.app", preflightRes.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", preflightRes.getHeader("Access-Control-Allow-Credentials"));

        MockHttpServletRequest write = new MockHttpServletRequest("POST", PATH);
        write.setServletPath(PATH);
        write.addHeader("Origin", "https://preview-123.vercel.app");
        write.addHeader("X-Zaylope-Request", "1");
        MockHttpServletResponse writeRes = new MockHttpServletResponse();
        multiConfig.applicantCorsFilter().getFilter().doFilter(write, writeRes,
                (req, res) -> securityFilter.doFilter(req, res, new MockFilterChain()));

        assertEquals(200, writeRes.getStatus());
        assertEquals("https://preview-123.vercel.app", writeRes.getHeader("Access-Control-Allow-Origin"));
    }

    @Test void wildcardOriginSupportsCredentialedRequests() throws Exception {
        WebConfiguration wildcardConfig = new WebConfiguration("*");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
        request.setServletPath(PATH);
        request.addHeader("Origin", "https://any-site.example");
        MockHttpServletResponse response = new MockHttpServletResponse();

        wildcardConfig.applicantCorsFilter().getFilter().doFilter(request, response,
                (req, res) -> new MockFilterChain());

        assertEquals("https://any-site.example", response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
    }
}
