package com.zaylope.registration.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.zaylope.registration.config.BrevoProperties;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException.Reason;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class BrevoEmailServiceTest {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
	private static final String TEST_API_KEY = "xkeysib-test-secret-key-do-not-log";
	private static final String TEST_SENDER_EMAIL = "hypproject70@gmail.com";
	private static final String TEST_SENDER_NAME = "Hypertest-1";

	private static BrevoProperties validProperties(String apiUrl) {
		return new BrevoProperties(
				apiUrl,
				TEST_API_KEY,
				TEST_SENDER_EMAIL,
				TEST_SENDER_NAME,
				Duration.ofSeconds(2),
				Duration.ofSeconds(3));
	}

	@Test
	@SuppressWarnings("unchecked")
	void sendsTransactionalEmailWithExpectedBrevoRestRequestAndHeaders() throws Exception {
		HttpClient client = mock(HttpClient.class);
		HttpResponse<String> response = mock(HttpResponse.class);
		when(response.statusCode()).thenReturn(201);
		when(response.body()).thenReturn("{\"messageId\":\"<msg-123@brevo.test>\"}");
		when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

		Logger logger = (Logger) LoggerFactory.getLogger(BrevoEmailService.class);
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try {
			BrevoEmailService service = new BrevoEmailService(
					validProperties(BrevoProperties.DEFAULT_API_URL), OBJECT_MAPPER, client);
			String recipient = "applicant.secret@example.com";
			String otpMessage = "Your six-digit verification code is 654321.";

			service.sendEmail(recipient, "Your ZAYLOPE verification code", otpMessage);

			ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
			verify(client).send(requestCaptor.capture(), any());
			HttpRequest request = requestCaptor.getValue();

			assertEquals("POST", request.method());
			assertEquals(URI.create("https://api.brevo.com/v3/smtp/email"), request.uri());
			assertEquals(TEST_API_KEY, request.headers().firstValue("api-key").orElse(null));
			assertEquals("application/json", request.headers().firstValue("content-type").orElse(null));
			assertEquals("application/json", request.headers().firstValue("accept").orElse(null));
			assertEquals(Duration.ofSeconds(3), request.timeout().orElseThrow());

			String requestBody = readRequestBody(request);
			JsonNode json = OBJECT_MAPPER.readTree(requestBody);
			assertEquals(TEST_SENDER_NAME, json.path("sender").path("name").asText());
			assertEquals(TEST_SENDER_EMAIL, json.path("sender").path("email").asText());
			assertEquals(1, json.path("to").size());
			assertEquals(recipient, json.path("to").get(0).path("email").asText());
			assertEquals("Your ZAYLOPE verification code", json.path("subject").asText());
			assertEquals(otpMessage, json.path("textContent").asText());

			String combinedLogs = appender.list.stream()
					.map(ILoggingEvent::getFormattedMessage)
					.reduce("", (a, b) -> a + "\n" + b);
			assertTrue(combinedLogs.contains("status=201"));
			assertFalse(combinedLogs.contains(TEST_API_KEY));
			assertFalse(combinedLogs.contains(recipient));
			assertFalse(combinedLogs.contains("654321"));
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}

	@Test
	void missingConfigurationFailsWithoutCallingHttpClient() {
		HttpClient client = mock(HttpClient.class);
		for (BrevoProperties invalid : new BrevoProperties[] {
				new BrevoProperties(BrevoProperties.DEFAULT_API_URL, "", TEST_SENDER_EMAIL, TEST_SENDER_NAME, Duration.ofSeconds(5), Duration.ofSeconds(10)),
				new BrevoProperties(BrevoProperties.DEFAULT_API_URL, TEST_API_KEY, "", TEST_SENDER_NAME, Duration.ofSeconds(5), Duration.ofSeconds(10)),
				new BrevoProperties(BrevoProperties.DEFAULT_API_URL, TEST_API_KEY, TEST_SENDER_EMAIL, "", Duration.ofSeconds(5), Duration.ofSeconds(10)),
				new BrevoProperties("not-a-valid-uri", TEST_API_KEY, TEST_SENDER_EMAIL, TEST_SENDER_NAME, Duration.ofSeconds(5), Duration.ofSeconds(10))
		}) {
			BrevoEmailService service = new BrevoEmailService(invalid, OBJECT_MAPPER, client);
			assertFalse(service.isConfigured());
			VerificationDeliveryUnavailableException failure = assertThrows(
					VerificationDeliveryUnavailableException.class,
					() -> service.sendEmail("user@example.com", "Subject", "Body"));
			assertEquals(Reason.NOT_CONFIGURED, failure.reason());
		}
		verifyNoInteractions(client);
	}

	@Test
	@SuppressWarnings("unchecked")
	void authenticationAndClientRejectionsMapToProviderRejectedWithoutLeakingDetails() throws Exception {
		for (int status : new int[] {400, 401, 403, 422}) {
			HttpClient client = mock(HttpClient.class);
			HttpResponse<String> response = mock(HttpResponse.class);
			when(response.statusCode()).thenReturn(status);
			when(response.body()).thenReturn("{\"code\":\"unauthorized\",\"message\":\"Secret key invalid for user@example.com\"}");
			when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

			BrevoEmailService service = new BrevoEmailService(
					validProperties(BrevoProperties.DEFAULT_API_URL), OBJECT_MAPPER, client);

			VerificationDeliveryUnavailableException failure = assertThrows(
					VerificationDeliveryUnavailableException.class,
					() -> service.sendEmail("user@example.com", "Subject", "Body"));
			assertEquals(Reason.PROVIDER_REJECTED, failure.reason());
			assertNull(failure.getCause());
			assertNull(failure.getMessage());

			ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
			verify(client).send(requestCaptor.capture(), any());
			assertEquals(Duration.ofSeconds(3), requestCaptor.getValue().timeout().orElseThrow());
		}
	}

	@Test
	@SuppressWarnings("unchecked")
	void rateLimitServerErrorsAndIoFailuresMapToTemporaryUnavailable() throws Exception {
		for (int status : new int[] {408, 429, 500, 502, 503}) {
			HttpClient client = mock(HttpClient.class);
			HttpResponse<String> response = mock(HttpResponse.class);
			when(response.statusCode()).thenReturn(status);
			when(response.body()).thenReturn("{\"code\":\"server_error\",\"message\":\"Temporary failure\"}");
			when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

			BrevoEmailService service = new BrevoEmailService(
					validProperties(BrevoProperties.DEFAULT_API_URL), OBJECT_MAPPER, client);
			VerificationDeliveryUnavailableException failure = assertThrows(
					VerificationDeliveryUnavailableException.class,
					() -> service.sendEmail("user@example.com", "Subject", "Body"));
			assertEquals(Reason.TEMPORARY_UNAVAILABLE, failure.reason());
			assertNull(failure.getCause());
			assertNull(failure.getMessage());
		}

		HttpClient ioFailingClient = mock(HttpClient.class);
		when(ioFailingClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenThrow(new IOException("Connection reset by peer for user@example.com"));
		BrevoEmailService ioService = new BrevoEmailService(
				validProperties(BrevoProperties.DEFAULT_API_URL), OBJECT_MAPPER, ioFailingClient);
		VerificationDeliveryUnavailableException ioFailure = assertThrows(
				VerificationDeliveryUnavailableException.class,
				() -> ioService.sendEmail("user@example.com", "Subject", "Body"));
		assertEquals(Reason.TEMPORARY_UNAVAILABLE, ioFailure.reason());
		assertNull(ioFailure.getCause());
		assertNull(ioFailure.getMessage());
	}

	@Test
	@SuppressWarnings("unchecked")
	void timeoutMapsToTemporaryUnavailableAndLogsSafelyWithoutSecrets() throws Exception {
		HttpClient client = mock(HttpClient.class);
		when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenThrow(new HttpTimeoutException("request timed out"));

		Logger logger = (Logger) LoggerFactory.getLogger(BrevoEmailService.class);
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try {
			BrevoEmailService service = new BrevoEmailService(
					validProperties(BrevoProperties.DEFAULT_API_URL), OBJECT_MAPPER, client);
			String recipient = "timeout-user@example.com";
			String secretOtp = "987654";

			VerificationDeliveryUnavailableException failure = assertThrows(
					VerificationDeliveryUnavailableException.class,
					() -> service.sendEmail(recipient, "Subject", "Code " + secretOtp));
			assertEquals(Reason.TEMPORARY_UNAVAILABLE, failure.reason());
			assertNull(failure.getCause());
			assertNull(failure.getMessage());

			String combinedLogs = appender.list.stream()
					.map(ILoggingEvent::getFormattedMessage)
					.reduce("", (a, b) -> a + "\n" + b);
			assertTrue(combinedLogs.contains("timed out"));
			assertFalse(combinedLogs.contains(TEST_API_KEY));
			assertFalse(combinedLogs.contains(recipient));
			assertFalse(combinedLogs.contains(secretOtp));
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}

	private static String readRequestBody(HttpRequest request) {
		HttpRequest.BodyPublisher publisher = request.bodyPublisher().orElseThrow();
		List<byte[]> chunks = new ArrayList<>();
		publisher.subscribe(new Flow.Subscriber<>() {
			@Override
			public void onSubscribe(Flow.Subscription subscription) {
				subscription.request(Long.MAX_VALUE);
			}

			@Override
			public void onNext(ByteBuffer item) {
				byte[] bytes = new byte[item.remaining()];
				item.get(bytes);
				chunks.add(bytes);
			}

			@Override
			public void onError(Throwable throwable) {
				throw new AssertionError(throwable);
			}

			@Override
			public void onComplete() {
			}
		});
		int total = chunks.stream().mapToInt(chunk -> chunk.length).sum();
		byte[] combined = new byte[total];
		int offset = 0;
		for (byte[] chunk : chunks) {
			System.arraycopy(chunk, 0, combined, offset, chunk.length);
			offset += chunk.length;
		}
		return new String(combined, StandardCharsets.UTF_8);
	}
}
