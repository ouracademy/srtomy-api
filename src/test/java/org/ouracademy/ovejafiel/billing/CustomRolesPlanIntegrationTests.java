package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ouracademy.ovejafiel.billing.BillingIntegrationTests.read;

import java.util.List;
import java.util.UUID;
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

/**
 * The paid feature "custom access levels" from the outside, against the real schema and the plan
 * templates the migrations write.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, BillingIntegrationTests.Flags.class})
@Story(value = "Iglesia › Plan y pagos", issue = 216)
class CustomRolesPlanIntegrationTests {

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired FeatureFlags featureFlags;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;
  String owner;
  String church;

  @BeforeEach
  void setUp() {
    flag(true);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = "auth0|owner-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(owner, "owner@example.org", true));
    church =
        send(
                HttpMethod.POST,
                "/organizations",
                """
                {"name":"Iglesia","location":{"name":"Sede"},
                 "positions":[{"name":"Pastor","roleIds":["%s"]}],
                 "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                """
                    .formatted(PredefinedRoles.ADMIN.value()))
            .json()
            .get("id")
            .asText();
  }

  @Test
  @DisplayName(
      "en el plan Gratis, crear un nivel de acceso propio responde 402 y el nivel no se crea")
  void onTheFreePlanCreatingACustomRoleIs402AndNothingIsCreated() {
    endTrial();

    var refused = createRole("Tesorero");

    assertThat(refused.status()).isEqualTo(402);
    assertThat(refused.json().get("code").asText()).isEqualTo("feature.custom_roles");
    assertThat(refused.json().get("detail").asText())
        .isEqualTo(
            "El plan Gratis no incluye niveles de acceso propios. Pasa al plan Básico para"
                + " tenerlos.");
    assertThat(roleNames()).doesNotContain("Tesorero");
  }

  @Test
  @DisplayName("durante la prueba de 15 días se crea un nivel de acceso propio")
  void duringTheTrialACustomRoleIsCreated() {
    assertThat(createRole("Tesorero").status()).isEqualTo(201);
    assertThat(roleNames()).contains("Tesorero");
  }

  @Test
  @DisplayName("un nivel creado antes se sigue pudiendo editar y borrar en el plan Gratis")
  void aRoleCreatedBeforeCanStillBeEditedAndDeletedOnTheFreePlan() {
    var id = createRole("Tesorero").json().get("id").asText();
    endTrial();

    assertThat(send(HttpMethod.PUT, "/roles/" + id, role("Caja")).status()).isEqualTo(200);
    assertThat(roleNames()).contains("Caja");
    assertThat(send(HttpMethod.DELETE, "/roles/" + id, null).status()).isEqualTo(204);
  }

  @Test
  @DisplayName("el plan Gratis muestra las funciones de pago como no incluidas")
  void theFreePlanListsEveryFeatureAsNotIncluded() {
    endTrial();

    var billing = billing();

    assertThat(included(billing)).isEmpty();
    assertThat(billing.get("features")).hasSize(4);
    assertThat(billing.get("features").get(0).get("feature").asText()).isEqualTo("CUSTOM_ROLES");
    assertThat(billing.get("features").get(0).get("name").asText())
        .isEqualTo("Niveles de acceso propios");
  }

  @Test
  @DisplayName(
      "la prueba incluye las funciones de Completo, sin el número propio, y cada plan dice las suyas")
  void theTrialIncludesWhatCompleteDoesAndEachPlanListsItsOwn() {
    var billing = billing();

    assertThat(included(billing))
        .containsExactly("CUSTOM_ROLES", "EXCEL_EXPORT", "CHURCH_FEATURES");
    var plans = billing.get("plans");
    assertThat(plans.get(0).get("features")).isEmpty();
    assertThat(plans.get(1).get("features").valueStream().map(JsonNode::asText))
        .containsExactly("CUSTOM_ROLES", "EXCEL_EXPORT");
    assertThat(plans.get(2).get("features").valueStream().map(JsonNode::asText))
        .containsExactly("CUSTOM_ROLES", "EXCEL_EXPORT", "CHURCH_FEATURES");
  }

  @Test
  @DisplayName("con la bandera apagada se crea un nivel propio en cualquier plan, como antes")
  void withTheFlagOffACustomRoleIsCreatedOnAnyPlan() {
    endTrial();
    flag(false);

    assertThat(createRole("Tesorero").status()).isEqualTo(201);
    assertThat(send(HttpMethod.GET, "/organizations/" + church + "/billing", null).status())
        .isEqualTo(404);
  }

  // --- helpers

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  /** A church with no subscription row is on the free plan, with no trial. */
  void endTrial() {
    jdbc.update("delete from billing_subscription where organization_id = ?::uuid", church);
  }

  static String role(String name) {
    return "{\"name\":\"%s\",\"description\":\"d\",\"permissions\":[\"org.read\"]}".formatted(name);
  }

  Reply createRole(String name) {
    return send(HttpMethod.POST, "/organizations/" + church + "/roles", role(name));
  }

  List<String> roleNames() {
    return send(HttpMethod.GET, "/organizations/" + church + "/roles", null)
        .json()
        .valueStream()
        .map(node -> node.get("name").asText())
        .toList();
  }

  JsonNode billing() {
    return send(HttpMethod.GET, "/organizations/" + church + "/billing", null).json();
  }

  static List<String> included(JsonNode billing) {
    return billing
        .get("features")
        .valueStream()
        .filter(feature -> feature.get("included").asBoolean())
        .map(feature -> feature.get("feature").asText())
        .toList();
  }

  record Reply(int status, String body) {
    JsonNode json() {
      return read(body);
    }
  }

  Reply send(HttpMethod method, String uri, String body) {
    var request =
        client
            .method(method)
            .uri(uri)
            .headers(h -> h.setBearerAuth(TestSecurityConfig.validToken(jwtEncoder, owner)))
            .contentType(MediaType.APPLICATION_JSON);
    if (body != null) {
      request.body(body);
    }
    var result = request.exchange().returnResult(String.class);
    return new Reply(result.getStatus().value(), result.getResponseBody());
  }
}
