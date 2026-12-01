package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.validation.ApplicantInputValidator;
import com.zaylope.registration.registration.IndianMobileNumber;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class PasswordLoginIdentity {
    private final ApplicantRepository applicants;

    public PasswordLoginIdentity(ApplicantRepository applicants) {
        this.applicants = applicants;
    }

    public String normalize(String raw) {
        if (raw == null || raw.length() > 254) return null;
        try {
            String value = raw.trim();
            return value.contains("@")
                    ? ApplicantInputValidator.normalizeEmail(value)
                    : IndianMobileNumber.normalize(value);
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    public Optional<Applicant> resolve(String normalized) {
        return resolveForLogin(normalized).applicant();
    }

    public Resolution resolveForLogin(String normalized) {
        if (normalized == null) return rejected(PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_FOUND);

        return normalized.contains("@")
                ? resolveEmail(normalized)
                : resolveMobile(normalized);
    }

    public boolean trusted(Applicant applicant, String value) {
        if (value == null) return false;
        return value.contains("@")
                ? applicant.isTrustedEmailVerified()
                        && (applicant.isEmailCaseSensitive()
                                ? value.equals(applicant.getEmail())
                                : value.equalsIgnoreCase(applicant.getEmail()))
                : applicant.isMobileVerified() && value.equals(applicant.getMobileNumber());
    }

    private Resolution resolveEmail(String normalized) {
        var trustedCandidates = applicants.findTrustedEmailLoginCandidates(
                normalized,
                Applicant.EMAIL_METHOD_OTP,
                Applicant.EMAIL_METHOD_GOOGLE,
                PageRequest.of(0, 2));
        if (trustedCandidates.size() > 1) {
            return rejected(PasswordLoginDiagnostics.Reason.IDENTIFIER_AMBIGUOUS);
        }
        if (trustedCandidates.size() == 1) {
            Applicant candidate = trustedCandidates.getFirst();
            return trusted(candidate, normalized)
                    ? accepted(candidate)
                    : rejected(PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_VERIFIED);
        }

        boolean exists = !applicants.findEmailLoginCandidates(normalized, PageRequest.of(0, 1)).isEmpty();
        return rejected(exists
                ? PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_VERIFIED
                : PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_FOUND);
    }

    private Resolution resolveMobile(String normalized) {
        var trustedCandidates = applicants.findTop2ByMobileNumberAndMobileVerifiedTrueOrderByApplicantIdAsc(normalized);
        if (trustedCandidates.size() > 1) {
            return rejected(PasswordLoginDiagnostics.Reason.IDENTIFIER_AMBIGUOUS);
        }
        if (trustedCandidates.size() == 1) {
            Applicant candidate = trustedCandidates.getFirst();
            return trusted(candidate, normalized)
                    ? accepted(candidate)
                    : rejected(PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_VERIFIED);
        }

        boolean exists = !applicants.findTop2ByMobileNumberOrderByApplicantIdAsc(normalized).isEmpty();
        return rejected(exists
                ? PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_VERIFIED
                : PasswordLoginDiagnostics.Reason.IDENTIFIER_NOT_FOUND);
    }

    private static Resolution accepted(Applicant applicant) {
        return new Resolution(Optional.of(applicant), null);
    }

    private static Resolution rejected(PasswordLoginDiagnostics.Reason reason) {
        return new Resolution(Optional.empty(), reason);
    }

    public record Resolution(Optional<Applicant> applicant, PasswordLoginDiagnostics.Reason failureReason) {}
}
