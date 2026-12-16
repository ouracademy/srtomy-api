package org.ouracademy.ovejafiel.shared.flags;

import com.posthog.server.PostHogEvaluateFlagsOptions;
import com.posthog.server.PostHogInterface;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads flags from PostHog by remote evaluation (ADR 0003 of the studio, ADR 0008). It never throws
 * and never waits longer than {@code timeout}: on a timeout, an error or a key PostHog does not
 * know it answers the default, which is off.
 *
 * <p>Privacy: flags are global, so every read is made for the constant {@link #DISTINCT_ID} with
 * geolocation off, and the class only reads flags: it never captures an event, identifies anyone or
 * sends the "flag called" event.
 *
 * <p>Each answer is kept {@code cacheTtl} per key and per process, so a switch-off reaches a
 * running process within that time. A failure is kept {@code failureTtl}, much shorter, so an
 * outage does not add {@code timeout} to every request.
 */
class PostHogFeatureFlags implements FeatureFlags, AutoCloseable {

  static final String DISTINCT_ID = "ovejafiel";
  static final Duration TIMEOUT = Duration.ofMillis(500);
  static final Duration CACHE_TTL = Duration.ofSeconds(30);
  static final Duration FAILURE_TTL = Duration.ofSeconds(5);

  private static final Logger log = LoggerFactory.getLogger(PostHogFeatureFlags.class);

  /** {@code value} is null when the read failed or PostHog does not know the key. */
  private record Entry(Boolean value, long expiresAtMillis) {}

  private final PostHogInterface client;
  private final Duration timeout;
  private final Duration cacheTtl;
  private final Duration failureTtl;
  private final Clock clock;
  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
  private final Map<String, Entry> cache = new ConcurrentHashMap<>();

  PostHogFeatureFlags(PostHogInterface client) {
    this(client, TIMEOUT, CACHE_TTL, FAILURE_TTL, Clock.systemUTC());
  }

  PostHogFeatureFlags(
      PostHogInterface client,
      Duration timeout,
      Duration cacheTtl,
      Duration failureTtl,
      Clock clock) {
    this.client = client;
    this.timeout = timeout;
    this.cacheTtl = cacheTtl;
    this.failureTtl = failureTtl;
    this.clock = clock;
  }

  @Override
  public boolean isEnabled(String key, boolean defaultValue) {
    var entry = cache.get(key);
    if (entry == null || entry.expiresAtMillis() <= clock.millis()) {
      entry = read(key);
      cache.put(key, entry);
    }
    return entry.value() == null ? defaultValue : entry.value();
  }

  private Entry read(String key) {
    try {
      var future = executor.submit(() -> evaluate(key));
      try {
        var value = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        return new Entry(value, clock.millis() + cacheTtl.toMillis());
      } catch (TimeoutException e) {
        future.cancel(true);
        throw e;
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return failed(key, e);
    } catch (ExecutionException | TimeoutException | RuntimeException e) {
      return failed(key, e);
    }
  }

  /** The flag's value, or null when PostHog did not return the key. */
  private Boolean evaluate(String key) {
    var options =
        PostHogEvaluateFlagsOptions.builder()
            .flagKeys(List.of(key))
            .onlyEvaluateLocally(false)
            .disableGeoip(true)
            .build();
    var evaluations = client.evaluateFlags(DISTINCT_ID, options);
    return evaluations.getKeys().contains(key) ? evaluations.isEnabled(key) : null;
  }

  private Entry failed(String key, Exception cause) {
    log.warn("Feature flag {} not read from PostHog, using its default: {}", key, cause.toString());
    return new Entry(null, clock.millis() + failureTtl.toMillis());
  }

  @Override
  public void close() {
    executor.shutdownNow();
    client.close();
  }
}
