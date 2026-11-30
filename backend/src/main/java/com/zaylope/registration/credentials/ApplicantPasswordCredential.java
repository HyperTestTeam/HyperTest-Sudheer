package com.zaylope.registration.credentials;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Pattern;

@Entity
@Table(name = "applicant_password_credentials", uniqueConstraints = @UniqueConstraint(name = "uk_applicant_password_owner", columnNames = "applicant_id"))
public class ApplicantPasswordCredential {
    private static final Pattern ARGON2ID = Pattern.compile("^\\$argon2id\\$v=19\\$m=([0-9]{1,6}),t=([0-9]{1,2}),p=([0-9]{1,2})\\$([A-Za-z0-9+/]{22,86})\\$([A-Za-z0-9+/]{43,86})$");
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "credential_id") private Long credentialId;
    @Column(name = "applicant_id", nullable = false, updatable = false) private Long applicantId;
    @Column(name = "password_hash", nullable = false, length = 255) private String passwordHash;
    @Column(name = "password_created_at", nullable = false) private Instant createdAt;
    @Column(name = "password_updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "credential_version", nullable = false) private long credentialVersion = 1;
    protected ApplicantPasswordCredential() {}
    public ApplicantPasswordCredential(long applicantId, String encoded, Instant now) {
        this.applicantId = applicantId; passwordHash = encoded; createdAt = now; updatedAt = now;
    }
    public String encodedForVerification() { return passwordHash; }
    public long versionForVerification() { return credentialVersion; }
    /** Structural integrity only; the password must still pass Argon2 verification. Never expose the encoding. */
    public boolean isUsableForAuthentication() {
        if (credentialVersion < 1 || passwordHash == null || passwordHash.length() > 255) return false;
        var match = ARGON2ID.matcher(passwordHash);
        if (!match.matches()) return false;
        int memory = Integer.parseInt(match.group(1)), iterations = Integer.parseInt(match.group(2)), parallelism = Integer.parseInt(match.group(3));
        if (memory < 19456 || memory > 262144 || iterations < 2 || iterations > 10 || parallelism < 1 || parallelism > 8) return false;
        try {
            byte[] salt = Base64.getDecoder().decode(match.group(4)), hash = Base64.getDecoder().decode(match.group(5));
            return salt.length >= 16 && salt.length <= 64 && hash.length >= 32 && hash.length <= 64
                && Base64.getEncoder().withoutPadding().encodeToString(salt).equals(match.group(4))
                && Base64.getEncoder().withoutPadding().encodeToString(hash).equals(match.group(5));
        } catch (IllegalArgumentException malformed) { return false; }
    }
    public void replacePassword(String encoded, Instant now) {
        passwordHash = encoded; updatedAt = now; credentialVersion = Math.addExact(credentialVersion, 1);
    }
    @Override public String toString() { return "ApplicantPasswordCredential[REDACTED]"; }
}
