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
    private static final String PRODUCTION_ORIGIN = "https://hyper-test-sudheer.vercel.app";
    private static final String PROJECT_DEPLOYMENT_ORIGIN =
            "https://zaylope-git-main-team.vercel.app";
    private static final String PUBLIC_PREVIEW_ORIGIN =
            "https://unrelated-project.vercel.app";
    private static final String CREDENTIAL_PATTERN =
            "https://zaylope-*-team.vercel.app";
    private static final String PUBLIC_PATTERN = "https://*.vercel.app";
    private static final String PATH = "/api/v1/applicants/me/verification/status";
    private final CorsOriginPolicy originPolicy = new CorsOriginPolicy(
            ORIGIN, CREDENTIAL_PATTERN, PUBLIC_PATTERN, true, false);
    private final WebConfiguration config = new WebConfiguration();
    private final ApplicantSessionService sessions = mock(ApplicantSessionService.class);
    private final com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository passwordCredentials =
            mock(com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository.class);
    private final ApplicantSessionFilter sessionFilter = new ApplicantSessionFilter(sessions,
            new ApplicantSessionProperties("ZAYLOPE_APPLICANT", Duration.ofMinutes(30), false), new ObjectMapper(), passwordCredentials,
            new com.zaylope.registration.credentials.PasswordCreationConfiguration.PasswordCreationFeature(false));

    private MockHttpServletResponse request(String method, String origin, Cookie cookie) throws Exception {
        return request(method, origin, cookie, "GET",
                "accept,content-type,x-zaylope-request,authorization,x-admin-token,x-csrf-token,x-xsrf-token");
    }

    private MockHttpServletResponse request(
            String method, String origin, Cookie cookie, String requestedMethod, String requestedHeaders)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, PATH);
        request.setServletPath(PATH);
        request.addHeader("Origin", origin);
        if (cookie != null) request.setCookies(cookie);
        if (method.equals("OPTIONS")) {
            request.addHeader("Access-Control-Request-Method", requestedMethod);
            request.addHeader("Access-Control-Request-Headers", requestedHeaders);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        config.applicantCorsFilter(originPolicy).getFilter().doFilter(request, response,
                (req, res) -> new ApplicantRequestSecurityFilter(originPolicy).doFilter(req, res,
                        (r, s) -> sessionFilter.doFilter(r, s, new MockFilterChain())));
        return response;
    }

    @Test void corsRunsBeforeSessionAndRequestSecurityFilters() {
        assertTrue(config.applicantCorsFilter(originPolicy).getOrder() < Ordered.HIGHEST_PRECEDENCE + 10);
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
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("authorization"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("x-admin-token"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("accept"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("x-csrf-token"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("x-xsrf-token"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("GET"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("HEAD"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("POST"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("PUT"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("PATCH"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("DELETE"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("OPTIONS"));
        verifyNoInteractions(sessions);
    }

    @Test void otherOriginsAreRejectedBeforeAnySessionLookup() throws Exception {
        var response = request("GET", "https://untrusted.example", null);
        assertEquals(403, response.getStatus());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        verifyNoInteractions(sessions);
    }

    @Test void unapprovedPreflightIsRejectedBeforeSessionAuthentication() throws Exception {
        var response = request("OPTIONS", "https://untrusted.example", null);
        assertEquals(403, response.getStatus());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        verifyNoInteractions(sessions);
    }

    @Test void supportsCommaSeparatedApprovedOrigins() throws Exception {
        String secondOrigin = "https://zaylope.example.com";
        String multiOrigin = PRODUCTION_ORIGIN + ", " + secondOrigin + "/";
        CorsOriginPolicy multiPolicy = new CorsOriginPolicy(
                multiOrigin, CREDENTIAL_PATTERN, PUBLIC_PATTERN, false, false);
        WebConfiguration multiConfig = new WebConfiguration();
        ApplicantRequestSecurityFilter securityFilter = new ApplicantRequestSecurityFilter(multiPolicy);

        MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", PATH);
        preflight.setServletPath(PATH);
        preflight.addHeader("Origin", PRODUCTION_ORIGIN);
        preflight.addHeader("Access-Control-Request-Method", "POST");
        preflight.addHeader("Access-Control-Request-Headers", "content-type,x-zaylope-request");
        MockHttpServletResponse preflightRes = new MockHttpServletResponse();
        multiConfig.applicantCorsFilter(multiPolicy).getFilter().doFilter(preflight, preflightRes,
                (req, res) -> securityFilter.doFilter(req, res, new MockFilterChain()));

        assertEquals(200, preflightRes.getStatus());
        assertEquals(PRODUCTION_ORIGIN, preflightRes.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", preflightRes.getHeader("Access-Control-Allow-Credentials"));

        MockHttpServletRequest write = new MockHttpServletRequest("POST", PATH);
        write.setServletPath(PATH);
        write.addHeader("Origin", PRODUCTION_ORIGIN);
        write.addHeader("X-Zaylope-Request", "1");
        MockHttpServletResponse writeRes = new MockHttpServletResponse();
        multiConfig.applicantCorsFilter(multiPolicy).getFilter().doFilter(write, writeRes,
                (req, res) -> securityFilter.doFilter(req, res, new MockFilterChain()));

        assertEquals(200, writeRes.getStatus());
        assertEquals(PRODUCTION_ORIGIN, writeRes.getHeader("Access-Control-Allow-Origin"));
    }

    @Test
    void vercelWildcardAllowsOnlyNonCredentialedSafeRequests() throws Exception {
        var response = request("GET", PUBLIC_PREVIEW_ORIGIN, null,
                "GET", "accept,x-zaylope-request");

        assertEquals(401, response.getStatus());
        assertEquals(PUBLIC_PREVIEW_ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        assertNull(response.getHeader("Access-Control-Allow-Credentials"));
        verifyNoInteractions(sessions);
    }

    @Test
    void vercelWildcardCannotPreflightCredentialedWrites() throws Exception {
        var response = request("OPTIONS", PUBLIC_PREVIEW_ORIGIN, null,
                "POST", "content-type,x-zaylope-request");

        assertEquals(403, response.getStatus());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        assertNull(response.getHeader("Access-Control-Allow-Credentials"));
        verifyNoInteractions(sessions);
    }

    @Test
    void vercelWildcardCannotRequestAdministratorHeaders() throws Exception {
        var response = request("OPTIONS", PUBLIC_PREVIEW_ORIGIN, null,
                "GET", "x-admin-token");

        assertEquals(403, response.getStatus());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        verifyNoInteractions(sessions);
    }

    @Test
    void projectScopedVercelDeploymentSupportsCredentialedAuthenticationRequests() throws Exception {
        var response = request("OPTIONS", PROJECT_DEPLOYMENT_ORIGIN, null,
                "PATCH", "content-type,x-zaylope-request,x-csrf-token");

        assertEquals(200, response.getStatus());
        assertEquals(PROJECT_DEPLOYMENT_ORIGIN, response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
        assertTrue(response.getHeader("Access-Control-Allow-Methods").contains("PATCH"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").contains("x-csrf-token"));
        verifyNoInteractions(sessions);
    }

    @Test void wildcardOriginSupportsCredentialedRequests() throws Exception {
        CorsOriginPolicy developmentPolicy = new CorsOriginPolicy(
                "*", "", PUBLIC_PATTERN, true, true);
        WebConfiguration wildcardConfig = new WebConfiguration();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
        request.setServletPath(PATH);
        request.addHeader("Origin", "https://any-site.example");
        MockHttpServletResponse response = new MockHttpServletResponse();

        wildcardConfig.applicantCorsFilter(developmentPolicy).getFilter().doFilter(request, response,
                (req, res) -> new MockFilterChain());

        assertEquals("https://any-site.example", response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
    }
}
