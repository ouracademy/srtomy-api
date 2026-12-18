package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommand;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommandHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * The rate per IP of the public endpoints, with a limit of two a minute. Each test calls from an IP
 * of its own, because the counters stay in the database between runs.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, PublicRateLimitIntegrationTests.Flags.class})
@TestPropertySource(properties = "rate-limit.public.per-minute=2")
@Story(value = "Iglesia › Plan y pagos", issue = 220)
class PublicRateLimitIntegrationTests {

  /** The flag is turned on or off per test; no test calls PostHog. */
  @TestConfiguration
  static class Flags {
    @Bean
    @Primary
    InMemoryFeatureFlags inMemoryFeatureFlags() {
      return new InMemoryFeatureFlags();
    }
  }

  @LocalServerPort int port;
  @Autowired FeatureFlags featureFlags;
  @Autowired JdbcTemplate jdbc;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;

  RestTestClient client;

  @BeforeEach
  void setUp() {
    flag(true);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
  }

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  static String randomIp() {
    var bits = UUID.randomUUID().getMostSignificantBits();
    return "10." + (bits & 0xff) + "." + ((bits >> 8) & 0xff) + "." + ((bits >> 16) & 0xff);
  }

  /** Marking attendance with a QR code that does not exist: refused, but it counts. */
  EntityExchangeResult<String> checkIn(String forwardedFor) {
    return post("/public/attendance/not-a-real-code", forwardedFor);
  }

  EntityExchangeResult<String> post(String uri, String forwardedFor) {
    return client
        .post()
        .uri(uri)
        .header("X-Forwarded-For", forwardedFor)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{}")
        .exchange()
        .expectBody(String.class)
        .returnResult();
  }

  int status(EntityExchangeResult<String> result) {
    return result.getStatus().value();
  }

  @Test
  @DisplayName("una IP que pasa el límite recibe 429 con Retry-After, y otra IP no se ve afectada")
  void anIpOverTheLimitGets429WithRetryAfterAndAnotherIpIsNotAffected() {
    var ip = randomIp();
    assertThat(status(checkIn(ip))).isNotEqualTo(429);
    assertThat(status(checkIn(ip))).isNotEqualTo(429);

    var third = checkIn(ip);

    assertThat(status(third)).isEqualTo(429);
    assertThat(Integer.parseInt(third.getResponseHeaders().getFirst("Retry-After")))
        .isBetween(1, 60);
    assertThat(third.getResponseBody()).contains("rate.limit").contains("Espera");
    assertThat(status(checkIn(randomIp()))).isNotEqualTo(429);
  }

  @Test
  @DisplayName("los cuatro endpoints públicos que escriben comparten el límite de la IP")
  void theFourWritingPublicEndpointsShareTheLimitOfTheIp() {
    var ip = randomIp();
    post("/public/events/some-event/registrations", ip);
    client
        .delete()
        .uri("/public/registrations/some-code")
        .header("X-Forwarded-For", ip)
        .exchange()
        .expectBody(String.class)
        .returnResult();

    assertThat(status(post("/complaints", ip))).isEqualTo(429);
    assertThat(status(checkIn(ip))).isEqualTo(429);
  }

  @Test
  @DisplayName("quien llama no elige su IP con la primera dirección de X-Forwarded-For")
  void theCallerCannotPickItsIpWithTheFirstForwardedAddress() {
    var ip = randomIp();
    checkIn("1.1.1.1, " + ip);
    checkIn("2.2.2.2, " + ip);

    assertThat(status(checkIn("3.3.3.3, " + ip))).isEqualTo(429);
  }

  @Test
  @DisplayName("los endpoints con sesión no tienen este límite")
  void signedInEndpointsAreNotLimited() {
    var subject = "auth0|limit-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, subject.substring(6) + "@example.org", true));
    var ip = randomIp();

    for (var i = 0; i < 5; i++) {
      var result =
          client
              .method(HttpMethod.GET)
              .uri("/me")
              .header("X-Forwarded-For", ip)
              .headers(h -> h.setBearerAuth(TestSecurityConfig.validToken(jwtEncoder, subject)))
              .exchange()
              .expectBody(String.class)
              .returnResult();
      assertThat(status(result)).isEqualTo(200);
    }
  }

  @Test
  @DisplayName("con la bandera apagada no se limita nada")
  void withTheFlagOffNothingIsLimited() {
    flag(false);
    var ip = randomIp();

    for (var i = 0; i < 4; i++) {
      assertThat(status(checkIn(ip))).isNotEqualTo(429);
    }
  }

  @Test
  @DisplayName("el límite vale entre instancias porque la cuenta está en Postgres")
  void theLimitHoldsAcrossInstancesBecauseTheCountIsInPostgres() {
    var ip = randomIp();
    var first = new PublicRateLimiter(jdbc, 2, Clock.systemUTC());
    var second = new PublicRateLimiter(jdbc, 2, Clock.systemUTC());

    assertThat(first.tryAcquire(ip)).isEmpty();
    assertThat(second.tryAcquire(ip)).isEmpty();

    assertThat(first.tryAcquire(ip)).isPresent();
    assertThat(second.tryAcquire(ip)).isPresent();
  }

  @Test
  @DisplayName("al terminar el minuto la IP puede volver a llamar, y las cuentas viejas se borran")
  void afterTheMinuteTheIpMayCallAgainAndOldCountsAreDeleted() {
    var ip = randomIp();
    var start = Instant.now();
    var limiter = new PublicRateLimiter(jdbc, 1, Clock.fixed(start, ZoneOffset.UTC));
    assertThat(limiter.tryAcquire(ip)).isEmpty();
    var wait = limiter.tryAcquire(ip);
    assertThat(wait).isPresent();
    assertThat(wait.get()).isBetween(Duration.ofSeconds(59), Duration.ofSeconds(61));

    var later = new PublicRateLimiter(jdbc, 1, Clock.fixed(start.plusSeconds(61), ZoneOffset.UTC));
    assertThat(later.tryAcquire(ip)).isEmpty();

    var muchLater =
        new PublicRateLimiter(
            jdbc, 1, Clock.fixed(start.plus(Duration.ofHours(2)), ZoneOffset.UTC));
    muchLater.purgeOld();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from public_rate_limit where ip = ?", Integer.class, ip))
        .isZero();
  }

  @Test
  @DisplayName("la IP es la última dirección de X-Forwarded-For o la remota")
  void theIpIsTheLastForwardedAddressOrTheRemoteOne() {
    var request = new MockHttpServletRequest();
    request.setRemoteAddr("169.254.1.1");
    assertThat(PublicRateLimitFilter.clientIp(request)).isEqualTo("169.254.1.1");
    request.addHeader("X-Forwarded-For", "8.8.8.8, 190.12.1.4");
    assertThat(PublicRateLimitFilter.clientIp(request)).isEqualTo("190.12.1.4");
  }
}
