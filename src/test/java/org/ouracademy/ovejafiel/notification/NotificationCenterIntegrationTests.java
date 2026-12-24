package org.ouracademy.ovejafiel.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The notification center end to end: who gets the notice, reading it and how long it lasts. */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({
  TestSecurityConfig.class,
  TestEmailConfig.class,
  NotificationCenterIntegrationTests.Doubles.class
})
// Its doubles make a context no other class shares: closing it frees its database connections,
// which would otherwise add up past the limit of Postgres for the rest of the suite.
@DirtiesContext
@Story(value = "Notificaciones › Centro de avisos", issue = 249)
class NotificationCenterIntegrationTests {

  /** The flag is turned on or off per test, and the date moves only when a test moves it. */
  @TestConfiguration
  static class Doubles {
    @Bean
    @Primary
    InMemoryFeatureFlags inMemoryFeatureFlags() {
      return new InMemoryFeatureFlags();
    }

    @Bean
    @Primary
    MovableClock movableClock() {
      return new MovableClock();
    }
  }

  static class MovableClock extends Clock {
    private Duration ahead = Duration.ZERO;

    void advanceDays(int days) {
      ahead = ahead.plusDays(days);
    }

    void reset() {
      ahead = Duration.ZERO;
    }

    @Override
    public Instant instant() {
      return Instant.now().plus(ahead);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return Clock.offset(Clock.system(zone), ahead);
    }
  }

  static final ObjectMapper JSON = new ObjectMapper();
  static final Pattern LINK = Pattern.compile("/invitacion/([A-Za-z0-9_-]+)");

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired SentEmails sentEmails;
  @Autowired InMemoryFeatureFlags flags;
  @Autowired MovableClock clock;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;
  String alice;
  String bob;
  String carol;
  String churchId;
  String location;

  @BeforeEach
  void setUp() {
    flag(true);
    clock.reset();
    sentEmails.reset();
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    alice = signUp("alice");
    bob = signUp("bob");
    carol = signUp("carol");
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
    location =
        read(body(alice, HttpMethod.GET, "/organizations/" + churchId + "/childs", null))
            .get(0)
            .get("id")
            .asText();
  }

  @Test
  @DisplayName("al aceptarse una invitación, solo quien la envió ve un aviso sin leer")
  void theInviterGetsAnUnreadNoticeAndNobodyElseDoes() {
    var personId = inviteAndAccept(bob, "Beto", "Pérez");

    var mine = list(alice);
    assertThat(mine.get("content").size()).isEqualTo(1);
    var notice = mine.get("content").get(0);
    assertThat(notice.get("title").asText()).isEqualTo("Invitación aceptada");
    assertThat(notice.get("text").asText()).isEqualTo("Beto Pérez aceptó tu invitación a Sede");
    assertThat(notice.get("read").asBoolean()).isFalse();
    assertThat(notice.get("createdAt").asText()).endsWith("Z");
    assertThat(notice.get("target").get("screen").asText()).isEqualTo("PERSON");
    assertThat(notice.get("target").get("organizationId").asText()).isEqualTo(location);
    assertThat(notice.get("target").get("personId").asText()).isEqualTo(personId);
    assertThat(unread(alice)).isEqualTo(1);
    assertThat(list(bob).get("content")).isEmpty();
    assertThat(list(carol).get("content")).isEmpty();
    assertThat(unread(bob)).isZero();
  }

  @Test
  @DisplayName("leer un aviso baja el contador en uno y leer todos lo deja en cero")
  void readingLowersTheCounter() {
    inviteAndAccept(bob, "Beto", "Pérez");
    inviteAndAccept(carol, "Carla", "Ruiz");
    var newest = list(alice).get("content").get(0);
    assertThat(newest.get("text").asText()).startsWith("Carla Ruiz");
    var path = "/me/notifications/" + newest.get("id").asText() + "/read";

    assertThat(status(alice, HttpMethod.POST, path)).isEqualTo(204);
    assertThat(unread(alice)).isEqualTo(1);
    // Marking it again changes nothing.
    assertThat(status(alice, HttpMethod.POST, path)).isEqualTo(204);
    assertThat(unread(alice)).isEqualTo(1);
    assertThat(list(alice).get("content").get(0).get("read").asBoolean()).isTrue();

    assertThat(status(alice, HttpMethod.POST, "/me/notifications/read-all")).isEqualTo(204);
    assertThat(unread(alice)).isZero();
  }

