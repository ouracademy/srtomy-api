package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The monthly quota of the AI assistant from the outside, as the agent calls it, against the real
 * schema and with the clock fixed by the test. The free plan (a church whose trial is over) holds
 * two messages and five cents here so its caps are quick to reach; the real defaults are pinned in
 * {@code PlanCatalogIntegrationTests} ({@link InMemoryPlanCatalog}).
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, AiUsageIntegrationTests.Fixed.class})
@Story(value = "Iglesia › Plan y pagos", issue = 218)
class AiUsageIntegrationTests {

  static final ZoneId LIMA = ZoneId.of("America/Lima");

  /** A clock the test moves, and the flag turned on or off per test; nothing calls PostHog. */
  @TestConfiguration
  @Import(InMemoryPlanCatalogConfig.class)
  static class Fixed {
    @Bean
    @Primary
    MovableClock movableClock() {
      return new MovableClock();
    }

    @Bean
    @Primary
    InMemoryFeatureFlags inMemoryFeatureFlags() {
      return new InMemoryFeatureFlags();
    }
  }

  static final class MovableClock extends Clock {
    private volatile Instant now = Instant.EPOCH;

    void at(LocalDate day, int hour, int minute) {
      now = ZonedDateTime.of(day, LocalTime.of(hour, minute), LIMA).toInstant();
    }

