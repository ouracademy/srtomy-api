package org.ouracademy.ovejafiel.shared;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Counts the calls of each IP in a fixed minute, in the table {@code public_rate_limit}, so the
 * count is shared by every instance of Cloud Run. One statement does the whole step (insert, reset
 * the minute or add one), and the row lock of Postgres makes it exact under concurrency.
 */
class PublicRateLimiter {

  static final Duration WINDOW = Duration.ofMinutes(1);
  private static final Duration KEEP = Duration.ofHours(1);

  private final JdbcTemplate jdbc;
  private final int perMinute;
  private final Clock clock;

  PublicRateLimiter(JdbcTemplate jdbc, int perMinute, Clock clock) {
    this.jdbc = jdbc;
    this.perMinute = perMinute;
    this.clock = clock;
  }

  /** Counts one call of {@code ip}; empty when it may go on, else how long it must wait. */
  Optional<Duration> tryAcquire(String ip) {
    var now = clock.instant();
    var expired = Timestamp.from(now.minus(WINDOW));
    var count =
        jdbc.queryForObject(
            """
            INSERT INTO public_rate_limit AS r (ip, window_start, requests)
            VALUES (?, ?, 1)
            ON CONFLICT (ip) DO UPDATE SET
              requests = CASE WHEN r.window_start <= ? THEN 1 ELSE r.requests + 1 END,
              window_start = CASE WHEN r.window_start <= ? THEN ? ELSE r.window_start END
            RETURNING requests, window_start
            """,
            (rs, row) -> new Count(rs.getInt("requests"), rs.getTimestamp("window_start")),
            ip,
            Timestamp.from(now),
            expired,
            expired,
            Timestamp.from(now));
    // One call in a hundred sweeps the IPs that have not come back, so the table does not grow.
    if (ThreadLocalRandom.current().nextInt(100) == 0) {
      purgeOld();
    }
    if (count.requests() <= perMinute) {
      return Optional.empty();
    }
    var wait = Duration.between(now, count.windowStart().toInstant().plus(WINDOW));
    return Optional.of(wait.isNegative() ? Duration.ZERO : wait);
  }

  /** Deletes the IPs whose last minute ended more than an hour ago. */
  void purgeOld() {
    Instant limit = clock.instant().minus(KEEP);
    jdbc.update("DELETE FROM public_rate_limit WHERE window_start < ?", Timestamp.from(limit));
  }

  private record Count(int requests, Timestamp windowStart) {}
}
