package org.ouracademy.ovejafiel.organization;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.command.grant_role.GrantRoleCommand;
import org.ouracademy.ovejafiel.iam.command.grant_role.GrantRoleCommandHandler;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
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

/** A church with a single location, end to end: what the API says and what deleting there does. */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, InMemoryFlagsConfig.class})
@Story(value = "Iglesia › Una sola sede", issue = 267)
class SingleLocationIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired GrantRoleCommandHandler grantRoleCommandHandler;
  @Autowired InMemoryFeatureFlags flags;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;
  String alice;
  String bob;
  String churchId;
  String location;

  @BeforeEach
  void setUp() {
    flag(true);
    // Another class sharing this context may leave the plan limits on.
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), false);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    alice = signUp("alice");
    bob = signUp("bob");
    churchId =
        read(body(
                alice,
                HttpMethod.POST,
                "/organizations",
                """
                {"name":"Iglesia","location":{"name":"Sede"},
                 "positions":[{"name":"Pastor","roleIds":["%s"]}],
                 "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                """
                    .formatted(PredefinedRoles.ADMIN.value())))
            .get("id")
            .asText();
    location = json(alice, "/organizations/" + churchId + "/childs").get(0).get("id").asText();
  }

  @AfterEach
  void turnTheFlagOff() {
    flag(false);
  }

  @Test
  @DisplayName("la iglesia con una sede lo dice en su fila, y con dos dice dos")
  void theChurchRowCountsItsLocations() {
    assertThat(churchRow(alice).get("locationCount").asInt()).isEqualTo(1);

    createLocation("Sede Norte");

    assertThat(churchRow(alice).get("locationCount").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName("solo la fila de la iglesia lleva la cuenta de sedes")
  void onlyTheChurchRowCarriesTheCount() {
    var rows = json(alice, "/me/organizations");

    rows.forEach(
        row ->
            assertThat(row.has("locationCount"))
                .isEqualTo(row.get("type").asText().equals("CHURCH")));
  }

  @Test
  @DisplayName("quien ve solo una de dos sedes recibe igualmente dos")
  void whoSeesOneOfTwoLocationsStillGetsTwo() {
    var other = createLocation("Sede Norte");
    grant(bob, location);

    var rows = json(bob, "/me/organizations");

    var ids = new ArrayList<String>();
    rows.forEach(row -> ids.add(row.get("id").asText()));
    assertThat(ids).contains(churchId, location).doesNotContain(other);
    assertThat(churchRow(bob).get("locationCount").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName("borrar desde la única sede borra a la persona de toda la iglesia")
  void deletingFromTheSoleLocationDeletesFromTheWholeChurch() {
    var lucia = createPerson("Lucía", location);

    assertThat(status(alice, HttpMethod.DELETE, delete(lucia, location, false))).isEqualTo(204);

    assertThat(isDeleted(lucia)).isTrue();
    assertThat(openLinks(lucia)).isZero();
  }

  @Test
  @DisplayName("desde la única sede se borra también a quien cuelga solo de la iglesia")
  void theSoleLocationAlsoDeletesWhoHangsFromTheChurch() {
    var marta = createPerson("Marta", churchId);

    assertThat(status(alice, HttpMethod.DELETE, delete(marta, location, false))).isEqualTo(204);

    assertThat(isDeleted(marta)).isTrue();
    assertThat(openLinks(marta)).isZero();
  }

  @Test
  @DisplayName("con dos sedes, borrar desde una solo saca a la persona de esa sede")
  void deletingFromOneOfTwoLocationsOnlyRemovesFromThatOne() {
    var other = createLocation("Sede Norte");
    var lucia = createPerson("Lucía", location);
    assertThat(status(alice, HttpMethod.POST, restore(lucia, other))).isEqualTo(200);

    assertThat(status(alice, HttpMethod.DELETE, delete(lucia, location, false))).isEqualTo(204);

    assertThat(isDeleted(lucia)).isFalse();
    assertThat(openLinks(lucia)).isPositive();
  }

  @Test
  @DisplayName("quien tiene una cuenta pide confirmación también al borrarse desde la única sede")
  void aPersonWithAnAccountNeedsConfirmationFromTheSoleLocationToo() {
    var ana = personOfTheCreator();

    assertThat(status(alice, HttpMethod.DELETE, delete(ana, location, false))).isEqualTo(409);
    assertThat(isDeleted(ana)).isFalse();
    assertThat(linkedUsers(ana)).isEqualTo(1);

    assertThat(status(alice, HttpMethod.DELETE, delete(ana, location, true))).isEqualTo(204);
    assertThat(isDeleted(ana)).isTrue();
    assertThat(linkedUsers(ana)).isZero();
  }

  @Test
  @DisplayName("sin permiso de borrar en la iglesia no se borra de toda la iglesia desde la sede")
  void deletingFromTheSoleLocationNeedsThePermissionOnTheChurch() {
    var lucia = createPerson("Lucía", location);
    grant(bob, location);

    assertThat(json(bob, "/me/permissions?organizationId=" + location).toString())
        .contains("members.write")
        .doesNotContain("members.delete");
    assertThat(status(bob, HttpMethod.DELETE, delete(lucia, location, false))).isEqualTo(403);

    assertThat(isDeleted(lucia)).isFalse();
    assertThat(openLinks(lucia)).isPositive();
  }

  @Test
  @DisplayName("la última sede no se puede borrar")
  void theLastLocationCannotBeDeleted() {
    assertThat(status(alice, HttpMethod.DELETE, "/organizations/" + location)).isEqualTo(400);

    assertThat(churchRow(alice).get("locationCount").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName("con la función apagada no hay cuenta de sedes")
  void withTheFlagOffThereIsNoCount() {
    flag(false);

    json(alice, "/me/organizations").forEach(row -> assertThat(row.has("locationCount")).isFalse());
  }

  @Test
  @DisplayName("con la función apagada, borrar desde la única sede solo saca de la sede")
  void withTheFlagOffDeletingFromTheSoleLocationOnlyRemovesFromIt() {
    flag(false);
    var lucia = createPerson("Lucía", location);
    var marta = createPerson("Marta", churchId);

    assertThat(status(alice, HttpMethod.DELETE, delete(lucia, location, false))).isEqualTo(204);
    assertThat(status(alice, HttpMethod.DELETE, delete(marta, location, false))).isEqualTo(403);

    assertThat(isDeleted(lucia)).isFalse();
    assertThat(isDeleted(marta)).isFalse();
  }

  // --- helpers

  void flag(boolean on) {
    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), on);
  }

  static String delete(String personId, String organizationId, boolean confirm) {
    return "/people/%s?organizationId=%s&confirmUnlinkUser=%s"
        .formatted(personId, organizationId, confirm);
  }

  static String restore(String personId, String organizationId) {
    return "/people/%s/restore?organizationId=%s".formatted(personId, organizationId);
  }

  /** Makes {@code subject} an administrator of the node and of nothing above it. */
  void grant(String subject, String organizationId) {
    var user =
        syncCurrentUserCommandHandler
            .handle(new SyncCurrentUserCommand(subject, null, false))
            .user();
    grantRoleCommandHandler.handle(
        new GrantRoleCommand(
            user.id(), PredefinedRoles.ADMIN, new PartyId(UUID.fromString(organizationId)), null));
  }

  JsonNode churchRow(String subject) {
    var rows = new ArrayList<JsonNode>();
    json(subject, "/me/organizations").forEach(rows::add);
    return rows.stream()
        .filter(row -> row.get("id").asText().equals(churchId))
        .findFirst()
        .orElseThrow();
  }

  String createLocation(String name) {
    return read(body(
            alice,
            HttpMethod.POST,
            "/organizations/locations",
            "{\"name\":\"%s\",\"parentId\":\"%s\"}".formatted(name, churchId)))
        .get("id")
        .asText();
  }

  String createPerson(String firstName, String organizationId) {
    return read(body(
            alice,
            HttpMethod.POST,
            "/people",
            "{\"firstName\":\"%s\",\"lastName\":\"Prueba\",\"organizationId\":\"%s\"}"
                .formatted(firstName, organizationId)))
        .asText();
  }

  String personOfTheCreator() {
    return jdbc.queryForObject(
        "select person_id::text from user_person where church_id = ?::uuid",
        String.class,
        churchId);
  }

  boolean isDeleted(String personId) {
    return jdbc.queryForObject(
        "select deleted_time is not null from person where id = ?::uuid", Boolean.class, personId);
  }

  int openLinks(String personId) {
    return count(
        "select count(*) from accountability where child_id = ?::uuid and deleted_time is null",
        personId);
  }

  int linkedUsers(String personId) {
    return count("select count(*) from user_person where person_id = ?::uuid", personId);
  }

  private int count(String sql, String id) {
    return jdbc.queryForObject(sql, Integer.class, id);
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, name + "@example.org", true));
    return subject;
  }

  int status(String subject, HttpMethod method, String uri) {
    return client
        .method(method)
        .uri(uri)
        .headers(h -> h.setBearerAuth(token(subject)))
        .exchange()
        .returnResult(String.class)
        .getStatus()
        .value();
  }

  String body(String subject, HttpMethod method, String uri, String body) {
    return client
        .method(method)
        .uri(uri)
        .headers(h -> h.setBearerAuth(token(subject)))
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectStatus()
        .is2xxSuccessful()
        .expectBody(String.class)
        .returnResult()
        .getResponseBody();
  }

  JsonNode json(String subject, String uri) {
    return read(
        client
            .get()
            .uri(uri)
            .headers(h -> h.setBearerAuth(token(subject)))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody());
  }

  static JsonNode read(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  String token(String subject) {
    return TestSecurityConfig.validToken(jwtEncoder, subject);
  }
}
