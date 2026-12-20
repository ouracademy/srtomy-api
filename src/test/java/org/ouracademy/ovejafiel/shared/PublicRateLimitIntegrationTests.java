package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.bucket4j.TimeMeter;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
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
 * The rate per IP of the public endpoints, with a limit of two a minute (three for attendance).
 * Each test calls from an IP of its own, because the counters stay in the database between runs.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, PublicRateLimitIntegrationTests.Flags.class})
@TestPropertySource(
    properties = {"rate-limit.public.per-minute=2", "rate-limit.public.attendance-per-minute=3"})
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
  @Autowired DataSource dataSource;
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

  static String randomIpv6Block() {
    var bits = UUID.randomUUID().getMostSignificantBits();
    return "2001:db8:%x:%x".formatted(bits & 0xffff, (bits >> 16) & 0xffff);
  }

  /** Signing up to an event that does not exist: refused, but it counts. */
  EntityExchangeResult<String> signUp(String forwardedFor) {
    return post("/public/events/some-event/registrations", forwardedFor);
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
    assertThat(status(signUp(ip))).isNotEqualTo(429);
    assertThat(status(signUp(ip))).isNotEqualTo(429);

    var third = signUp(ip);

    assertThat(status(third)).isEqualTo(429);
    assertThat(Integer.parseInt(third.getResponseHeaders().getFirst("Retry-After")))
        .isBetween(1, 60);
    assertThat(third.getResponseBody()).contains("rate.limit").contains("Espera");
    assertThat(status(signUp(randomIp()))).isNotEqualTo(429);
  }

  @Test
  @DisplayName("el navegador puede leer el 429 y su espera desde el dominio de la web")
  void theBrowserCanReadThe429FromTheOriginOfTheWeb() {
    var ip = randomIp();
    signUp(ip);
    signUp(ip);

    var refused =
        client
            .post()
            .uri("/public/events/some-event/registrations")
            .header("X-Forwarded-For", ip)
            .header("Origin", "https://web.example.org")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectBody(String.class)
            .returnResult();

    assertThat(status(refused)).isEqualTo(429);
    assertThat(refused.getResponseHeaders().getFirst("Access-Control-Allow-Origin")).isNotNull();
    assertThat(refused.getResponseHeaders().getAccessControlExposeHeaders())
        .contains("Retry-After");
  }

  @Test
  @DisplayName("inscribirse, cancelar y reclamar comparten el límite de la IP")
  void signingUpCancellingAndComplainingShareTheLimitOfTheIp() {
    var ip = randomIp();
    signUp(ip);
    client
        .delete()
        .uri("/public/registrations/some-code")
        .header("X-Forwarded-For", ip)
        .exchange()
        .expectBody(String.class)
        .returnResult();

    assertThat(status(post("/complaints", ip))).isEqualTo(429);
  }

  @Test
  @DisplayName("marcar asistencia con el QR tiene su propio límite, más alto")
  void attendanceWithTheQrHasItsOwnHigherLimit() {
    var ip = randomIp();
    signUp(ip);
    signUp(ip);

    for (var i = 0; i < 3; i++) {
      assertThat(status(checkIn(ip))).isNotEqualTo(429);
    }
    assertThat(status(checkIn(ip))).isEqualTo(429);
  }

  @Test
  @DisplayName("cambiar de dirección IPv6 dentro del mismo bloque /64 no salta el límite")
  void changingTheIpv6AddressInsideTheSame64DoesNotSkipTheLimit() {
    var block = randomIpv6Block();
    signUp(block + "::1");
    signUp(block + ":aaaa:bbbb:cccc:dddd");

    assertThat(status(signUp(block + "::2"))).isEqualTo(429);
    assertThat(status(signUp(randomIpv6Block() + "::1"))).isNotEqualTo(429);
  }

  @Test
  @DisplayName("quien llama no elige su IP con la primera dirección de X-Forwarded-For")
  void theCallerCannotPickItsIpWithTheFirstForwardedAddress() {
    var ip = randomIp();
    signUp("1.1.1.1, " + ip);
    signUp("2.2.2.2, " + ip);

    assertThat(status(signUp("3.3.3.3, " + ip))).isEqualTo(429);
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
    var key = randomIp();
    var first = new PublicRateLimiter(dataSource, 2, TimeMeter.SYSTEM_MILLISECONDS);
    var second = new PublicRateLimiter(dataSource, 2, TimeMeter.SYSTEM_MILLISECONDS);

    assertThat(first.tryAcquire(key)).isEmpty();
    assertThat(second.tryAcquire(key)).isEmpty();

    assertThat(first.tryAcquire(key)).isPresent();
    assertThat(second.tryAcquire(key)).isPresent();
  }

  @Test
  @DisplayName("al pasar el tiempo la IP puede volver a llamar")
  void afterAWhileTheIpMayCallAgain() {
    var key = randomIp();
    var millis = new AtomicLong(System.currentTimeMillis());
    var limiter = new PublicRateLimiter(dataSource, 1, clock(millis));
    assertThat(limiter.tryAcquire(key)).isEmpty();
    var wait = limiter.tryAcquire(key);
    assertThat(wait).isPresent();
    assertThat(wait.get()).isBetween(Duration.ofSeconds(59), Duration.ofSeconds(60));

    millis.addAndGet(Duration.ofSeconds(61).toMillis());

    assertThat(limiter.tryAcquire(key)).isEmpty();
  }

  @Test
  @DisplayName("las cuentas que ya no frenan a nadie se borran")
  void bucketsThatAreFullAgainAreDeleted() throws InterruptedException {
    var key = randomIp();
    // So many a minute that the bucket is full again in ten milliseconds. The expiry that
    // Bucket4j stores follows the real clock, so this one cannot be faked.
    var limiter = new PublicRateLimiter(dataSource, 6_000, TimeMeter.SYSTEM_MILLISECONDS);
    limiter.tryAcquire(key);
    Thread.sleep(100);

    limiter.removeExpired(10_000);

    assertThat(
            jdbc.queryForObject(
                "select count(*) from public_rate_limit where id = ?", Integer.class, key))
        .isZero();
  }

  static TimeMeter clock(AtomicLong millis) {
    return new TimeMeter() {
      @Override
      public long currentTimeNanos() {
        return Duration.ofMillis(millis.get()).toNanos();
      }

      @Override
      public boolean isWallClockBased() {
        return true;
      }
    };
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
