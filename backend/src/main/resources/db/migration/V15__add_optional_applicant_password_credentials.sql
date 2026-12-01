-- Additive. V14 remains a separate pending migration; review main-schema history before rollout.
CREATE TABLE applicant_password_credentials (
    credential_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    applicant_id BIGINT UNSIGNED NOT NULL,
    password_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    password_created_at TIMESTAMP(6) NOT NULL,
    password_updated_at TIMESTAMP(6) NOT NULL,
    credential_version BIGINT NOT NULL DEFAULT 1,
    PRIMARY KEY (credential_id),
    CONSTRAINT uk_applicant_password_owner UNIQUE (applicant_id),
    CONSTRAINT fk_applicant_password_owner FOREIGN KEY (applicant_id)
        REFERENCES applicants (applicant_id) ON DELETE RESTRICT,
    CONSTRAINT ck_applicant_password_version CHECK (credential_version >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE applicant_security_events (
    event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    applicant_id BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(48) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (event_id),
    INDEX ix_applicant_security_owner_time (applicant_id, occurred_at),
    CONSTRAINT fk_applicant_security_owner FOREIGN KEY (applicant_id)
        REFERENCES applicants (applicant_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
