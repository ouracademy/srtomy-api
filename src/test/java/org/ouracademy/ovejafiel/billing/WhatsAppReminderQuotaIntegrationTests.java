package org.ouracademy.ovejafiel.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder.ReserveWhatsappReminderCommand;
import org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder.ReserveWhatsappReminderCommandHandler;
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
import org.ouracademy.ovejafiel.whatsapp.WhatsAppFixtures;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The monthly quota of WhatsApp reminders over the real schema, with the clock of billing fixed by
 * the test. The church is new, so it is on the trial and has the limits of Complete, lowered here
 * so its quota is quick to reach; the real values are pinned in {@code
 * PlanCatalogIntegrationTests}. The events themselves are of the real tomorrow: the daily job picks
 * them with the real time.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, AiUsageIntegrationTests.Fixed.class})
@Story(value = "Iglesia › Plan y pagos", issue = 219)
class WhatsAppReminderQuotaIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();
  static final LocalDate DAY = LocalDate.of(2027, 3, 10);

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired ReserveWhatsappReminderCommandHandler reserveReminder;
  @Autowired TransactionTemplate transaction;
  @Autowired FeatureFlags featureFlags;
  @Autowired AiUsageIntegrationTests.MovableClock clock;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;
  String owner;
  String church;
  String group;
  Integer quotaBefore;
  final List<String> phones = new ArrayList<>();

  @BeforeEach
  void setUp() {
    quotaBefore =
        jdbc.queryForObject(
            "select whatsapp_reminders from billing_plan_template where code = 'COMPLETE'",
            Integer.class);
    // The job reminds every church of the database: leave only the sign-ups of this test.
    jdbc.update(
        "insert into whatsapp_reminder(registration_id, queued_at)"
            + " select id, now() from event_registration on conflict do nothing");
    quotaOfComplete(2);
    flag(true);
    clock.at(DAY, 12, 0);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    owner = "auth0|owner-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(owner, "owner@example.org", true));
  }

  @AfterEach
  void restoreQuota() {
    quotaOfComplete(quotaBefore);
  }

  @Test
  @DisplayName(
      "con la cuota del mes agotada, el recordatorio no se encola y la inscripción queda sin marcar como avisada")
  void pastTheQuotaNothingIsQueuedNorMarked() {
    churchWithSignUps(3);

    var run = remind();

    assertThat(run.get("queued").asInt()).isEqualTo(2);
    assertThat(run.get("outOfQuota").asInt()).isEqualTo(1);
    assertThat(messages()).isEqualTo(2);
    assertThat(marked()).isEqualTo(2);
    assertThat(used()).isEqualTo(2);
  }

  @Test
  @DisplayName("correr el trabajo otra vez no repite recordatorios ni gasta cuota")
  void aRetryOfTheJobSpendsNothing() {
    quotaOfComplete(5);
    churchWithSignUps(2);
    remind();

    var again = remind();

    assertThat(again.get("queued").asInt()).isZero();
    assertThat(again.get("outOfQuota").asInt()).isZero();
    assertThat(messages()).isEqualTo(2);
    assertThat(used()).isEqualTo(2);
  }

  @Test
  @DisplayName("en Gratis no sale ningún recordatorio por plantilla")
  void theFreePlanSendsNoReminder() {
    churchWithSignUps(2);
    clock.at(DAY.plusDays(16), 12, 0);

    var run = remind();

    assertThat(run.get("queued").asInt()).isZero();
    assertThat(run.get("outOfQuota").asInt()).isEqualTo(2);
    assertThat(messages()).isZero();
    assertThat(marked()).isZero();
    assertThat(used()).isZero();
    assertThat(billing().get("maxWhatsappReminders").asInt()).isZero();
  }

  @Test
  @DisplayName(
      "el contador empieza de cero cada mes, en hora de Lima: agotado el 31 de diciembre a las 23:59, el 1 de enero a las 00:00 sale otra vez")
  void aNewMonthInLimaStartsAtZero() {
    quotaOfComplete(1);
    clock.at(LocalDate.of(2026, 12, 25), 12, 0);
    churchWithSignUps(2);
    // Already January in UTC.
    clock.at(LocalDate.of(2026, 12, 31), 23, 59);
    assertThat(remind().get("queued").asInt()).isEqualTo(1);
    assertThat(remind().get("outOfQuota").asInt()).isEqualTo(1);

    clock.at(LocalDate.of(2027, 1, 1), 0, 0);

    assertThat(remind().get("queued").asInt()).isEqualTo(1);
    assertThat(messages()).isEqualTo(2);
    assertThat(billing().get("whatsappReminders").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName("GET billing muestra los recordatorios usados del mes, el tope y el de cada plan")
  void billingShowsTheRemindersOfTheMonth() {
    churchWithSignUps(1);
    remind();

    var billing = billing();

    assertThat(billing.get("whatsappReminders").asInt()).isEqualTo(1);
    assertThat(billing.get("maxWhatsappReminders").asInt()).isEqualTo(2);
    assertThat(billing.get("plans"))
        .extracting(plan -> plan.get("whatsappReminders").asInt())
        .containsExactly(0, 50, 2);
  }

  @Test
  @DisplayName(
      "si al acabar la prueba gratis ya se usaron más recordatorios que el tope, GET billing los muestra igual: 30 de 0")
  void billingShowsMoreRemindersUsedThanThePlanAllows() {
    quotaOfComplete(30);
    church = createChurch();
    transaction.executeWithoutResult(
        status ->
            reserveReminder.handle(
                new ReserveWhatsappReminderCommand(new PartyId(UUID.fromString(church)), 30)));
    clock.at(DAY.plusDays(16), 12, 0);

    var billing = billing();

    assertThat(billing.get("whatsappReminders").asInt()).isEqualTo(30);
    assertThat(billing.get("maxWhatsappReminders").asInt()).isZero();
  }

  @Test
  @DisplayName("si la transacción que encola falla, la cuota no se gasta")
  void aFailedTransactionSpendsNothing() {
    church = createChurch();

    transaction.executeWithoutResult(
        status -> {
          assertThat(reserve()).isTrue();
          status.setRollbackOnly();
        });

    assertThat(used()).isZero();
  }

  @RepeatedTest(5)
  @DisplayName("dos encolados a la vez en el último cupo: pasa exactamente uno")
  void atTheLastSlotOnlyOnePasses() throws Exception {
    church = createChurch();
    transaction.executeWithoutResult(status -> reserve());
    var pool = Executors.newFixedThreadPool(8);
    try {
      Callable<Boolean> one = () -> transaction.execute(status -> reserve());
      var reserved = 0;
      for (var future : pool.invokeAll(Collections.nCopies(8, one))) {
        reserved += future.get() ? 1 : 0;
      }
      assertThat(reserved).isEqualTo(1);
      assertThat(used()).isEqualTo(2);
    } finally {
      pool.shutdown();
    }
  }

  @Test
  @DisplayName(
      "con la bandera apagada los recordatorios salen como hoy, sin contar, y GET billing da 404")
  void withTheFlagOffNothingChanges() {
    churchWithSignUps(2);
    clock.at(DAY.plusDays(16), 12, 0);
    flag(false);

    var run = remind();

    assertThat(run.get("queued").asInt()).isEqualTo(2);
    assertThat(run.get("outOfQuota").asInt()).isZero();
    assertThat(messages()).isEqualTo(2);
    assertThat(used()).isZero();
    send(HttpMethod.GET, "/organizations/" + church + "/billing", null, 404);
  }

  // --- helpers

  boolean reserve() {
    return reserveReminder
            .handle(new ReserveWhatsappReminderCommand(new PartyId(UUID.fromString(church)), 1))
            .reserved()
        == 1;
  }

  void flag(boolean on) {
    ((InMemoryFeatureFlags) featureFlags).set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), on);
  }

  void quotaOfComplete(int reminders) {
    jdbc.update(
        "update billing_plan_template set whatsapp_reminders = ? where code = 'COMPLETE'",
        reminders);
  }

  String createChurch() {
    return send(
            HttpMethod.POST,
            "/organizations",
            """
            {"name":"Iglesia","location":{"name":"Sede"},
             "positions":[{"name":"Pastor","roleIds":["%s"]}],
             "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
            """
                .formatted(PredefinedRoles.ADMIN.value()),
            201)
        .get("id")
        .asText();
  }

  /**
   * A church with WhatsApp and an event of tomorrow with that many people signed up with a phone.
   */
  void churchWithSignUps(int people) {
    church = createChurch();
    WhatsAppFixtures.connect(jdbc, church);
    // The sign-ups are set up as without plans: with them, the public endpoints are rate limited
    // and the clock of the test never refills the bucket.
    flag(false);
    var location =
        send(HttpMethod.GET, "/organizations/" + church + "/childs", null, 200)
            .get(0)
            .get("id")
            .asText();
    group =
        send(
                HttpMethod.POST,
                "/organizations/locations/childs",
                "{\"name\":\"Jóvenes\",\"type\":\"GROUP\",\"parentId\":\"%s\"}".formatted(location),
                201)
            .get("id")
            .asText();
    var start = OffsetDateTime.now().plusHours(20);
    var event =
        send(
                HttpMethod.POST,
                "/events",
                ("{\"name\":\"Culto de jóvenes\",\"startTime\":\"%s\",\"endTime\":\"%s\","
                        + "\"address\":\"Av. Perú 123\",\"organizationId\":\"%s\","
                        + "\"isACourse\":false}")
                    .formatted(start, start.plusHours(2), group),
                201)
            .asText();
    var slug =
        send(HttpMethod.GET, "/events/" + event + "/sharing", null, 200).get("slug").asText();
    send(
        HttpMethod.PUT,
        "/events/" + event + "/sharing",
        "{\"generalAccess\":\"ANYONE_WITH_LINK\"}",
        200);
    send(
        HttpMethod.PUT,
        "/events/" + event + "/registration",
        "{\"requiresAccount\":false,"
            + "\"tickets\":[{\"name\":\"General\",\"priceCents\":0,\"quantity\":5}]}",
        200);
    var ticket =
        send(HttpMethod.GET, "/events/" + event + "/registration", null, 200)
            .get("tickets")
            .get(0)
            .get("id")
            .asText();
    for (var i = 0; i < people; i++) {
      var phone = "+519" + ThreadLocalRandom.current().nextLong(10_000_000L, 99_999_999L);
      phones.add(phone);
      send(
          HttpMethod.POST,
          "/public/events/" + slug + "/registrations",
          ("{\"ticketTypeId\":\"%s\",\"firstName\":\"Lucía\",\"lastName\":\"Prueba\","
                  + "\"email\":\"lucia-%s@example.org\",\"phoneNumber\":\"%s\"}")
              .formatted(ticket, UUID.randomUUID(), phone),
          201);
    }
    flag(true);
  }

  JsonNode remind() {
    var result =
        client
            .post()
            .uri("/internal/events/whatsapp-reminders")
            .headers(h -> h.setBearerAuth(TestSecurityConfig.schedulerToken(jwtEncoder)))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    return JSON.readTree(result.getResponseBody());
  }

  int messages() {
    return phones.stream()
        .mapToInt(
            phone ->
                jdbc.queryForObject(
                    "select count(*) from outbox_message where type = 'EVENT_REMINDER'"
                        + " and recipient = ?",
                    Integer.class,
                    phone))
        .sum();
  }

  int marked() {
    return jdbc.queryForObject(
        "select count(*) from whatsapp_reminder r"
            + " join event_registration e on e.id = r.registration_id"
            + " where e.phone_number = any(?)",
        Integer.class,
        (Object) phones.toArray(String[]::new));
  }

  /** Reminders counted for the church, over every month. */
  int used() {
    return jdbc.queryForObject(
        "select coalesce(sum(reminders), 0) from billing_reminder_usage"
            + " where organization_id = ?::uuid",
        Integer.class,
        church);
  }

  JsonNode billing() {
    return send(HttpMethod.GET, "/organizations/" + church + "/billing", null, 200);
  }

  JsonNode send(HttpMethod method, String uri, String body, int expected) {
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
    assertThat(result.getStatus().value()).as("%s %s", method, uri).isEqualTo(expected);
    return result.getResponseBody() == null ? null : JSON.readTree(result.getResponseBody());
  }
}
