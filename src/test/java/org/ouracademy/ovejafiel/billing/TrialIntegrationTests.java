package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.command.start_trial.StartTrialCommand;
import org.ouracademy.ovejafiel.billing.command.start_trial.StartTrialCommandHandler;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.party.domain.PartyId;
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
 * The 15-day trial of the Complete plan from the outside, against the real schema, with the clock
 * fixed by the test. Days are those of Lima: a church created on day 1 is in {@code TRIAL} until
 * the end of day 15.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, TrialIntegrationTests.Fixed.class})
@Story(value = "Iglesia › Plan y pagos", issue = 213)
class TrialIntegrationTests {

  static final ZoneId LIMA = ZoneId.of("America/Lima");
  static final LocalDate DAY_ONE = LocalDate.of(2026, 3, 10);

  /** A clock the test moves, and the flag turned on or off per test; nothing calls PostHog. */
  @TestConfiguration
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
      now = ZonedDateTime.of(day, java.time.LocalTime.of(hour, minute), LIMA).toInstant();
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
  @Autowired PlanCatalog catalog;
  @Autowired StartTrialCommandHandler startTrial;

  RestTestClient client;
  String owner;
  String stranger;
  String church;
  String location;

  @BeforeEach
  void setUp() {
    flag(true);
    clock.at(DAY_ONE, 12, 0);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = signUp("owner");
    stranger = signUp("stranger");
    church = createChurch();
    location =
        read(send(owner, HttpMethod.GET, "/organizations/" + church + "/childs", null).body())
            .get(0)
            .get("id")
            .asText();
  }

  @Test
  @DisplayName("una iglesia recién creada está en TRIAL con fin el día 15 y 15 días por delante")
  void aNewChurchIsOnTrialUntilDayFifteen() {
    var billing = billing(church);

    assertThat(billing.get("status").asText()).isEqualTo("TRIAL");
    assertThat(billing.get("plan").asText()).isEqualTo("COMPLETE");
    assertThat(billing.get("endsOn").asText()).isEqualTo(DAY_ONE.plusDays(14).toString());
    assertThat(billing.get("daysLeft").asInt()).isEqualTo(15);
  }

  @Test
  @DisplayName(
      "en la prueba GET billing muestra los 800 mensajes del asistente y los 400 recordatorios de Completo")
  void duringTheTrialBillingShowsTheQuotasOfComplete() {
    var billing = billing(church);

    assertThat(billing.get("maxAiMessages").asInt()).isEqualTo(800);
    assertThat(billing.get("maxWhatsappReminders").asInt()).isEqualTo(400);
  }

  @Test
  @DisplayName("las fechas de la fila de la prueba salen del reloj de la app, no de la base")
  void theDatesOfTheTrialRowComeFromTheClockOfTheApp() {
    var expected = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());

