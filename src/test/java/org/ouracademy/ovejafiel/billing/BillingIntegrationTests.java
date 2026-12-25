package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
 * reach ({@link InMemoryPlanCatalog}); the real 50 is pinned in {@code
 * PlanCatalogIntegrationTests}.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, AiUsageIntegrationTests.Fixed.class})
@Story(value = "Iglesia › Plan y pagos", issue = 212)
class BillingIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired FeatureFlags featureFlags;
  @Autowired JdbcTemplate jdbc;
  @Autowired InMemoryPlanCatalog catalog;
  @Autowired TemplateReads templateReads;
  @Autowired AiUsageIntegrationTests.MovableClock clock;

  RestTestClient client;
  String owner;
  String stranger;
  String church;
  String location;

  @AfterEach
  void restoreFreePlan() {
    catalog.reset();
  }

  @BeforeEach
  void setUp() {
    catalog.maxPeople(Plan.FREE, 2);
    flag(true);
    clock.at(LocalDate.of(2027, 3, 10), 12, 0);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = signUp("owner");
    stranger = signUp("stranger");
    var created =
        read(
            send(
                    owner,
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
    // These tests are about the free plan: a church created before the 15-day trial existed has no
    // trial row and is free. The trial itself is in TrialIntegrationTests.
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", church);
    location =
        read(send(owner, HttpMethod.GET, "/organizations/" + church + "/childs", null).body())
            .get(0)
            .get("id")
            .asText();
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

  @ParameterizedTest(name = "con fila de suscripción: {0}")
  @ValueSource(booleans = {true, false})
  @DisplayName("el 402 de personas lee las plantillas de los planes una sola vez")
  void a402OnPeopleReadsThePlanTemplatesOnce(boolean withSubscription) {
    if (withSubscription) {
      // Free and past its trial, as a church is from day 16 on.
      jdbc.update(
          "insert into billing_subscription(organization_id, plan_template_id)"
              + " select ?::uuid, id from billing_plan_template where code = 'FREE'",
          church);
    }
    createPerson("Beto");
    templateReads.reset();

    assertThat(send(owner, HttpMethod.POST, "/people", person("Carla")).status()).isEqualTo(402);

    assertThat(templateReads.count()).isEqualTo(1);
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
    return "{\"firstName\":\"%s\",\"lastName\":\"Prueba\",\"organizationId\":\"%s\"}"
        .formatted(firstName, location);
  }

  String createPerson(String firstName) {
    var response = send(owner, HttpMethod.POST, "/people", person(firstName));
    assertThat(response.status()).isEqualTo(201);
    return response.body().replace("\"", "");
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
