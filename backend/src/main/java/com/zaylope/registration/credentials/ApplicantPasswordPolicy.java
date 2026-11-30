package com.zaylope.registration.credentials;

import java.text.Normalizer;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ApplicantPasswordPolicy {
    public static final int DEFAULT_MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON = Set.of(
        "password", "password1", "password123", "password1234", "password123456",
        "passwordpassword", "password123456789",
        "12345678", "123456789", "1234567890", "123456789012345",
        "11111111", "00000000", "87654321",
        "qwerty123", "qwertyui", "qwertyuiop", "qwertyuiopasdfgh",
        "iloveyou", "admin123", "welcome1", "welcome123",
        "letmein1", "passw0rd", "abc12345", "iloveyou1",
        "zaylope1", "zaylope123", "zaylope2026"
    );

    private final int minLength;

    public ApplicantPasswordPolicy() {
        this(DEFAULT_MIN_LENGTH);
    }

    @Autowired
    public ApplicantPasswordPolicy(@Value("${app.password-policy.min-length:8}") int minLength) {
        if (minLength < DEFAULT_MIN_LENGTH || minLength > MAX_LENGTH) {
            throw new IllegalArgumentException("Password minimum length must be between 8 and 128.");
        }
        this.minLength = minLength;
    }

    public int minLength() {
        return minLength;
    }

    public String normalizeAndValidate(String raw) {
        if (raw == null || raw.length() > 1024) throw invalid();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i >= raw.length() || !Character.isLowSurrogate(raw.charAt(i))) throw invalid();
            } else if (Character.isLowSurrogate(c)) throw invalid();
        }
        String value = Normalizer.normalize(raw, Normalizer.Form.NFC);
        if (value.isEmpty() || value.codePoints().allMatch(ApplicantPasswordPolicy::isWhitespace)) {
            throw new PasswordCreationException(HttpStatus.BAD_REQUEST, "PASSWORD_POLICY_FAILED",
                "Password cannot be empty or only spaces.");
        }
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            throw new PasswordCreationException(HttpStatus.BAD_REQUEST, "PASSWORD_POLICY_FAILED",
                "Control characters are not supported in passwords.");
        }
        int length = value.codePointCount(0, value.length());
        if (length < minLength || length > MAX_LENGTH) throw invalid();
        if (COMMON.contains(value.toLowerCase(Locale.ROOT))) {
            throw new PasswordCreationException(HttpStatus.BAD_REQUEST, "PASSWORD_COMPROMISED",
                "Choose a less common password instead of an easily guessed password.");
        }
        return value;
    }

    private PasswordCreationException invalid() {
        return new PasswordCreationException(HttpStatus.BAD_REQUEST, "PASSWORD_POLICY_FAILED",
            "Use " + minLength + "–128 characters. Spaces and Unicode are welcome; control characters are not supported.");
    }

    private static boolean isWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)
            || codePoint == 0x85 || codePoint == 0xfeff;
    }
}
