package org.ouracademy.ovejafiel.shared;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.TimeMeter;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.jdbc.PrimaryKeyMapper;
import io.github.bucket4j.postgresql.Bucket4jPostgreSQL;
import io.github.bucket4j.postgresql.PostgreSQLSelectForUpdateBasedProxyManager;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;

/**
 * A bucket of Bucket4j per key in the table {@code public_rate_limit}, so the count is shared by
 * every instance of Cloud Run. A bucket holds {@code perMinute} calls and refills them little by
 * little over a minute.
 */
class PublicRateLimiter {

  private static final Duration WINDOW = Duration.ofMinutes(1);

  private final PostgreSQLSelectForUpdateBasedProxyManager<String> buckets;
  private final BucketConfiguration configuration;

  PublicRateLimiter(DataSource dataSource, int perMinute, TimeMeter clock) {
    this.buckets =
        (PostgreSQLSelectForUpdateBasedProxyManager<String>)
            Bucket4jPostgreSQL.selectForUpdateBasedBuilder(dataSource)
                .primaryKeyMapper(PrimaryKeyMapper.STRING)
                .table("public_rate_limit")
                .clientClock(clock)
                .expirationAfterWrite(
                    ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(
                        Duration.ZERO))
                .build();
    this.configuration =
        BucketConfiguration.builder()
            .addLimit(
                Bandwidth.builder().capacity(perMinute).refillGreedy(perMinute, WINDOW).build())
            .build();
  }

  /** Counts one call of {@code key}; empty when it may go on, else how long it must wait. */
  Optional<Duration> tryAcquire(String key) {
    var probe = buckets.getProxy(key, () -> configuration).tryConsumeAndReturnRemaining(1);
    // One call in a hundred sweeps the buckets that are full again, so the table does not grow.
    if (ThreadLocalRandom.current().nextInt(100) == 0) {
      removeExpired(100);
    }
    return probe.isConsumed()
        ? Optional.empty()
        : Optional.of(Duration.ofNanos(probe.getNanosToWaitForRefill()));
  }

  void removeExpired(int batch) {
    buckets.removeExpired(batch);
  }
}
