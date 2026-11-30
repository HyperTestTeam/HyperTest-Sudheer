-- Additive only. Review target schema and Flyway history before deployment.
CREATE TABLE affiliate_popup_daily (
    applicant_id BIGINT UNSIGNED NOT NULL,
    popup_type VARCHAR(32) NOT NULL,
    popup_date DATE NOT NULL,
    claim_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    claim_expires_at TIMESTAMP(6) NOT NULL,
    authorized_at TIMESTAMP(6) NULL,
    displayed_at TIMESTAMP(6) NULL,
    PRIMARY KEY (applicant_id, popup_type, popup_date),
    CONSTRAINT fk_popup_daily_applicant FOREIGN KEY (applicant_id)
        REFERENCES applicants (applicant_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
