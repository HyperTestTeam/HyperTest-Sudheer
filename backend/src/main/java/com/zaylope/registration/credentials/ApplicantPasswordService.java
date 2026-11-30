package com.zaylope.registration.credentials;

import com.zaylope.registration.session.ApplicantSessionPrincipal;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class ApplicantPasswordService {
    private final PasswordCreationConfiguration.PasswordCreationFeature feature;
    private final ApplicantPasswordWriter writer;
    private final ApplicantPasswordPolicy policy;
    private final PasswordBreachChecker breaches;
    private final Argon2PasswordEncoder encoder;
    private final Semaphore work = new Semaphore(2);
    public ApplicantPasswordService(PasswordCreationConfiguration.PasswordCreationFeature feature,
            ApplicantPasswordWriter writer, ApplicantPasswordPolicy policy, PasswordBreachChecker breaches, Argon2PasswordEncoder encoder) {
        this.feature = feature; this.writer = writer; this.policy = policy; this.breaches = breaches; this.encoder = encoder;
    }
    public ApplicantPasswordWriter.Status status(ApplicantSessionPrincipal principal) { requireEnabled(); return writer.status(principal); }
    public ApplicantPasswordWriter.Created create(ApplicantSessionPrincipal principal, String password) {
        requireEnabled();
        var state = writer.status(principal);
        if (state.configured()) throw new PasswordCreationException(HttpStatus.CONFLICT, "PASSWORD_ALREADY_CONFIGURED", "A password is already configured.");
        if ("RESTRICTED".equals(state.eligibleStep())) throw new PasswordCreationException(HttpStatus.FORBIDDEN, "ACCOUNT_RESTRICTED", "This account cannot create a password.");
        if (!state.recentAuthentication()) throw new PasswordCreationException(HttpStatus.PRECONDITION_REQUIRED, "RECENT_AUTHENTICATION_REQUIRED", "Sign in again using OTP or Google before creating a password.");
        if (!work.tryAcquire()) throw new PasswordCreationException(HttpStatus.TOO_MANY_REQUESTS, "PASSWORD_CREATION_BUSY", "Password creation is busy. Please retry shortly.");
        try {
            String normalized = policy.normalizeAndValidate(password);
            breaches.requireUncompromised(normalized);
            // External screening and expensive hashing finish before the locked write transaction.
            return writer.create(principal, encoder.encode(normalized));
        } finally { work.release(); }
    }
    private void requireEnabled() {
        if (!feature.enabled()) throw new PasswordCreationException(HttpStatus.NOT_FOUND, "PASSWORD_CREATION_DISABLED", "Password creation is not available.");
    }
}
