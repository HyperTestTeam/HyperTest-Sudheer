package com.zaylope.registration.session;

import com.zaylope.registration.config.CorsOriginPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Never cache session API responses; writes require the configured origin and non-simple request header. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApplicantRequestSecurityFilter extends OncePerRequestFilter {

	private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

	private final CorsOriginPolicy originPolicy;

	public ApplicantRequestSecurityFilter(CorsOriginPolicy originPolicy) {
		this.originPolicy = originPolicy;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain chain) throws ServletException, IOException {
		String path = request.getServletPath();
		if (!path.startsWith("/api/v1/") || path.startsWith("/api/v1/webhooks/")) {
			chain.doFilter(request, response);
			return;
		}

		response.setHeader("Cache-Control", "no-store, private");
		response.setHeader("Pragma", "no-cache");
		response.setHeader("X-Content-Type-Options", "nosniff");
		response.setHeader("Referrer-Policy", "no-referrer");

		boolean write = !SAFE_METHODS.contains(request.getMethod().toUpperCase(java.util.Locale.ROOT));
		String origin = request.getHeader("Origin");
		if (write && (!"1".equals(request.getHeader("X-Zaylope-Request"))
				|| (origin != null && !originPolicy.isCredentialedOriginAllowed(origin)))) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getWriter().write(
					"{\"status\":403,\"code\":\"REQUEST_ORIGIN_REJECTED\",\"detail\":\"Use the approved application origin and request header.\"}");
			return;
		}

		chain.doFilter(request, response);
	}
}
