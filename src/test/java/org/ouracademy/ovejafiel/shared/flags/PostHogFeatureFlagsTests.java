package org.ouracademy.ovejafiel.shared.flags;

import static org.assertj.core.api.Assertions.assertThat;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * {@link PostHogFeatureFlags} against a local HTTP server standing in for PostHog: it records every
 * request, so the tests can say what is sent and what is not.
 */
class PostHogFeatureFlagsTests {

  private static final String KEY = "release_example";

  private HttpServer server;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> bodies = new CopyOnWriteArrayList<>();
  private final AtomicReference<Handler> handler = new AtomicReference<>();
  private PostHogFeatureFlags flags;
  private final MutableClock clock = new MutableClock();

  @FunctionalInterface
  private interface Handler {
    void handle(HttpExchange exchange) throws IOException;
  }

  @BeforeEach
  void startThePostHogDouble() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
          bodies.add(readBody(exchange));
          handler.get().handle(exchange);
        });
    server.start();
    answerWith(200, flagsResponse(true));
    flags = flagsWithTimeout(Duration.ofMillis(500));
  }

  @AfterEach
  void stop() {
    flags.close();
    server.stop(0);
  }

  @Test
  void aFlagThatIsOnInPostHogIsOn() {
    assertThat(flags.isEnabled(KEY, false)).isTrue();
  }

  @Test
  void aFlagThatIsOffInPostHogIsOffEvenWhenItsDefaultIsOn() {
    answerWith(200, flagsResponse(false));

    assertThat(flags.isEnabled(KEY, true)).isFalse();
  }

  @Test
  void aKeyPostHogDoesNotKnowAnswersTheDefault() {
    assertThat(flags.isEnabled("release_unknown", false)).isFalse();
    assertThat(flags.isEnabled("release_unknown", true)).isTrue();
  }

  @Test
  void aTimeoutAnswersTheDefaultWithinTheMaximumTime() {
    flags.close();
    flags = flagsWithTimeout(Duration.ofMillis(200));
    handler.set(
        exchange -> {
          sleep(3000);
          respond(exchange, 200, flagsResponse(true));
        });

    long start = System.nanoTime();
    boolean enabled = flags.isEnabled(KEY, false);
    long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

    assertThat(enabled).isFalse();
    assertThat(millis).isLessThan(1500);
  }

  @Test
  void aServerErrorAnswersTheDefault() {
    answerWith(500, "{\"error\":\"boom\"}");

    assertThat(flags.isEnabled(KEY, false)).isFalse();
  }

  @Test
  void aBodyThatIsNotJsonAnswersTheDefault() {
    answerWith(200, "<html>not flags</html>");

    assertThat(flags.isEnabled(KEY, false)).isFalse();
  }

  @Test
  void anUnreachableHostAnswersTheDefault() {
    server.stop(0);

    assertThat(flags.isEnabled(KEY, false)).isFalse();
  }

  @Test
  void anAnswerIsKeptUntilTheCacheExpires() {
    assertThat(flags.isEnabled(KEY, false)).isTrue();
    answerWith(200, flagsResponse(false));
    clock.advance(PostHogFeatureFlags.CACHE_TTL.minusSeconds(1));

    assertThat(flags.isEnabled(KEY, false)).isTrue();
    assertThat(flagReads()).isEqualTo(1);

    clock.advance(Duration.ofSeconds(2));

    assertThat(flags.isEnabled(KEY, false)).isFalse();
    assertThat(flagReads()).isEqualTo(2);
  }

  @Test
  void aFailureIsKeptBrieflySoAnOutageDoesNotSlowEveryRequest() {
    answerWith(500, "{}");

    assertThat(flags.isEnabled(KEY, false)).isFalse();
    assertThat(flags.isEnabled(KEY, false)).isFalse();
    assertThat(flagReads()).isEqualTo(1);
  }

  @Test
  void nothingButFlagReadsIsSentAndNoOneIsIdentified() {
    flags.isEnabled(KEY, false);
    flags.isEnabled("release_other", false);
    flags.close();

    assertThat(requests).isNotEmpty().allMatch(request -> request.startsWith("POST /flags"));
    assertThat(bodies)
        .allSatisfy(
            body -> {
              assertThat(body).contains("\"distinct_id\":\"ovejafiel\"");
              assertThat(body).contains("\"geoip_disable\":true");
            });
  }

  @Test
  void withoutTheTokenOrTheHostNoClientIsBuiltAndEveryFlagAnswersItsDefault() {
    for (var properties :
        List.of(
            new String[] {},
            new String[] {"posthog.host=" + url()},
            new String[] {"posthog.project-token=phc_test"},
            new String[] {"posthog.project-token= ", "posthog.host=" + url()})) {
      new ApplicationContextRunner()
          .withUserConfiguration(FeatureFlagsConfig.class)
          .withPropertyValues(properties)
          .run(
              context -> {
                assertThat(context).hasNotFailed();
                var featureFlags = context.getBean(FeatureFlags.class);
                assertThat(featureFlags).isInstanceOf(DefaultFeatureFlags.class);
                assertThat(featureFlags.isEnabled(KEY, false)).isFalse();
                assertThat(featureFlags.isEnabled(KEY, true)).isTrue();
              });
    }
    assertThat(requests).isEmpty();
  }

  @Test
  void withTheTokenAndTheHostFlagsAreReadFromPostHog() {
    new ApplicationContextRunner()
        .withUserConfiguration(FeatureFlagsConfig.class)
        .withPropertyValues("posthog.project-token=phc_test", "posthog.host=" + url())
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context.getBean(FeatureFlags.class).isEnabled(KEY, false)).isTrue();
              assertThat(requests).allMatch(request -> request.startsWith("POST /flags"));
            });
  }

  private PostHogFeatureFlags flagsWithTimeout(Duration timeout) {
    var client =
        PostHog.Companion.with(
            new PostHogConfig.Builder("phc_test")
                .host(url())
                .preloadFeatureFlags(false)
                .remoteConfig(false)
                .sendFeatureFlagEvent(false)
                .featureFlagCacheMaxAgeMs(1)
                .build());
    return new PostHogFeatureFlags(
        client, timeout, PostHogFeatureFlags.CACHE_TTL, PostHogFeatureFlags.FAILURE_TTL, clock);
  }

  private String url() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private long flagReads() {
    return requests.stream().filter(request -> request.startsWith("POST /flags")).count();
  }

  private void answerWith(int status, String body) {
    handler.set(exchange -> respond(exchange, status, body));
  }

  /** The SDK compresses its requests with gzip. */
  private static String readBody(HttpExchange exchange) throws IOException {
    var raw = exchange.getRequestBody().readAllBytes();
    if ("gzip".equalsIgnoreCase(exchange.getRequestHeaders().getFirst("Content-Encoding"))) {
      try (var in = new GZIPInputStream(new ByteArrayInputStream(raw))) {
        raw = in.readAllBytes();
      }
    }
    return new String(raw, StandardCharsets.UTF_8);
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    var bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static String flagsResponse(boolean enabled) {
    return """
        {"requestId":"r1","errorsWhileComputingFlags":false,"flags":{"%s":{"key":"%s",\
        "enabled":%s,"variant":null,"reason":{"code":"condition_match","description":"x",\
        "condition_index":0},"metadata":{"id":1,"version":1,"payload":null}}}}
        """
        .formatted(KEY, KEY, enabled);
  }

  /** A clock the test moves by hand, so no test sleeps to expire the cache. */
  private static final class MutableClock extends Clock {
    private Instant now = Instant.parse("2026-12-15T10:00:00Z");

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
