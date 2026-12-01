package com.zaylope.registration.session;

import com.zaylope.registration.config.CorsOriginPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;

class ApplicantRequestSecurityFilterTest {
    private static final String PROJECT_DEPLOYMENT_ORIGIN =
            "https://zaylope-git-main-team.vercel.app";

    private final ApplicantRequestSecurityFilter filter = new ApplicantRequestSecurityFilter(
            new CorsOriginPolicy(
                    "http://localhost:5173",
                    "https://zaylope-*-team.vercel.app",
                    "https://*.vercel.app",
                    true,
                    false));

    @Test
    void rejectsUntrustedCrossOriginWrites() throws Exception {
        var request = new MockHttpServletRequest(
                "POST", "/api/v1/applicants/me/verification/mobile/send");
        request.setServletPath(request.getRequestURI());
        request.addHeader("Origin", "https://untrusted.example");
        request.addHeader("X-Zaylope-Request", "1");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (a, b) -> fail("Cross-origin write passed"));

        assertEquals(403, response.getStatus());
        assertTrue(response.getHeader("Cache-Control").contains("no-store"));
    }

    @Test
    void permitsConfiguredProjectDeploymentWrites() throws Exception {
        var request = new MockHttpServletRequest(
                "POST", "/api/v1/applicants/me/verification/mobile/verify");
        request.setServletPath(request.getRequestURI());
        request.addHeader("Origin", PROJECT_DEPLOYMENT_ORIGIN);
        request.addHeader("X-Zaylope-Request", "1");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (a, b) -> b.getWriter().write("ok"));

        assertEquals("ok", response.getContentAsString());
        assertTrue(response.getHeader("Cache-Control").contains("no-store"));
    }

    @Test
    void publicVercelPatternDoesNotAuthorizeCredentialedWrites() throws Exception {
        var request = new MockHttpServletRequest(
                "POST", "/api/v1/applicants/me/verification/mobile/send");
        request.setServletPath(request.getRequestURI());
        request.addHeader("Origin", "https://unrelated-project.vercel.app");
        request.addHeader("X-Zaylope-Request", "1");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (a, b) -> fail("Public origin passed credentialed write validation"));

        assertEquals(403, response.getStatus());
    }

    @Test
    void rejectsWritesWithoutNonSimpleRequestHeader() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/applicants/register");
        request.setServletPath(request.getRequestURI());
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (a, b) -> fail("Simple write passed"));

        assertEquals(403, response.getStatus());
    }
}
