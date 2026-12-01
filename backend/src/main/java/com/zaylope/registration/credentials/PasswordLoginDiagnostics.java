package com.zaylope.registration.credentials;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class PasswordLoginDiagnostics {
    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordLoginDiagnostics.class);
    private final boolean enabled;

    @Autowired
    public PasswordLoginDiagnostics(
            Environment environment,
            @Value("${app.password-login.diagnostics-enabled:false}") boolean configured) {
        this(configured && environment.matchesProfiles("dev"));
    }

    PasswordLoginDiagnostics(boolean enabled) {
        this.enabled = enabled;
    }

    public void record(Reason reason) {
        if (enabled && reason != null) {
            LOGGER.warn("Password login diagnostic={}", reason);
        }
    }

    public enum Reason {
        IDENTIFIER_NOT_FOUND,
        IDENTIFIER_NOT_VERIFIED,
        IDENTIFIER_AMBIGUOUS,
        CREDENTIAL_NOT_FOUND,
        PASSWORD_MISMATCH,
        ENCODER_ERROR,
        SESSION_CREATION_FAILED,
        ACCOUNT_RESTRICTED
    }
}
