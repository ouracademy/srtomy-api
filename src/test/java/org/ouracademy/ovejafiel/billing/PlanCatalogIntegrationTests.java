package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.ouracademy.ovejafiel.shared.flags.InMemoryFlagsConfig;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommand;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommandHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The plan templates as the migration writes them (the one place of every price and limit, ADR
 * 0013), the public catalog the landing reads, and the link of each church to its plan.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
// The same context as BillingIntegrationTests: one more context would hold more database
// connections.
@Import({TestSecurityConfig.class, InMemoryFlagsConfig.class})
@Story(value = "Iglesia › Plan y pagos", issue = 211)
class PlanCatalogIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired FeatureFlags featureFlags;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;

  @BeforeEach
  void setUp() {
    flag(true);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
  }

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  @Test
  @DisplayName(
      "cualquiera, sin sesión, ve los tres planes con sus precios y topes, del más barato al más caro")
  void anyoneWithoutASessionSeesTheThreePlans() {
    var result = client.get().uri("/public/plans").exchange().returnResult(String.class);

    assertThat(result.getStatus().value()).isEqualTo(200);
    assertThat(result.getResponseHeaders().getCacheControl()).contains("max-age=300", "public");
    var catalog = read(result.getResponseBody());
    assertThat(catalog.get("trialDays").asInt()).isEqualTo(15);
    assertThat(catalog.get("trialPlan").asText()).isEqualTo("COMPLETE");
    assertThat(catalog.get("plans")).hasSize(3);
  }

  @Test
  @DisplayName("el catálogo público dice los precios y topes de Gratis")
  void theCatalogSaysTheFreePlan() {
    var free = publicPlan(0);
    assertThat(free.get("plan").asText()).isEqualTo("FREE");
    assertThat(free.get("name").asText()).isEqualTo("Gratis");
    assertThat(free.get("currency").asText()).isEqualTo("PEN");
    assertThat(free.get("monthlyPrice").decimalValue()).isEqualByComparingTo("0");
    assertThat(free.get("yearlyPrice").isNull()).isTrue();
    assertThat(free.get("maxPeople").asInt()).isEqualTo(50);
    assertThat(free.get("maxLocations").asInt()).isEqualTo(1);
    assertThat(free.get("aiMessages").asInt()).isEqualTo(20);
    assertThat(free.get("whatsappReminders").isNull()).isTrue();
    assertThat(free.get("ownNumberMonthlyPrice").isNull()).isTrue();
    assertThat(free.get("features").valueStream().map(JsonNode::asText))
        .contains("Niveles de acceso propios");
  }

  @Test
  @DisplayName("el catálogo público dice los precios y topes de Básico")
  void theCatalogSaysTheBasicPlan() {
    var basic = publicPlan(1);
    assertThat(basic.get("name").asText()).isEqualTo("Básico");
    assertThat(basic.get("monthlyPrice").decimalValue()).isEqualByComparingTo("45");
    assertThat(basic.get("yearlyPrice").decimalValue()).isEqualByComparingTo("450");
    assertThat(basic.get("maxPeople").asInt()).isEqualTo(150);
    assertThat(basic.get("maxLocations").asInt()).isEqualTo(1);
    assertThat(basic.get("aiMessages").asInt()).isEqualTo(150);
    assertThat(basic.get("whatsappReminders").asInt()).isEqualTo(50);
    assertThat(basic.get("ownNumberMonthlyPrice").decimalValue()).isEqualByComparingTo("49");
    assertThat(basic.get("highlighted").asBoolean()).isFalse();
    assertThat(basic.get("features").valueStream().map(JsonNode::asText))
        .containsExactly("Exportar a Excel");
  }

  @Test
  @DisplayName("el catálogo público dice los precios y topes de Completo")
  void theCatalogSaysTheCompletePlan() {
    var complete = publicPlan(2);
    assertThat(complete.get("name").asText()).isEqualTo("Completo");
    assertThat(complete.get("monthlyPrice").decimalValue()).isEqualByComparingTo("99");
    assertThat(complete.get("yearlyPrice").decimalValue()).isEqualByComparingTo("990");
    assertThat(complete.get("maxPeople").isNull()).isTrue();
    assertThat(complete.get("maxLocations").isNull()).isTrue();
    assertThat(complete.get("aiMessages").asInt()).isEqualTo(800);
    assertThat(complete.get("whatsappReminders").asInt()).isEqualTo(400);
    assertThat(complete.get("highlighted").asBoolean()).isTrue();
    // The dollar cap of the assistant is internal: the catalog does not publish it.
    assertThat(complete.has("aiMaxCostUsd")).isFalse();
  }

  @Test
  @DisplayName("el tope de dólares del asistente por plan es el de la spec")
  void theDollarCapOfTheAssistantPerPlanIsTheSpecs() {
    assertThat(
            jdbc.queryForList(
                "select ai_max_cost_usd from billing_plan_template order by position",
                java.math.BigDecimal.class))
        .usingElementComparator(java.math.BigDecimal::compareTo)
        .containsExactly(
            new java.math.BigDecimal("1.00"),
            new java.math.BigDecimal("4.86"),
            new java.math.BigDecimal("10.69"));
  }

  @Test
  @DisplayName("con los planes apagados el catálogo igual responde: la landing siempre lo muestra")
  void withPlansOffTheCatalogStillAnswers() {
    flag(false);

    var result = client.get().uri("/public/plans").exchange().returnResult(String.class);

    assertThat(result.getStatus().value()).isEqualTo(200);
    assertThat(read(result.getResponseBody()).get("plans")).hasSize(3);
  }

  @Test
  @DisplayName(
      "una iglesia nueva queda enlazada al plan Gratis, y se puede contar cuántas hay en cada plan")
  void aNewChurchIsLinkedToTheFreePlanAndChurchesCanBeCountedPerPlan() {
    var before = churchesOn("FREE");

    var church = createChurch();

    assertThat(
            jdbc.queryForObject(
                """
                select t.code from billing_subscription s
                join billing_plan_template t on t.id = s.plan_template_id
                where s.organization_id = ?::uuid
                """,
                String.class,
                church))
        .isEqualTo("FREE");
    assertThat(churchesOn("FREE")).isEqualTo(before + 1);
  }

  JsonNode publicPlan(int position) {
    var body = client.get().uri("/public/plans").exchange().returnResult(String.class);
    return read(body.getResponseBody()).get("plans").get(position);
  }

  long churchesOn(String code) {
    return jdbc.queryForObject(
        """
        select count(*) from billing_subscription s
        join billing_plan_template t on t.id = s.plan_template_id
        where t.code = ?
        """,
        Long.class,
        code);
  }

  String createChurch() {
    var subject = "auth0|owner-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, "owner@example.org", true));
    var body =
        client
            .post()
            .uri("/organizations")
            .headers(h -> h.setBearerAuth(TestSecurityConfig.validToken(jwtEncoder, subject)))
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"name":"Iglesia","location":{"name":"Sede"},
                 "positions":[{"name":"Pastor","roleIds":["%s"]}],
                 "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                """
                    .formatted(PredefinedRoles.ADMIN.value()))
            .exchange()
            .returnResult(String.class)
            .getResponseBody();
    return read(body).get("id").asText();
  }

  static JsonNode read(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