    @Override
    public ZoneId getZone() {
      return LIMA;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return Clock.fixed(now, zone);
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired FeatureFlags featureFlags;
  @Autowired MovableClock clock;
  @Autowired JdbcTemplate jdbc;
  @Autowired InMemoryPlanCatalog catalog;

  RestTestClient client;
  String owner;
  String church;
  String location;

  @AfterEach
  void restoreFreePlan() {
    catalog.reset();
  }

  @BeforeEach
  void setUp() {
    catalog.aiCaps(Plan.FREE, 2, new java.math.BigDecimal("0.05"));
    flag(true);
    clock.at(LocalDate.of(2027, 3, 10), 12, 0);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = signUp("owner");
    var created =
        read(
            send(
                    token(owner),
                    HttpMethod.POST,
                    "/organizations",
                    """
                    {"name":"Iglesia","location":{"name":"Sede"},
                     "positions":[{"name":"Pastor","roleIds":["%s"]}],
                     "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                    """
                        .formatted(PredefinedRoles.ADMIN.value()))
                .body());
    church = created.get("id").asText();
    // A new church starts a trial of the Complete plan; these tests are about the free plan.
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", church);
    location =
        read(send(token(owner), HttpMethod.GET, "/organizations/" + church + "/childs", null)
                .body())
            .get(0)
            .get("id")
            .asText();
  }

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  @Test
  @DisplayName(
      "con la cuota del mes agotada, reserve niega con quota y no cuenta un mensaje más; cada reserva con cupo cuenta exactamente uno")
  void withTheMonthQuotaSpentReserveDeniesWithQuotaAndCountsNothingMore() {
    var first = reserve(location);
    assertThat(first.get("allowed").asBoolean()).isTrue();
    assertThat(first.get("used").asInt()).isEqualTo(1);
    assertThat(first.get("remaining").asInt()).isEqualTo(1);
    assertThat(first.get("reservationId").asText()).isNotBlank();
    // Any node of the church counts for the church.
    assertThat(reserve(church).get("used").asInt()).isEqualTo(2);

    var third = reserve(location);

    assertThat(third.get("allowed").asBoolean()).isFalse();
    assertThat(third.get("reason").asText()).isEqualTo("quota");
    assertThat(third.get("message").asText()).contains("2 mensajes");
    assertThat(third.get("reservationId").isNull()).isTrue();
    assertThat(counted()).isEqualTo(2);
    assertThat(reservations()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "con el costo del mes sobre el tope en dólares, reserve niega con spend aunque queden mensajes")
  void withTheMonthCostOverTheCapReserveDeniesWithSpend() {
    var reservation = reserve(location).get("reservationId").asText();
    // 10,000 output tokens of Sonnet 5.5 are 10 cents, over the 5 of the free plan.
    var recorded = recordUsage(reservation, "claude-sonnet-5-5", 1_000, 10_000, true);
    assertThat(recorded.get("costUsd").decimalValue()).isEqualByComparingTo("0.102");

    var next = reserve(location);

    assertThat(next.get("allowed").asBoolean()).isFalse();
    assertThat(next.get("reason").asText()).isEqualTo("spend");
    assertThat(next.get("remaining").asInt()).isEqualTo(1);
    assertThat(counted()).isEqualTo(1);
  }

  @Test
  @DisplayName("con el costo exactamente igual al tope, reserve niega: el tope es inclusivo")
  void withTheCostExactlyAtTheCapReserveDenies() {
    var reservation = reserve(location).get("reservationId").asText();
    // 5,000 output tokens of Sonnet 5.5 are exactly 5 cents.
    recordUsage(reservation, "claude-sonnet-5-5", 0, 5_000, true);
    assertThat(cost()).isEqualByComparingTo("0.05");

    assertThat(reserve(location).get("reason").asText()).isEqualTo("spend");
  }

  @Test
  @DisplayName("si se cumplen quota y spend a la vez, el motivo es quota")
  void whenQuotaAndSpendHoldTheReasonIsQuota() {
    reserve(location);
    var last = reserve(location).get("reservationId").asText();
    recordUsage(last, "claude-sonnet-5-5", 0, 10_000, true);

    assertThat(reserve(location).get("reason").asText()).isEqualTo("quota");
  }

  @Test
  @DisplayName(
      "en un mes nuevo el contador empieza en 0: de febrero a marzo y de diciembre a enero")
  void aNewMonthStartsAtZero() {
    clock.at(LocalDate.of(2027, 2, 28), 23, 59);
    reserve(location);
    reserve(location);
    assertThat(reserve(location).get("allowed").asBoolean()).isFalse();

    clock.at(LocalDate.of(2027, 3, 1), 0, 0);
    var march = reserve(location);
    assertThat(march.get("allowed").asBoolean()).isTrue();
    assertThat(march.get("used").asInt()).isEqualTo(1);

    clock.at(LocalDate.of(2027, 12, 31), 23, 59);
    reserve(location);
    assertThat(reserve(location).get("allowed").asBoolean()).isTrue();
    assertThat(reserve(location).get("allowed").asBoolean()).isFalse();

    clock.at(LocalDate.of(2028, 1, 1), 0, 0);
    assertThat(reserve(location).get("used").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName("el mes es el de Lima: a las 23:59 del último día todavía es el mes que termina")
  void theMonthIsTheOneOfLima() {
    // 23:30 in Lima on March 31 is already April 1 in UTC.
    clock.at(LocalDate.of(2027, 3, 31), 23, 30);
    reserve(location);
    clock.at(LocalDate.of(2027, 4, 1), 0, 30);
    assertThat(reserve(location).get("used").asInt()).isEqualTo(1);
    assertThat(
            jdbc.queryForList(
                "select month from billing_ai_usage where organization_id = ?::uuid",
                java.sql.Date.class,
                church))
        .hasSize(2);
  }

  @RepeatedTest(5)
  @DisplayName(
      "dos instancias que reservan a la vez con un solo mensaje libre: pasa exactamente una y el contador no supera el tope")
  void twoInstancesReservingTogetherNeverGoPastTheCap() throws Exception {
    reserve(location);
    var pool = Executors.newFixedThreadPool(8);
    try {
      Callable<Boolean> one = () -> reserve(location).get("allowed").asBoolean();
      var allowed = 0;
      for (var future : pool.invokeAll(Collections.nCopies(8, one))) {
        allowed += future.get() ? 1 : 0;
      }
      assertThat(allowed).isEqualTo(1);
      assertThat(counted()).isEqualTo(2);
    } finally {
      pool.shutdown();
    }
  }

  @Test
  @DisplayName(
      "record guarda el costo con el precio del modelo; un modelo desconocido se cobra al precio por defecto y se avisa")
  void recordPricesTheModelAndAnUnknownModelCostsAsTheDefault() {
    var known = reserve(location).get("reservationId").asText();
    var haiku = recordUsage(known, "claude-haiku-5-5", 2_000, 800, true);
    // 2,000 × 0.10 + 800 × 0.50 dollars per million.
    assertThat(haiku.get("costUsd").decimalValue()).isEqualByComparingTo("0.0006");
    assertThat(haiku.get("knownModel").asBoolean()).isTrue();

    var other = reserve(location).get("reservationId").asText();
    var unknown = recordUsage(other, "some-new-model", 2_000, 800, true);
    // Priced as the default model, Sonnet 5.5: 2,000 × 2 + 800 × 10.
    assertThat(unknown.get("costUsd").decimalValue()).isEqualByComparingTo("0.012");
    assertThat(unknown.get("knownModel").asBoolean()).isFalse();
    assertThat(cost()).isEqualByComparingTo("0.0126");
  }

  @Test
  @DisplayName("un record repetido para la misma reserva no cuenta dos veces")
  void aRepeatedRecordForTheSameReservationCountsOnce() {
    var reservation = reserve(location).get("reservationId").asText();

    var first = recordUsage(reservation, "claude-sonnet-5-5", 1_000, 1_000, true);
    var again = recordUsage(reservation, "claude-sonnet-5-5", 1_000, 1_000, true);

    assertThat(first.get("recorded").asBoolean()).isTrue();
    assertThat(again.get("recorded").asBoolean()).isFalse();
    assertThat(cost()).isEqualByComparingTo("0.012");
    assertThat(counted()).isEqualTo(1);
    assertThat(reservations()).isZero();
  }

  @Test
  @DisplayName("un mensaje que el modelo no llegó a responder se libera con answered false")
  void aMessageTheModelNeverAnsweredIsGivenBack() {
    var reservation = reserve(location).get("reservationId").asText();
    assertThat(counted()).isEqualTo(1);

    recordUsage(reservation, "claude-sonnet-5-5", 500, 0, false);
    recordUsage(reservation, "claude-sonnet-5-5", 500, 0, false);

    assertThat(counted()).isZero();
    assertThat(reserve(location).get("used").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "solo la cuenta de servicio del agente puede llamar: ni el scheduler, ni un usuario, ni sin token")
  void onlyTheAgentServiceAccountMayCall() {
    var body = "{\"nodeId\":\"%s\",\"channel\":\"PORTAL\"}".formatted(location);

    assertThat(call("reserve", body, TestSecurityConfig.schedulerToken(jwtEncoder)).status())
        .isEqualTo(403);
    // The owner of the church, with a valid Auth0 token: the internal chain refuses it.
    assertThat(call("reserve", body, TestSecurityConfig.validToken(jwtEncoder, owner)).status())
        .isEqualTo(401);
    assertThat(call("reserve", body, null).status()).isEqualTo(401);
    assertThat(
            call(
                    "record",
                    "{\"reservationId\":\"%s\",\"model\":\"m\",\"inputTokens\":1,\"outputTokens\":1,\"cacheReadTokens\":0,\"cacheWriteTokens\":0,\"answered\":true}"
                        .formatted(UUID.randomUUID()),
                    TestSecurityConfig.schedulerToken(jwtEncoder))
                .status())
        .isEqualTo(403);

    assertThat(counted()).isZero();
    assertThat(call("reserve", body, TestSecurityConfig.agentToken(jwtEncoder)).status())
        .isEqualTo(200);
  }

  @Test
  @DisplayName(
      "GET billing muestra el uso de IA del mes contra el tope de su plan, igual al contador de reserve")
  void getBillingShowsTheAiUseOfTheMonth() {
    reserve(location);
    reserve(church);

    var billing =
        read(
            send(token(owner), HttpMethod.GET, "/organizations/" + location + "/billing", null)
                .body());

    assertThat(billing.get("aiMessages").asInt()).isEqualTo(2);
    assertThat(billing.get("maxAiMessages").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName("una iglesia que no existe da 404 en reserve y no cuenta nada")
  void anUnknownNodeIsNotFound() {
    var reply =
        call(
            "reserve",
            "{\"nodeId\":\"0195f0a0-0000-7000-8000-00000000dead\",\"channel\":\"PORTAL\"}",
            TestSecurityConfig.agentToken(jwtEncoder));

    assertThat(reply.status()).isEqualTo(404);
    assertThat(counted()).isZero();
  }

  @Test
  @DisplayName(
      "con la bandera apagada reserve dice que sí sin contar, record no hace nada y GET billing da 404")
  void withTheFlagOffNothingIsCountedAndBillingIsNotFound() {
    flag(false);

    // Past the two messages of the plan: nothing is denied.
    for (var i = 0; i < 3; i++) {
      var reply = reserve(location);
      assertThat(reply.get("allowed").asBoolean()).isTrue();
      assertThat(reply.get("reservationId").isNull()).isTrue();
    }
    var recorded =
        call(
            "record",
            "{\"reservationId\":\"%s\",\"model\":\"claude-sonnet-5-5\",\"inputTokens\":1,\"outputTokens\":1,\"cacheReadTokens\":0,\"cacheWriteTokens\":0,\"answered\":true}"
                .formatted(UUID.randomUUID()),
            TestSecurityConfig.agentToken(jwtEncoder));
    assertThat(recorded.status()).isEqualTo(200);

    assertThat(counted()).isZero();
    assertThat(reservations()).isZero();
    assertThat(
            send(token(owner), HttpMethod.GET, "/organizations/" + church + "/billing", null)
                .status())
        .isEqualTo(404);
  }

  // --- helpers

  JsonNode reserve(String node) {
    var reply =
        call(
            "reserve",
            "{\"nodeId\":\"%s\",\"channel\":\"PORTAL\"}".formatted(node),
            TestSecurityConfig.agentToken(jwtEncoder));
    assertThat(reply.status()).isEqualTo(200);
    return read(reply.body());
  }

  JsonNode recordUsage(
      String reservationId, String model, long input, long output, boolean answered) {
    var reply =
        call(
            "record",
            ("{\"reservationId\":\"%s\",\"model\":\"%s\",\"inputTokens\":%d,\"outputTokens\":%d,"
                    + "\"cacheReadTokens\":0,\"cacheWriteTokens\":0,\"answered\":%b}")
                .formatted(reservationId, model, input, output, answered),
            TestSecurityConfig.agentToken(jwtEncoder));
    assertThat(reply.status()).isEqualTo(200);
    return read(reply.body());
  }

  /** Messages counted for the church, over every month. */
  int counted() {
    return jdbc.queryForObject(
        "select coalesce(sum(messages), 0) from billing_ai_usage where organization_id = ?::uuid",
        Integer.class,
        church);
  }

  java.math.BigDecimal cost() {
    return jdbc.queryForObject(
        "select coalesce(sum(cost_usd), 0) from billing_ai_usage where organization_id = ?::uuid",
        java.math.BigDecimal.class,
        church);
  }

  int reservations() {
    return jdbc.queryForObject(
        "select count(*) from billing_ai_reservation where organization_id = ?::uuid",
        Integer.class,
        church);
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, name + "@example.org", true));
    return subject;
  }

  String token(String subject) {
    return TestSecurityConfig.validToken(jwtEncoder, subject);
  }

  record Reply(int status, String body) {}

  Reply call(String path, String body, String bearer) {
    var request =
        client
            .post()
            .uri("/internal/billing/ai-usage/" + path)
            .contentType(MediaType.APPLICATION_JSON);
    if (bearer != null) {
      request.headers(h -> h.setBearerAuth(bearer));
    }
    var result = request.body(body).exchange().returnResult(String.class);
    return new Reply(result.getStatus().value(), result.getResponseBody());
  }

  Reply send(String bearer, HttpMethod method, String uri, String body) {
    var request =
        client
            .method(method)
            .uri(uri)
            .headers(h -> h.setBearerAuth(bearer))
            .contentType(MediaType.APPLICATION_JSON);
    if (body != null) {
      request.body(body);
    }
    var result = request.exchange().returnResult(String.class);
    return new Reply(result.getStatus().value(), result.getResponseBody());
  }

  static JsonNode read(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
