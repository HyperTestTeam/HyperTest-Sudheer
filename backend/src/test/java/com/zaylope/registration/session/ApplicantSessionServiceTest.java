package com.zaylope.registration.session;

import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.config.ApplicantSessionProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicantSessionServiceTest {

	@Test void cannotMintAuthenticatedSessionWithoutTrustedContactProof() {
		org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> applicantSessionService.createFor(
				new Applicant("Unverified Member", "+919876543210", "unverified@example.com"), ApplicantSessionScope.AUTHENTICATED));
		org.mockito.Mockito.verifyNoInteractions(sessionRepository);
	}

	@Test void issuedAndClearedCookiesMatchAndRemainHttpOnlySecureInProduction() {
		var secure = new ApplicantSessionService(sessionRepository,
				new ApplicantSessionProperties("SESSION", Duration.ofMinutes(30), true), Clock.systemUTC());
		var response = new org.springframework.mock.web.MockHttpServletResponse();
		secure.issueSessionCookie(response, "fixture-token"); secure.clearSessionCookie(response);
		for (String cookie : response.getHeaders("Set-Cookie")) {
			assertTrue(cookie.contains("Path=/")); assertTrue(cookie.contains("Secure"));
			assertTrue(cookie.contains("HttpOnly")); assertTrue(cookie.contains("SameSite=Lax"));
		}
		assertTrue(response.getHeaders("Set-Cookie").getLast().contains("Max-Age=0"));
	}

	@Mock
	private ApplicantAccessSessionRepository sessionRepository;

	private ApplicantSessionService applicantSessionService;

	@BeforeEach
	void setUp() {
		applicantSessionService = new ApplicantSessionService(
				sessionRepository,
				new ApplicantSessionProperties("ZAYLOPE_APPLICANT", Duration.ofMinutes(30), false),
				Clock.fixed(Instant.parse("2026-11-17T16:30:00Z"), ZoneOffset.UTC));
	}

	@Test
	void storesOnlyTokenHashAndResolvesTheSessionByHash() {
		when(sessionRepository.save(any(ApplicantAccessSession.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(sessionRepository.findActiveApplicantId(anyString(), any(Instant.class)))
				.thenReturn(Optional.of(42L));

		String token = applicantSessionService.createFor(
				new Applicant("Rahul Kumar", "+919876543210", "rahul@example.com"));
		ArgumentCaptor<ApplicantAccessSession> saved = ArgumentCaptor.forClass(ApplicantAccessSession.class);
		verify(sessionRepository).save(saved.capture());
		assertNotEquals(token, tokenHash(saved.getValue()));
		assertEquals(43, token.length());
		assertEquals(Optional.of(42L), applicantSessionService.findActiveApplicantId(token));
		ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
		verify(sessionRepository).findActiveApplicantId(hash.capture(), any(Instant.class));
		assertEquals(tokenHash(saved.getValue()), hash.getValue());
	}

	@Test
	void rejectsTokensWithUnexpectedLengthWithoutDatabaseLookup() {
		assertTrue(applicantSessionService.findActiveApplicantId("too-short").isEmpty());
	}

	@Test
	void recentAuthenticationUsesTheSharedFiveMinuteWindowAndActiveSession() {
		Instant now = Instant.parse("2026-11-17T16:30:00Z");
		var service = new ApplicantSessionService(sessionRepository,
				new ApplicantSessionProperties("ZAYLOPE_APPLICANT", Duration.ofMinutes(30), false),
				Clock.fixed(now, ZoneOffset.UTC));
		String token = "A".repeat(43);
		when(sessionRepository.findActiveSession(ApplicantSessionService.hashToken(token), now))
				.thenReturn(Optional.of(new ApplicantAccessSessionRepository.ActiveSessionProjection(
						42L, ApplicantSessionScope.AUTHENTICATED, now.minusSeconds(299))))
				.thenReturn(Optional.of(new ApplicantAccessSessionRepository.ActiveSessionProjection(
						42L, ApplicantSessionScope.AUTHENTICATED, now.minusSeconds(300))))
				.thenReturn(Optional.empty());

		assertTrue(service.isRecentlyAuthenticated(token));
		assertFalse(service.isRecentlyAuthenticated(token));
		assertFalse(service.isRecentlyAuthenticated(token));
		assertFalse(service.isRecentlyAuthenticated("invalid"));
	}

	@Test
	void futureSessionCreationTimeFailsClosed() {
		Instant now = Instant.parse("2026-11-17T16:30:00Z");
		var service = new ApplicantSessionService(sessionRepository,
				new ApplicantSessionProperties("ZAYLOPE_APPLICANT", Duration.ofMinutes(30), false),
				Clock.fixed(now, ZoneOffset.UTC));
		String token = "A".repeat(43);
		when(sessionRepository.findActiveSession(ApplicantSessionService.hashToken(token), now))
				.thenReturn(Optional.of(new ApplicantAccessSessionRepository.ActiveSessionProjection(
						42L, ApplicantSessionScope.AUTHENTICATED, now.plusSeconds(1))));

		assertFalse(service.isRecentlyAuthenticated(token));
	}

	private static String tokenHash(ApplicantAccessSession session) {
		try {
			java.lang.reflect.Field field = ApplicantAccessSession.class.getDeclaredField("tokenHash");
			field.setAccessible(true);
			return (String) field.get(session);
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}
}
