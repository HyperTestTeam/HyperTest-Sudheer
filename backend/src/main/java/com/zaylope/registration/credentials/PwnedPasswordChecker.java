package com.zaylope.registration.credentials;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Sends only a five-character SHA-1 prefix, with padding. SHA-1 is never the stored credential hash. */
@Component
public class PwnedPasswordChecker implements PasswordBreachChecker {
    @FunctionalInterface interface RangeLookup { String fetch(String prefix) throws Exception; }
    private final RangeLookup lookup;
    public PwnedPasswordChecker() { this(PwnedPasswordChecker::fetchRange); }
    PwnedPasswordChecker(RangeLookup lookup) { this.lookup = lookup; }

    public void requireUncompromised(String password) {
        try {
            String digest = HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-1")
                .digest(password.getBytes(StandardCharsets.UTF_8)));
            String body = lookup.fetch(digest.substring(0, 5));
            if (body == null || body.isBlank() || body.length() > 200000) throw new IllegalStateException();
            boolean compromised = false;
            for (String line : body.lines().toList()) {
                if (!line.matches("[A-Fa-f0-9]{35}:[0-9]{1,18}")) throw new IllegalStateException();
                String[] entry = line.split(":", 2);
                if (entry[0].equalsIgnoreCase(digest.substring(5)) && Long.parseLong(entry[1]) > 0) compromised = true;
            }
            if (compromised) throw new PasswordCreationException(HttpStatus.BAD_REQUEST, "PASSWORD_COMPROMISED",
                "Choose a different passphrase. This password appears in known breaches.");
        } catch (PasswordCreationException rejection) { throw rejection; }
        catch (Exception unavailable) {
            if (unavailable instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new PasswordCreationException(HttpStatus.SERVICE_UNAVAILABLE, "PASSWORD_SCREENING_UNAVAILABLE",
                "Password security screening is unavailable. Please try again shortly.");
        }
    }

    private static String fetchRange(String prefix) throws Exception {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var request = HttpRequest.newBuilder(URI.create("https://api.pwnedpasswords.com/range/" + prefix))
            .timeout(Duration.ofSeconds(5)).header("Add-Padding", "true").header("User-Agent", "ZayloPe-Password-Screening").GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            if (response.statusCode() != 200) throw new IllegalStateException();
            byte[] bytes = body.readNBytes(200001);
            if (bytes.length > 200000) throw new IllegalStateException();
            return new String(bytes, StandardCharsets.US_ASCII);
        }
    }
}
