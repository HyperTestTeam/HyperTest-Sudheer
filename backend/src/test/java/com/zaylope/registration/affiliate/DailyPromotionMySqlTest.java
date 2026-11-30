package com.zaylope.registration.affiliate;

import com.zaylope.registration.applicant.ApplicantRepository;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.ArrayList;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Opt-in, fresh dedicated schema only. Never drops tables, databases or existing records. */
@EnabledIfEnvironmentVariable(named = "DAILY_PROMO_MYSQL_TEST", matches = "true")
class DailyPromotionMySqlTest {
    @Test void uniqueConstraintAndRealConcurrentTransactionsPermitOneDailyDelivery() throws Exception {
        String url = System.getenv("DAILY_PROMO_TEST_JDBC_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/]+/zaylope_popup_test_[a-z0-9_]+(?:\\?.*)?")) {
            throw new IllegalArgumentException("A fresh zaylope_popup_test_* schema is required.");
        }
        var source = new DriverManagerDataSource(url,
            System.getenv("DAILY_PROMO_TEST_DB_USER"), System.getenv("DAILY_PROMO_TEST_DB_PASSWORD"));
        var jdbc = new JdbcTemplate(source);
        String schema = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertNotNull(schema); assertTrue(schema.matches("zaylope_popup_test_[a-z0-9_]+"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()", Integer.class),
            "Refusing to modify a populated fixture schema. Provision a new empty schema for each run.");
        jdbc.execute("CREATE TABLE applicants (applicant_id BIGINT UNSIGNED NOT NULL PRIMARY KEY) ENGINE=InnoDB");
        String migration = new ClassPathResource("db/migration/V14__add_daily_promotional_delivery.sql")
            .getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute(migration);
        jdbc.update("INSERT INTO applicants (applicant_id) VALUES (1), (2)");
        var policy = mock(MembershipActivationPolicy.class);
        when(policy.canAccessMembershipBenefits(any(), any())).thenReturn(true);
        var service = new DailyPromotionService(new DailyPromotionRepository(jdbc), mock(ApplicantRepository.class),
            mock(AffiliateMembershipRepository.class), policy,
            Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC));
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        var pool = Executors.newFixedThreadPool(8);
        try {
            var start = new CountDownLatch(1);
            var tasks = new ArrayList<Future<DailyPromotionService.Claim>>();
            for (int i = 0; i < 8; i++) tasks.add(pool.submit(() -> {
                start.await(); return transaction.execute(status -> service.claim(1));
            }));
            start.countDown();
            var winners = new ArrayList<DailyPromotionService.Claim>();
            for (var task : tasks) { var claim = task.get(20, TimeUnit.SECONDS); if (claim.eligible()) winners.add(claim); }
            assertEquals(1, winners.size());
            var winner = winners.getFirst();
            var token = new DailyPromotionService.Token(winner.day(), winner.token());
            assertTrue(transaction.execute(status -> service.authorize(1, token)).authorized());
            assertFalse(transaction.execute(status -> service.claim(1)).eligible());
            assertTrue(transaction.execute(status -> service.claim(2)).eligible());
            transaction.executeWithoutResult(status -> { service.acknowledge(1, token); service.acknowledge(1, token); });
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM affiliate_popup_daily WHERE applicant_id = 1 AND displayed_at IS NOT NULL", Integer.class));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM affiliate_popup_daily", Integer.class));
        } finally { pool.shutdownNow(); }
        // Keep the isolated fixture for inspection. No cleanup SQL is issued.
    }
}
