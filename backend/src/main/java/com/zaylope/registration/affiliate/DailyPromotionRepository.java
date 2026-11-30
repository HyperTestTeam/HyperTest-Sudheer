package com.zaylope.registration.affiliate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.dao.EmptyResultDataAccessException;

@Repository
public class DailyPromotionRepository {
    private final JdbcTemplate jdbc;
    public DailyPromotionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void ensureRow(long applicant, LocalDate day, String hash, Instant expires) {
        jdbc.update("""
            INSERT INTO affiliate_popup_daily
              (applicant_id, popup_type, popup_date, claim_hash, claim_expires_at)
            VALUES (?, 'DAILY_DISCOVERY', ?, ?, ?)
            ON DUPLICATE KEY UPDATE applicant_id = applicant_id
            """, applicant, day, hash, Timestamp.from(expires));
    }

    public Delivery lock(long applicant, LocalDate day) {
        try { return jdbc.queryForObject("""
            SELECT claim_hash, claim_expires_at, authorized_at, displayed_at
            FROM affiliate_popup_daily
            WHERE applicant_id = ? AND popup_type = 'DAILY_DISCOVERY' AND popup_date = ?
            FOR UPDATE
            """, (rs, row) -> new Delivery(rs.getString(1), rs.getTimestamp(2).toInstant(),
                rs.getTimestamp(3) == null ? null : rs.getTimestamp(3).toInstant(),
                rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toInstant()), applicant, day);
        } catch (EmptyResultDataAccessException absent) { return null; }
    }

    public void reclaim(long applicant, LocalDate day, String hash, Instant expires) {
        jdbc.update("""
            UPDATE affiliate_popup_daily SET claim_hash = ?, claim_expires_at = ?
            WHERE applicant_id = ? AND popup_type = 'DAILY_DISCOVERY' AND popup_date = ?
            """, hash, Timestamp.from(expires), applicant, day);
    }

    public void authorize(long applicant, LocalDate day, Instant now) {
        jdbc.update("""
            UPDATE affiliate_popup_daily SET authorized_at = ? WHERE applicant_id = ?
            AND popup_type = 'DAILY_DISCOVERY' AND popup_date = ? AND authorized_at IS NULL
            """, Timestamp.from(now), applicant, day);
    }

    public void acknowledge(long applicant, LocalDate day, Instant now) {
        jdbc.update("""
            UPDATE affiliate_popup_daily SET displayed_at = ? WHERE applicant_id = ?
            AND popup_type = 'DAILY_DISCOVERY' AND popup_date = ? AND displayed_at IS NULL
            """, Timestamp.from(now), applicant, day);
    }

    public record Delivery(String hash, Instant expires, Instant authorized, Instant displayed) {}
}
