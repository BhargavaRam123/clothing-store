package com.clothingstore.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Counts attempts in PostgreSQL, so limits survive restarts and hold across several servers. */
@Component
class RateLimiter {

    record Rule(String name, int limit, Duration window) {}

    // One atomic statement: simultaneous requests cannot slip past the limit.
    private static final String COUNT_ATTEMPT = """
            insert into rate_limit as r (bucket, hits, window_ends_at)
            values (?, 1, now() + ? * interval '1 second')
            on conflict (bucket) do update set
                hits = case when r.window_ends_at <= now() then 1 else r.hits + 1 end,
                window_ends_at = case when r.window_ends_at <= now()
                    then excluded.window_ends_at else r.window_ends_at end
            returning hits, greatest(1, ceil(extract(epoch from window_ends_at - now())))::int as wait_seconds
            """;

    private final JdbcTemplate jdbc;

    RateLimiter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Counts one attempt and returns how long to wait if the limit has been passed. */
    Optional<Duration> attempt(Rule rule, String subject) {
        return jdbc.query(
                        COUNT_ATTEMPT,
                        (row, i) -> row.getInt("hits") > rule.limit()
                                ? Optional.of(Duration.ofSeconds(row.getInt("wait_seconds")))
                                : Optional.<Duration>empty(),
                        rule.name() + ":" + sha256(subject),
                        rule.window().toSeconds())
                .getFirst();
    }

    @Scheduled(fixedDelayString = "PT1H")
    void deleteExpired() {
        jdbc.update("delete from rate_limit where window_ends_at <= now()");
    }

    /** Hashed so the table does not collect plain emails and IP addresses. */
    private static String sha256(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