  @Test
  @DisplayName("nadie marca como leído el aviso de otro: responde que no existe")
  void nobodyReadsTheNoticeOfSomeoneElse() {
    inviteAndAccept(bob, "Beto", "Pérez");
    var id = list(alice).get("content").get(0).get("id").asText();

    assertThat(status(carol, HttpMethod.POST, "/me/notifications/" + id + "/read")).isEqualTo(404);
    assertThat(status(carol, HttpMethod.POST, "/me/notifications/read-all")).isEqualTo(204);

    assertThat(unread(alice)).isEqualTo(1);
  }

  @Test
  @DisplayName("un aviso de más de 90 días no se lista y el barrido diario lo borra")
  void noticesOlderThan90DaysAreHiddenAndSweptAway() {
    inviteAndAccept(bob, "Beto", "Pérez");
    var old = list(alice).get("content").get(0).get("id").asText();
    clock.advanceDays(2);
    inviteAndAccept(carol, "Carla", "Ruiz");
    clock.advanceDays(89);

    // The first one is 91 days old now, the second one 89.
    var listed = list(alice).get("content");
    assertThat(listed.size()).isEqualTo(1);
    assertThat(listed.get(0).get("text").asText()).startsWith("Carla Ruiz");
    assertThat(unread(alice)).isEqualTo(1);
    assertThat(status(alice, HttpMethod.POST, "/me/notifications/" + old + "/read")).isEqualTo(404);
    assertThat(storedFor(alice)).isEqualTo(2);

    client
        .post()
        .uri("/internal/outbox/dispatch-pending")
        .headers(h -> h.setBearerAuth(TestSecurityConfig.schedulerToken(jwtEncoder)))
        .exchange()
        .expectStatus()
        .isOk();

    assertThat(storedFor(alice)).isEqualTo(1);
  }

  @Test
  @DisplayName("con la función apagada no hay avisos ni se pueden consultar")
  void withTheFlagOffThereAreNoNotices() {
    flag(false);

    inviteAndAccept(bob, "Beto", "Pérez");

    assertThat(storedFor(alice)).isZero();
    assertThat(status(alice, HttpMethod.GET, "/me/notifications")).isEqualTo(404);
    assertThat(status(alice, HttpMethod.GET, "/me/notifications/unread-count")).isEqualTo(404);
    assertThat(status(alice, HttpMethod.POST, "/me/notifications/read-all")).isEqualTo(404);
    assertThat(status(alice, HttpMethod.POST, "/me/notifications/" + UUID.randomUUID() + "/read"))
        .isEqualTo(404);
  }

  // --- helpers

  void flag(boolean on) {
    flags.set(FeatureFlagRegistry.NOTIFICATIONS.key(), on);
  }

  /** Alice invites {@code subject} to the location and they accept; returns their person id. */
  String inviteAndAccept(String subject, String firstName, String lastName) {
    body(
        alice,
        HttpMethod.POST,
        "/organizations/" + location + "/invitations",
        "{\"email\":\"%s\",\"firstName\":\"%s\",\"lastName\":\"%s\"}"
            .formatted(email(subject), firstName, lastName));
    var link = LINK.matcher(sentEmails.last().text());
    assertThat(link.find()).as("a link in the email").isTrue();
    return read(body(subject, HttpMethod.POST, "/invitations/" + link.group(1) + "/accept", null))
        .get("personId")
        .asText();
  }

  JsonNode list(String subject) {
    return read(body(subject, HttpMethod.GET, "/me/notifications", null));
  }

  long unread(String subject) {
    return read(body(subject, HttpMethod.GET, "/me/notifications/unread-count", null))
        .get("count")
        .asLong();
  }

  int storedFor(String subject) {
    return jdbc.queryForObject(
        "select count(*) from notification n join app_user u on u.id = n.recipient_id"
            + " where u.auth0_sub = ?",
        Integer.class,
        subject);
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(new SyncCurrentUserCommand(subject, email(subject), true));
    return subject;
  }

  static String email(String subject) {
    return subject.replace("auth0|", "") + "@example.org";
  }

  int status(String subject, HttpMethod method, String uri) {
    return request(subject, method, uri, null).returnResult(String.class).getStatus().value();
  }

  String body(String subject, HttpMethod method, String uri, String body) {
    return request(subject, method, uri, body)
        .expectStatus()
        .is2xxSuccessful()
        .expectBody(String.class)
        .returnResult()
        .getResponseBody();
  }

  RestTestClient.ResponseSpec request(String subject, HttpMethod method, String uri, String body) {
    var request =
        client
            .method(method)
            .uri(uri)
            .headers(h -> h.setBearerAuth(TestSecurityConfig.validToken(jwtEncoder, subject)));
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).body(body);
    }
    return request.exchange();
  }

  static JsonNode read(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
