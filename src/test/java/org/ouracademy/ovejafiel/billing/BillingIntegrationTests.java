package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFlagsConfig;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommand;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommandHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The free plan (of a church that has no trial) from the outside, against the real schema. The free
 * plan holds two people here (the creator of the church and one more), so its limit is quick to
 * reach ({@link FreePlanOverride}); the real 50 is pinned in {@code PlanCatalogIntegrationTests}.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, InMemoryFlagsConfig.class})
@Story(
    value = "Iglesia › Plan y pagos",
    issue = {212, 285})
class BillingIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired FeatureFlags featureFlags;
  @Autowired JdbcTemplate jdbc;
  FreePlanOverride freePlan;

  RestTestClient client;
  String owner;
  String stranger;
  String church;
  String location;

  @AfterEach
  void restoreFreePlan() {
    freePlan.restore();
  }

  @BeforeEach
  void setUp() {
    freePlan = FreePlanOverride.set(jdbc, Map.of("max_people", 2));
    flag(true);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = signUp("owner");
    stranger = signUp("stranger");
    church = createChurch(owner);
    // These tests are about the free plan: a church created before the 15-day trial existed has no
    // trial row and is free. The trial itself is in TrialIntegrationTests.
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", church);
    location = locationOf(owner, church);
  }

  /** The flag is turned on or off per test; no test calls PostHog. */
  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  @Test
  @DisplayName(
      "una iglesia gratis llena recibe 402 al registrar o reactivar a una persona más, y no se guarda nada")
  void aFullFreeChurchGets402OnRegisteringOrRestoringOnePersonMore() {
    var beto = createPerson("Beto");
    assertThat(peopleUsed()).isEqualTo(2);

    var refused = send(owner, HttpMethod.POST, "/people", person("Carla"));
    assertThat(refused.status()).isEqualTo(402);
    assertThat(refused.json().get("code").asText()).isEqualTo("limit.people");
    assertThat(refused.json().get("detail").asText())
        .contains("plan Gratis incluye hasta 2 personas")
        .contains("plan Básico");
    assertThat(peopleUsed()).isEqualTo(2);

    // Removing someone from the church makes room; bringing them back when the room was taken is
    // refused too.
    assertThat(
            send(
                    owner,
                    HttpMethod.DELETE,
                    "/people/%s?organizationId=%s".formatted(beto, church),
                    null)
                .status())
        .isEqualTo(204);
    createPerson("Carla");
    var restore =
        send(
            owner,
            HttpMethod.POST,
            "/people/%s/restore?organizationId=%s".formatted(beto, location),
            null);
    assertThat(restore.status()).isEqualTo(402);
    assertThat(restore.json().get("code").asText()).isEqualTo("limit.people");
    assertThat(peopleUsed()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "con la iglesia llena, reactivar en la sede a quien sigue activo en la iglesia responde 200 y el conteo no cambia")
  void aFullChurchRestoresSomeoneItAlreadyCounts() {
    var beto = createPerson("Beto");
    remove(beto, location);
    assertThat(peopleUsed()).isEqualTo(2);

    assertThat(restore(beto).status()).isEqualTo(200);
    assertThat(peopleUsed()).isEqualTo(2);
    assertThat(restore(beto).status()).isEqualTo(409);
  }

  @Test
  @DisplayName(
      "con la iglesia llena, quien sigue activo en un grupo se reactiva en otro y el conteo no cambia")
  void aFullChurchRestoresInAnotherGroupSomeoneStillActive() {
    var choir = createGroup("Coro");
    var youth = createGroup("Jóvenes");
    var beto = createPerson(owner, "Beto", choir);
    assertThat(peopleUsed()).isEqualTo(2);

    assertThat(restore(beto, youth).status()).isEqualTo(200);
    assertThat(peopleUsed()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "quien solo está activo en otra iglesia recibe 402 en la llena y entra cuando hay lugar")
  void someoneActiveOnlyInAnotherChurchNeedsRoom() {
    var beto = createPerson("Beto");
    var otherLocation = locationOf(stranger, createChurchWithoutTrial(stranger));
    var dina = createPerson(stranger, "Dina", otherLocation);

    var refused = restore(dina);
    assertThat(refused.status()).isEqualTo(402);
    assertThat(refused.json().get("code").asText()).isEqualTo("limit.people");

    remove(beto, church);
    assertThat(peopleUsed()).isEqualTo(1);
    assertThat(restore(dina).status()).isEqualTo(200);
    assertThat(peopleUsed()).isEqualTo(2);
  }

  @Test
  @DisplayName("con la bandera apagada se reactiva a alguien aunque la iglesia esté llena")
  void withTheFlagOffAFullChurchRestoresAnyone() {
    var beto = createPerson("Beto");
    remove(beto, church);
    createPerson("Carla");
    flag(false);

    assertThat(restore(beto).status()).isEqualTo(200);
  }

  @Test
  @DisplayName("una iglesia gratis con una sede recibe 402 al abrir otra, y no se crea")
  void aFreeChurchWithOneLocationGets402OnOpeningAnother() {
    var refused =
        send(
            owner,
            HttpMethod.POST,
            "/organizations/locations",
            "{\"name\":\"Sede Norte\",\"parentId\":\"%s\"}".formatted(church));

    assertThat(refused.status()).isEqualTo(402);
    assertThat(refused.json().get("code").asText()).isEqualTo("limit.locations");
    assertThat(refused.json().get("detail").asText())
        .contains("plan Gratis incluye 1 sede")
        .contains("plan Completo");
    assertThat(
            read(send(owner, HttpMethod.GET, "/organizations/" + church + "/childs", null).body())
                .size())
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "GET billing muestra el plan Gratis, el uso contra los topes y los precios de los tres planes")
  void getBillingShowsTheFreePlanItsUseAndThePricesOfTheThreePlans() {
    var response = send(owner, HttpMethod.GET, "/organizations/" + location + "/billing", null);

    assertThat(response.status()).isEqualTo(200);
    var billing = response.json();
    assertThat(billing.get("churchId").asText()).isEqualTo(church);
    assertThat(billing.get("plan").asText()).isEqualTo("FREE");
    assertThat(billing.get("status").asText()).isEqualTo("FREE");
    assertThat(billing.get("people").asInt()).isEqualTo(1);
    assertThat(billing.get("locations").asInt()).isEqualTo(1);
    assertThat(billing.get("maxPeople").asInt()).isEqualTo(2);
    assertThat(billing.get("maxLocations").asInt()).isEqualTo(1);
    assertThat(billing.get("currency").asText()).isEqualTo("PEN");
    var plans = billing.get("plans");
    assertThat(plans).hasSize(3);
    assertThat(plans.get(0).get("plan").asText()).isEqualTo("FREE");
    assertThat(plans.get(1).get("plan").asText()).isEqualTo("BASIC");
    assertThat(plans.get(1).get("name").asText()).isEqualTo("Básico");
    assertThat(plans.get(1).get("monthlyPrice").asInt()).isEqualTo(45);
    assertThat(plans.get(1).get("yearlyPrice").asInt()).isEqualTo(450);
    assertThat(plans.get(2).get("plan").asText()).isEqualTo("COMPLETE");
    assertThat(plans.get(2).get("monthlyPrice").asInt()).isEqualTo(99);
    assertThat(plans.get(2).get("yearlyPrice").asInt()).isEqualTo(990);
    assertThat(plans.get(2).get("maxPeople").isNull()).isTrue();
  }

  @Test
  @DisplayName("quien no tiene acceso a la iglesia recibe 403 en GET billing")
  void someoneWithoutAccessToTheChurchGets403() {
    assertThat(
            send(stranger, HttpMethod.GET, "/organizations/" + church + "/billing", null).status())
        .isEqualTo(403);
  }

  @Test
  @DisplayName("con la bandera apagada no se limita nada y GET billing responde 404")
  void withTheFlagOffNothingIsLimitedAndBillingIsNotFound() {
    flag(false);

    createPerson("Beto");
    createPerson("Carla");
    assertThat(
            send(
                    owner,
                    HttpMethod.POST,
                    "/organizations/locations",
                    "{\"name\":\"Sede Norte\",\"parentId\":\"%s\"}".formatted(church))
                .status())
        .isEqualTo(201);
    assertThat(send(owner, HttpMethod.GET, "/organizations/" + church + "/billing", null).status())
        .isEqualTo(404);
  }

  // --- helpers

  String person(String firstName) {
    return person(firstName, location);
  }

  String person(String firstName, String organizationId) {
    return "{\"firstName\":\"%s\",\"lastName\":\"Prueba\",\"organizationId\":\"%s\"}"
        .formatted(firstName, organizationId);
  }

  String createPerson(String firstName) {
    return createPerson(owner, firstName, location);
  }

  String createPerson(String subject, String firstName, String organizationId) {
    var response = send(subject, HttpMethod.POST, "/people", person(firstName, organizationId));
    assertThat(response.status()).isEqualTo(201);
    return response.body().replace("\"", "");
  }

  /** A church of its own, free like the one of these tests; returns its id. */
  String createChurchWithoutTrial(String subject) {
    var created = createChurch(subject);
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", created);
    return created;
  }

  String createChurch(String subject) {
    var response =
        send(
            subject,
            HttpMethod.POST,
            "/organizations",
            """
            {"name":"Iglesia","location":{"name":"Sede"},
             "positions":[{"name":"Pastor","roleIds":["%s"]}],
             "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
            """
                .formatted(PredefinedRoles.ADMIN.value()));
    return read(response.body()).get("id").asText();
  }

  String locationOf(String subject, String churchId) {
    return read(send(subject, HttpMethod.GET, "/organizations/" + churchId + "/childs", null)
            .body())
        .get(0)
        .get("id")
        .asText();
  }

  void remove(String personId, String organizationId) {
    var path = "/people/%s?organizationId=%s".formatted(personId, organizationId);
    assertThat(send(owner, HttpMethod.DELETE, path, null).status()).isEqualTo(204);
  }

  String createGroup(String name) {
    var response =
        send(
            owner,
            HttpMethod.POST,
            "/organizations/locations/childs",
            "{\"name\":\"%s\",\"type\":\"GROUP\",\"parentId\":\"%s\"}".formatted(name, location));
    assertThat(response.status()).isEqualTo(201);
    return response.json().get("id").asText();
  }

  Reply restore(String personId) {
    return restore(personId, location);
  }

  Reply restore(String personId, String organizationId) {
    var path = "/people/%s/restore?organizationId=%s".formatted(personId, organizationId);
    return send(owner, HttpMethod.POST, path, null);
  }

  int peopleUsed() {
    return read(send(owner, HttpMethod.GET, "/organizations/" + church + "/billing", null).body())
        .get("people")
        .asInt();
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