    assertThat(
            jdbc.queryForMap(
                    "select create_date, last_modified_date from billing_subscription"
                        + " where organization_id = ?::uuid",
                    church)
                .values())
        .containsExactly(Timestamp.valueOf(expected), Timestamp.valueOf(expected));
  }

  @Test
  @DisplayName("en la prueba se pueden registrar más de 50 personas y abrir una segunda sede")
  void duringTheTrialMoreThanFiftyPeopleAndASecondLocationAreAllowed() {
    for (var i = 0; i < 50; i++) {
      createPerson("Persona" + i);
    }
    var secondLocation = createLocation("Sede Norte");

    assertThat(secondLocation.status()).isEqualTo(201);
    var billing = billing(church);
    assertThat(billing.get("people").asInt()).isEqualTo(51);
    assertThat(billing.get("locations").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "en la prueba GET billing muestra los topes de Completo: personas y sedes sin límite")
  void duringTheTrialBillingShowsTheLimitsOfComplete() {
    var billing = billing(church);

    var complete = catalog.read().of(org.ouracademy.ovejafiel.billing.domain.Plan.COMPLETE);
    assertThat(billing.get("maxPeople").isNull()).isEqualTo(complete.getMaxPeople() == null);
    assertThat(billing.get("maxLocations").isNull()).isEqualTo(complete.getMaxLocations() == null);
  }

  @Test
  @DisplayName(
      "el día 15 sigue en TRIAL y el día 16 pasa a FREE: no se pierde nada pero no se agrega más")
  void onDaySixteenTheChurchIsFreeAgainWithItsDataAndItsLimits() {
    for (var i = 0; i < 50; i++) {
      createPerson("Persona" + i);
    }
    createLocation("Sede Norte");
    var before = billing(church);

    clock.at(DAY_ONE.plusDays(14), 23, 59);
    assertThat(billing(church).get("status").asText()).isEqualTo("TRIAL");
    assertThat(billing(church).get("daysLeft").asInt()).isEqualTo(1);

    clock.at(DAY_ONE.plusDays(15), 0, 1);
    var after = billing(church);
    assertThat(after.get("status").asText()).isEqualTo("FREE");
    assertThat(after.get("plan").asText()).isEqualTo("FREE");
    assertThat(after.get("endsOn").isNull()).isTrue();
    assertThat(after.get("daysLeft").isNull()).isTrue();
    assertThat(after.get("maxPeople").asInt()).isEqualTo(50);
    assertThat(after.get("maxLocations").asInt()).isEqualTo(1);
    assertThat(after.get("people")).isEqualTo(before.get("people"));
    assertThat(after.get("locations")).isEqualTo(before.get("locations"));

    var person = send(owner, HttpMethod.POST, "/people", person("Una más"));
    assertThat(person.status()).isEqualTo(402);
    assertThat(person.json().get("code").asText()).isEqualTo("limit.people");
    var sede = createLocation("Sede Sur");
    assertThat(sede.status()).isEqualTo(402);
    assertThat(sede.json().get("code").asText()).isEqualTo("limit.locations");
    assertThat(billing(church).get("people").asInt()).isEqualTo(51);
  }

  @Test
  @DisplayName(
      "la prueba no vuelve a empezar: crear una sede o consultar de nuevo no cambia el inicio")
  void theTrialNeverStartsAgain() {
    assertThat(trialStartedOn()).isEqualTo(DAY_ONE);

    clock.at(DAY_ONE.plusDays(3), 10, 0);
    assertThat(createLocation("Sede Norte").status()).isEqualTo(201);
    billing(church);
    assertThat(trialStartedOn()).isEqualTo(DAY_ONE);

    // Starting it again, by any path, leaves the first date.
    var again = startTrial.handle(new StartTrialCommand(new PartyId(UUID.fromString(church))));
    assertThat(again.started()).isFalse();
    assertThat(trialStartedOn()).isEqualTo(DAY_ONE);

    // Once it is over, a church that is FREE stays FREE after consulting or opening a location.
    clock.at(DAY_ONE.plusDays(20), 10, 0);
    assertThat(billing(church).get("status").asText()).isEqualTo("FREE");
    createLocation("Sede Sur");
    assertThat(billing(church).get("status").asText()).isEqualTo("FREE");
    assertThat(trialStartedOn()).isEqualTo(DAY_ONE);
  }

  @Test
  @DisplayName(
      "una iglesia sin fila de suscripción está en FREE y consultar su plan no le crea una")
  void aChurchWithoutARowIsFree() {
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", church);

    var billing = billing(church);

    assertThat(billing.get("status").asText()).isEqualTo("FREE");
    assertThat(billing.get("endsOn").isNull()).isTrue();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from billing_subscription where organization_id = ?::uuid",
                Integer.class,
                church))
        .isZero();
  }

  @Test
  @DisplayName("quien no tiene acceso a la iglesia recibe 403 en GET billing")
  void someoneWithoutAccessGets403() {
    assertThat(
            send(stranger, HttpMethod.GET, "/organizations/" + church + "/billing", null).status())
        .isEqualTo(403);
  }

  @Test
  @DisplayName(
      "con la bandera apagada la prueba se guarda igual pero nada se limita y billing da 404")
  void withTheFlagOffTheTrialIsStoredButNothingChanges() {
    flag(false);
    var other = createChurch();

    assertThat(
            jdbc.queryForObject(
                "select trial_started_on from billing_subscription where organization_id = ?::uuid",
                LocalDate.class,
                other))
        .isEqualTo(DAY_ONE);
    assertThat(send(owner, HttpMethod.GET, "/organizations/" + other + "/billing", null).status())
        .isEqualTo(404);
    clock.at(DAY_ONE.plusDays(30), 10, 0);
    for (var i = 0; i < 51; i++) {
      assertThat(createPersonIn(other, "Persona" + i).status()).isEqualTo(201);
    }
  }

  // --- helpers

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  LocalDate trialStartedOn() {
    return jdbc.queryForObject(
        "select trial_started_on from billing_subscription where organization_id = ?::uuid",
        LocalDate.class,
        church);
  }

  JsonNode billing(String node) {
    var response = send(owner, HttpMethod.GET, "/organizations/" + node + "/billing", null);
    assertThat(response.status()).isEqualTo(200);
    return response.json();
  }

  String createChurch() {
    return read(send(
                owner,
                HttpMethod.POST,
                "/organizations",
                """
                    {"name":"Iglesia","location":{"name":"Sede"},
                     "positions":[{"name":"Pastor","roleIds":["%s"]}],
                     "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                    """
                    .formatted(PredefinedRoles.ADMIN.value()))
            .body())
        .get("id")
        .asText();
  }

  Reply createLocation(String name) {
    return send(
        owner,
        HttpMethod.POST,
        "/organizations/locations",
        "{\"name\":\"%s\",\"parentId\":\"%s\"}".formatted(name, church));
  }

  String person(String firstName) {
    return "{\"firstName\":\"%s\",\"lastName\":\"Prueba\",\"organizationId\":\"%s\"}"
        .formatted(firstName, location);
  }

  void createPerson(String firstName) {
    assertThat(send(owner, HttpMethod.POST, "/people", person(firstName)).status()).isEqualTo(201);
  }

  Reply createPersonIn(String churchId, String firstName) {
    var children =
        read(send(owner, HttpMethod.GET, "/organizations/" + churchId + "/childs", null).body());
    return send(
        owner,
        HttpMethod.POST,
        "/people",
        "{\"firstName\":\"%s\",\"lastName\":\"Prueba\",\"organizationId\":\"%s\"}"
            .formatted(firstName, children.get(0).get("id").asText()));
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, name + "@example.org", true));
    return subject;
  }

  record Reply(int status, String body) {
    JsonNode json() {
      return read(body);
    }
  }

  Reply send(String subject, HttpMethod method, String uri, String body) {
    var request =
        client
            .method(method)
            .uri(uri)
            .headers(h -> h.setBearerAuth(TestSecurityConfig.validToken(jwtEncoder, subject)))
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
