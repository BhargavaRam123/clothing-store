package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.clothingstore.IntegrationTest;
import com.clothingstore.auth.RateLimiter.Rule;
import java.time.Duration;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class RateLimiterIT {

    @Autowired
    private RateLimiter limiter;

    @Autowired
    private JdbcTemplate jdbc;

    private final Rule rule =
            new Rule("test-" + UUID.randomUUID().toString().substring(0, 8), 5, Duration.ofMinutes(1));

    @Test
    void simultaneousAttemptsCannotPassTheLimit() throws Exception {
        Callable<Optional<Duration>> attempt = () -> limiter.attempt(rule, "someone");
        try (var pool = Executors.newFixedThreadPool(16)) {
            var allowed = pool.invokeAll(Collections.nCopies(40, attempt)).stream()
                    .filter(result -> result.resultNow().isEmpty())
                    .count();
            assertThat(allowed).isEqualTo(5);
        }
    }

    @Test
    void attemptsAreAllowedAgainWhenTheWindowEnds() {
        useUpLimit();
        assertThat(limiter.attempt(rule, "someone")).isPresent();
        assertThat(limiter.attempt(rule, "someone else")).isEmpty();

        endWindow();
        assertThat(limiter.attempt(rule, "someone")).isEmpty();
    }

    @Test
    void cleanupRemovesOnlyFinishedWindows() {
        limiter.attempt(rule, "someone");
        limiter.deleteExpired();
        assertThat(rows()).isEqualTo(1);

        endWindow();
        limiter.deleteExpired();
        assertThat(rows()).isZero();
    }

    private void useUpLimit() {
        for (int i = 0; i < rule.limit(); i++) {
            assertThat(limiter.attempt(rule, "someone")).isEmpty();
        }
    }

    private void endWindow() {
        jdbc.update("update rate_limit set window_ends_at = now() where bucket like ?", rule.name() + ":%");
    }

    private int rows() {
        return jdbc.queryForObject(
                "select count(*) from rate_limit where bucket like ?", Integer.class, rule.name() + ":%");
    }
}
