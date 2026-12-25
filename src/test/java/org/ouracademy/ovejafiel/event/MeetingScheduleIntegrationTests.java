package org.ouracademy.ovejafiel.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The schedule of a node, built from its regular meetings, end to end over the real schema. Dated
 * meetings are in January 2097 (Saturday the 5th, Sunday the 6th), far enough to stay to come.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, InMemoryFlagsConfig.class})
@Story(value = "Eventos › Horario de reuniones", issue = 268)
class MeetingScheduleIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();
  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired InMemoryFeatureFlags flags;

  RestTestClient client;
  String alice;
  String churchId;
  String location;

  @BeforeEach
  void setUp() {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), false);
    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), false);
    flag(true);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    alice = signUp("alice");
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
  void turnTheFlagsOff() {
    flag(false);
    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), false);
  }

  // --- what can be marked

  @Test
  @DisplayName("un evento que se repite se marca como reunión regular")
  void aRecurringEventIsMarkedAsARegularMeeting() {
    var id = meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));

    assertThat(json(alice, "/events/" + id).get("regularMeeting").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("un evento de una sola vez, un curso o un congreso no se marcan")
  void aOneOffEventACourseOrAConferenceCannotBeMarked() {
    assertThat(create(event("Retiro", location, "2097-01-06", "09:00", "11:00", null, true, "")))
        .isEqualTo(400);
    assertThat(
            create(
                event(
                    "Curso",
                    location,
                    "2097-01-06",
                    "09:00",
                    "11:00",
                    weekly(""),
                    true,
                    ",\"isACourse\":true")))
        .isEqualTo(400);
    var congress =
        read(body(
                alice,
                HttpMethod.POST,
                "/events",
                event("Congreso", location, "2097-01-06", "09:00", "20:00", null, false, "")))
            .asText();
    assertThat(
            create(
                event(
                    "Plenaria",
                    location,
                    "2097-01-06",
                    "09:00",
                    "11:00",
                    null,
                    true,
                    ",\"parentEventId\":\"" + congress + "\"")))
        .isEqualTo(400);
  }

  // --- the schedule

  @Test
  @DisplayName("dos reuniones el domingo salen con su nombre, en orden de hora")
  void twoMeetingsOnSundayAreListedInOrderOfTime() {
    meeting("Culto de la noche", location, "2097-01-06", "19:00", "22:00", weekly(""));
    meeting("Culto matutino", location, "2097-01-06", "09:00", "11:00", weekly(""));

    var days = schedule(location).get("days");

    assertThat(days.size()).isEqualTo(1);
    assertThat(days.get(0).get("day").asText()).isEqualTo("Domingo");
    assertThat(describe(days.get(0).get("meetings")))
        .containsExactly("Culto matutino 09:00-11:00", "Culto de la noche 19:00-22:00");
  }

  @Test
  @DisplayName("las reuniones de varios días salen de lunes a domingo")
  void meetingsOnSeveralDaysGoFromMondayToSunday() {
    meeting("Oración", location, "2097-01-06", "07:00", "08:00", weekly(",\"daysOfWeek\":[0,2,4]"));
    meeting("Jóvenes", location, "2097-01-07", "19:00", "21:00", weekly(""));

    var days = schedule(location).get("days");

    assertThat(days.findValuesAsString("day"))
        .containsExactly("Lunes", "Martes", "Jueves", "Domingo");
  }

  @Test
  @DisplayName("una reunión cada dos semanas o mensual lleva su regla en palabras")
  void everyTwoWeeksOrMonthlyCarryTheirRule() {
    meeting("Discipulado", location, "2097-01-04", "19:00", "21:00", weekly(",\"interval\":2"));
    meeting(
        "Vigilia",
        location,
        "2097-01-05",
        "22:00",
        "23:00",
        "{\"frequency\":\"MONTHLY\",\"monthlyMode\":\"NTH_WEEKDAY\"}");
    meeting(
        "Ayuno",
        location,
        "2097-01-15",
        "06:00",
        "07:00",
        "{\"frequency\":\"MONTHLY\",\"monthlyMode\":\"DAY_OF_MONTH\"}");

    var schedule = schedule(location);

    assertThat(schedule.get("days").findValuesAsString("rule"))
        .containsExactly("Cada 2 semanas", "Primer sábado del mes");
    assertThat(schedule.get("others").findValuesAsString("name")).containsExactly("Ayuno");
    assertThat(schedule.get("others").get(0).get("rule").asText())
        .isEqualTo("El día 15 de cada mes");
  }

  @Test
  @DisplayName("una reunión terminada, eliminada o sin fechas por venir no sale")
  void anEndedOrDeletedMeetingIsNotReturned() {
    var now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MINUTES);
    meetingAt("Terminada", now.minusDays(30), count(2));
    meetingAt("Recién terminada", now.minusHours(3), count(1));
    meetingAt("En curso", now.minusHours(1), count(1));
    var deleted = meeting("Eliminada", location, "2097-01-06", "11:00", "12:00", weekly(""));
    var cancelled = meeting("Cancelada", location, "2097-01-06", "13:00", "14:00", count(2));
    meeting("Sigue", location, "2097-01-06", "15:00", "16:00", weekly(""));
    delete(deleted, "ALL_EVENTS");
    delete(occurrences(location, "Cancelada").get(1).get("id").asText(), "THIS_EVENT");
    assertThat(names(location)).containsExactlyInAnyOrder("En curso", "Cancelada", "Sigue");

    delete(cancelled, "THIS_EVENT");

    assertThat(names(location)).containsExactlyInAnyOrder("En curso", "Sigue");
  }

  @Test
  @DisplayName("las reuniones de otro nodo no salen")
  void meetingsOfAnotherNodeAreNotReturned() {
    var group = group("Jóvenes");
    meeting("De jóvenes", group, "2097-01-06", "09:00", "11:00", weekly(""));
    meeting("De la sede", location, "2097-01-06", "09:00", "11:00", weekly(""));

    assertThat(names(location)).containsExactly("De la sede");
    assertThat(names(group)).containsExactly("De jóvenes");
    assertThat(names(churchId)).isEmpty();
  }

  @Test
  @DisplayName(
      "las horas salen en la zona de la serie, y la que pasa medianoche en su día de inicio")
  void hoursAreGivenInTheZoneOfTheSeries() {
    body(
        alice,
        HttpMethod.POST,
        "/events",
        """
        {"name":"Vigilia","organizationId":"%s","startTime":"2097-01-05T23:00:00+01:00",
         "endTime":"2097-01-06T01:00:00+01:00","timeZone":"Europe/Madrid",
         "recurrence":{"frequency":"WEEKLY"},"regularMeeting":true}
        """
            .formatted(location));

    var day = schedule(location).get("days").get(0);

    assertThat(day.get("day").asText()).isEqualTo("Sábado");
    var meeting = day.get("meetings").get(0);
    assertThat(meeting.get("start").asText()).isEqualTo("23:00");
    assertThat(meeting.get("end").asText()).isEqualTo("01:00");
    assertThat(meeting.get("zone").asText()).isEqualTo("Europe/Madrid");
  }

  @Test
  @DisplayName("solo una reunión abierta a quien tenga el enlace lo lleva, el de la próxima fecha")
  void theLinkIsOnlyGivenWhenAnyoneWithTheLinkCanOpenIt() {
    var sixDaysAgo = OffsetDateTime.now(ZoneOffset.UTC).minusDays(6);
    var past = meetingAt("Culto", sixDaysAgo, weekly(""));
    var next =
        json(
                alice,
                "/events?organizationId=%s&start=%sT00:00:00&end=%sT23:59:59"
                    .formatted(
                        location,
                        sixDaysAgo.toLocalDate().plusDays(7),
                        sixDaysAgo.toLocalDate().plusDays(7)))
            .get(0)
            .get("id")
            .asText();

    share(past);
    assertThat(first(schedule(location)).get("slug").isNull()).isTrue();

    share(next);
    assertThat(first(schedule(location)).get("slug").asText())
        .isEqualTo(json(alice, "/events/" + next + "/sharing").get("slug").asText());
  }

  @Test
  @DisplayName("el horario de un nodo pide ver el nodo, y uno que no existe no se encuentra")
  void theScheduleNeedsAccessToTheNode() {
    var carol = signUp("carol");

    assertThat(status(carol, HttpMethod.GET, "/organizations/" + location + "/schedule"))
        .isEqualTo(403);
    assertThat(status(alice, HttpMethod.GET, "/organizations/" + UUID.randomUUID() + "/schedule"))
        .isEqualTo(404);
  }

  // --- the public page and the directory

  @Test
  @DisplayName("la página pública y el directorio dan el horario armado en vez del texto")
  void thePublicPageAndTheDirectoryReturnTheBuiltSchedule() {
    flag(false);
    setScheduleText("Domingos 9 am");
    flag(true);
    meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));

    var page = publicPage(location);
    var directory = directoryNode(location);
    var entry = json(alice, "/organizations/" + location + "/directory-entry").get("node");

    for (var node : List.of(page, directory, entry)) {
      assertThat(node.get("schedule").isNull()).isTrue();
      assertThat(describe(node.get("meetingSchedule").get("days").get(0).get("meetings")))
          .containsExactly("Culto 09:00-11:00");
    }
    assertThat(json(alice, "/organizations/" + location).get("schedule").isNull()).isTrue();
  }

  @Test
  @DisplayName("el texto del horario que se envía se ignora y el guardado no se borra")
  void theFreeTextIsIgnoredAndKept() {
    flag(false);
    setScheduleText("Domingos 9 am");
    flag(true);

    setScheduleText("Otro texto");
    setScheduleText(null);
    flag(false);

    assertThat(json(alice, "/organizations/" + location).get("schedule").asText())
        .isEqualTo("Domingos 9 am");
  }

  @Test
  @DisplayName("con la función apagada todo responde como antes")
  void withTheFlagOffEverythingIsAsBefore() {
    flag(false);
    setScheduleText("Domingos 9 am");
    assertThat(create(event("Retiro", location, "2097-01-06", "09:00", "11:00", null, true, "")))
        .isEqualTo(201);
    var id = meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));

    assertThat(json(alice, "/events/" + id).has("regularMeeting")).isFalse();
    assertThat(status(alice, HttpMethod.GET, "/organizations/" + location + "/schedule"))
        .isEqualTo(404);
    for (var node : List.of(publicPage(location), directoryNode(location))) {
      assertThat(node.get("schedule").asText()).isEqualTo("Domingos 9 am");
      assertThat(node.has("meetingSchedule")).isFalse();
    }

    flag(true); // what was sent while off was not stored
    assertThat(names(location)).isEmpty();
  }

  // --- editing

  @Test
  @DisplayName("la marca sobrevive a cada forma de editar una serie")
  void theMarkSurvivesEveryEditOfASeries() {
    var id = meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));

    edit(occurrences(location, "Culto").get(1), "Culto", "09:00", "THIS_EVENT", "", 200);
    assertThat(names(location)).containsExactly("Culto");

    // same day, another hour: edited in place
    edit(occurrences(location, "Culto").get(2), "Tarde", "16:00", "THIS_AND_THE_FOLLOWING_EVENTS");
    assertThat(names(location)).containsExactly("Culto", "Tarde");
    edit(occurrences(location, "Tarde").get(0), "Noche", "19:00", "ALL_EVENTS");
    assertThat(names(location)).containsExactly("Culto", "Noche");

    // another rule: the occurrences are regenerated into a new series
    edit(
        occurrences(location, "Noche").get(1),
        "Quincenal",
        "19:00",
        "THIS_AND_THE_FOLLOWING_EVENTS",
        ",\"recurrence\":" + weekly(",\"interval\":2"),
        200);
    assertThat(names(location)).containsExactly("Culto", "Noche", "Quincenal");
    edit(
        occurrences(location, "Quincenal").get(0),
        "Semanal",
        "19:00",
        "ALL_EVENTS",
        ",\"recurrence\":" + weekly(""),
        200);
    assertThat(names(location)).containsExactly("Culto", "Noche", "Semanal");
    assertThat(json(alice, "/events/" + id).get("regularMeeting").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("la marca se pone o se quita al editar la serie; al editar una sola fecha se ignora")
  void theMarkIsChangedForTheSeriesAndNotForOneDate() {
    meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));
    var first = occurrences(location, "Culto").get(1);

    edit(
        occurrences(location, "Culto").get(0),
        "Culto",
        "09:00",
        "THIS_EVENT",
        ",\"regularMeeting\":false",
        200);
    assertThat(names(location)).containsExactly("Culto");
    edit(first, "Culto", "09:00", "ALL_EVENTS", ",\"regularMeeting\":false", 200);
    assertThat(names(location)).isEmpty();
    edit(first, "Culto", "09:00", "ALL_EVENTS", "", 200);
    assertThat(names(location)).isEmpty();
    edit(first, "Culto", "09:00", "ALL_EVENTS", ",\"regularMeeting\":true", 200);
    assertThat(names(location)).containsExactly("Culto");
  }

  @Test
  @DisplayName("un evento suelto que pasa a repetirse puede marcarse; si no se repite, no")
  void aOneOffEventCanBeMarkedOnceItRepeats() {
    var id =
        read(body(
                alice,
                HttpMethod.POST,
                "/events",
                event("Culto", location, "2097-01-06", "09:00", "11:00", null, false, "")))
            .asText();
    var event = json(alice, "/events/" + id);

    edit(event, "Culto", "09:00", "THIS_EVENT", ",\"regularMeeting\":true", 400);
    edit(
        event,
        "Culto",
        "09:00",
        "THIS_EVENT",
        ",\"regularMeeting\":true,\"recurrence\":" + weekly(""),
        200);

    assertThat(names(location)).containsExactly("Culto");
  }

  @Test
  @DisplayName("guardar «este y los siguientes» no repite la reunión en el horario")
  void savingThisAndTheFollowingDoesNotListTheMeetingTwice() {
    meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));

    edit(occurrences(location, "Culto").get(2), "Culto", "09:00", "THIS_AND_THE_FOLLOWING_EVENTS");

    assertThat(describe(schedule(location).get("days").get(0).get("meetings")))
        .containsExactly("Culto 09:00-11:00");

    edit(
        occurrences(location, "Culto").get(3),
        "Culto",
        "09:00",
        "THIS_AND_THE_FOLLOWING_EVENTS",
        ",\"description\":\"Con niños\"",
        200);

    assertThat(names(location)).containsExactly("Culto");
  }

  @Test
  @DisplayName("al cambiar el día, la reunión sale en el día nuevo y la marca se mantiene")
  void changingTheDayMovesTheMeeting() {
    meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));
    var event = occurrences(location, "Culto").get(0);

    body(
        alice,
        HttpMethod.PUT,
        "/events/" + event.get("id").asText(),
        """
        {"name":"Culto","organizationId":"%s","startTime":"2097-01-07T09:00:00-05:00",
         "endTime":"2097-01-07T11:00:00-05:00","timeZone":"America/Lima","option":"ALL_EVENTS"}
        """
            .formatted(location));

    assertThat(schedule(location).get("days").findValuesAsString("day")).containsExactly("Lunes");
  }

  @Test
  @DisplayName("al cancelar la próxima fecha, el enlace pasa a la siguiente")
  void cancellingTheNextDateMovesTheLinkToTheFollowingOne() {
    meeting("Culto", location, "2097-01-06", "09:00", "11:00", weekly(""));
    var dates = occurrences(location, "Culto");
    var first = dates.get(0).get("id").asText();
    var second = dates.get(1).get("id").asText();
    share(first);
    share(second);
    assertThat(first(schedule(location)).get("slug").asText()).isEqualTo(slugOf(first));

    delete(first, "THIS_EVENT");

    assertThat(first(schedule(location)).get("slug").asText()).isEqualTo(slugOf(second));
  }

  @Test
  @DisplayName("quien solo edita el evento no puede ponerlo en el horario ni quitarlo")
  void anEditorOfTheEventOnlyCannotChangeTheMark() {
    var id =
        read(body(
                alice,
                HttpMethod.POST,
                "/events",
                event("Célula", location, "2097-01-06", "09:00", "11:00", weekly(""), false, "")))
            .asText();
    var bob = signUp("bob");
    body(
        alice,
        HttpMethod.POST,
        "/events/" + id + "/shares",
        "{\"email\":\"%s@example.org\",\"role\":\"EDITOR\"}".formatted(bob.replace("auth0|", "")));
    var event = json(alice, "/events/" + id);

    edit(bob, event, "Texto de Bob", "09:00", "ALL_EVENTS", ",\"regularMeeting\":true", 403);
    assertThat(names(location)).isEmpty();
    // without changing the mark, they go on editing the event
    edit(bob, event, "Célula", "09:00", "ALL_EVENTS", ",\"regularMeeting\":false", 200);

    edit(event, "Célula", "09:00", "ALL_EVENTS", ",\"regularMeeting\":true", 200);
    edit(bob, event, "Célula", "09:00", "ALL_EVENTS", ",\"regularMeeting\":false", 403);
    edit(bob, event, "Célula", "09:00", "ALL_EVENTS", ",\"regularMeeting\":true", 200);
    assertThat(names(location)).containsExactly("Célula");
  }

  @Test
  @DisplayName("las banderas del horario y de la sede única se combinan en sus cuatro casos")
  void theScheduleAndSingleLocationFlagsCombine() {
    flag(false);
    setScheduleText("Domingos 9 am");
    flag(true);
    meeting("De la iglesia", churchId, "2097-01-06", "09:00", "11:00", weekly(""));
    meeting("De la sede", location, "2097-01-06", "19:00", "21:00", weekly(""));

    for (var single : List.of(false, true)) {
      flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), single);
      flag(false);
      assertThat(publicPage(location).get("schedule").asText()).isEqualTo("Domingos 9 am");
      assertThat(publicPage(location).has("meetingSchedule")).isFalse();
      assertThat(status(alice, HttpMethod.GET, "/organizations/" + location + "/schedule"))
          .isEqualTo(404);

      flag(true);
      assertThat(publicPage(location).get("schedule").isNull()).isTrue();
      assertThat(names(location))
          .isEqualTo(single ? List.of("De la iglesia", "De la sede") : List.of("De la sede"));
    }
  }

  @Test
  @DisplayName("el «último domingo» sigue siendo el último al guardar desde una fecha sin cambios")
  void aLastWeekdayMeetingKeepsItsRuleAfterAnEditWithoutChanges() {
    var lastSunday = weekly("").replace("WEEKLY", "MONTHLY\",\"monthlyMode\":\"NTH_WEEKDAY");
    meeting("Culto", location, "2097-03-31", "09:00", "11:00", lastSunday);
    var april = occurrencesUntil("2097-07-01", location, "Culto").get(1);

    edit(april, "Culto", "09:00", "THIS_AND_THE_FOLLOWING_EVENTS");

    var sunday = schedule(location).get("days").get(0).get("meetings");
    assertThat(sunday.findValuesAsString("rule")).containsExactly("Último domingo del mes");
    assertThat(occurrencesUntil("2097-07-01", location, "Culto"))
        .extracting(e -> e.get("start").asText().substring(0, 10))
        .containsExactly("2097-03-31", "2097-04-28", "2097-05-26", "2097-06-30");
  }

  @Test
  @DisplayName("al cambiar de día una reunión del último domingo, la regla sale de la fecha nueva")
  void aLastWeekdayMeetingMovedToAnotherDayTakesTheRuleOfTheNewDate() {
    var lastSunday = weekly("").replace("WEEKLY", "MONTHLY\",\"monthlyMode\":\"NTH_WEEKDAY");
    meeting("Culto", location, "2097-03-31", "09:00", "11:00", lastSunday);
    var april = (ObjectNode) occurrencesUntil("2097-07-01", location, "Culto").get(1);
    april.put("start", "2097-04-09T14:00:00Z"); // the second Tuesday

    edit(april, "Culto", "09:00", "ALL_EVENTS");

    assertThat(schedule(location).get("days").findValuesAsString("rule"))
        .containsExactly("Segundo martes del mes");
  }

  // --- a church with a single location

  @Test
  @DisplayName("con una sola sede se juntan las reuniones de la sede y las de la iglesia")
  void aSingleLocationJoinsItsMeetingsAndTheOnesOfTheChurch() {
    meeting("De la iglesia", churchId, "2097-01-06", "09:00", "11:00", weekly(""));
    meeting("De la sede", location, "2097-01-06", "19:00", "21:00", weekly(""));
    assertThat(names(location)).containsExactly("De la sede"); // the single location flag is off

    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), true);

    assertThat(names(location)).containsExactly("De la iglesia", "De la sede");
    assertThat(names(churchId)).containsExactly("De la iglesia", "De la sede");
    assertThat(
            directoryNode(location).get("meetingSchedule").get("days").findValuesAsString("name"))
        .containsExactly("De la iglesia", "De la sede");

    body(
        alice,
        HttpMethod.POST,
        "/organizations/locations",
        "{\"name\":\"Sede Norte\",\"parentId\":\"%s\"}".formatted(churchId));
    assertThat(names(location)).containsExactly("De la sede");
    assertThat(names(churchId)).containsExactly("De la iglesia");
  }

  @Test
  @DisplayName("la página pública no muestra las reuniones de una sede o iglesia que no es pública")
  void thePublicPageDoesNotShowTheMeetingsOfANodeThatIsNotPublic() {
    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), true);
    meeting("De la iglesia", churchId, "2097-01-06", "09:00", "11:00", weekly(""));
    meeting("De la sede", location, "2097-01-06", "19:00", "21:00", weekly(""));
    assertThat(meetingNames(publicPage(churchId))).containsExactly("De la iglesia", "De la sede");

    setVisibility("/organizations/locations/" + location, ",\"parentId\":\"" + churchId + "\"");

    assertThat(meetingNames(publicPage(churchId))).containsExactly("De la iglesia");
    // signed in with access, the church is still its single location
    assertThat(names(churchId)).containsExactly("De la iglesia", "De la sede");
  }

  // --- helpers

  static List<String> meetingNames(JsonNode node) {
    return node.get("meetingSchedule").get("days").findValuesAsString("name");
  }

  void setVisibility(String uri, String more) {
    body(
        alice,
        HttpMethod.PUT,
        uri,
        "{\"name\":\"Sede\",\"memberVisibility\":\"LEADERS\"%s}".formatted(more));
  }

  String slugOf(String eventId) {
    return json(alice, "/events/" + eventId + "/sharing").get("slug").asText();
  }

  void flag(boolean on) {
    flags.set(FeatureFlagRegistry.MEETING_SCHEDULE.key(), on);
  }

  static String weekly(String more) {
    return "{\"frequency\":\"WEEKLY\"" + more + "}";
  }

  static String count(int times) {
    return weekly(",\"endType\":\"COUNT\",\"count\":" + times);
  }

  static String event(
      String name,
      String node,
      String day,
      String from,
      String to,
      String recurrence,
      boolean regular,
      String more) {
    return ("{\"name\":\"%s\",\"organizationId\":\"%s\",\"startTime\":\"%sT%s:00-05:00\","
            + "\"endTime\":\"%sT%s:00-05:00\",\"timeZone\":\"America/Lima\","
            + "\"regularMeeting\":%s%s%s}")
        .formatted(
            name,
            node,
            day,
            from,
            day,
            to,
            regular,
            recurrence == null ? "" : ",\"recurrence\":" + recurrence,
            more);
  }

  int create(String body) {
    return client
        .post()
        .uri("/events")
        .headers(h -> h.setBearerAuth(token(alice)))
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .returnResult(String.class)
        .getStatus()
        .value();
  }

  String meeting(String name, String node, String day, String from, String to, String recurrence) {
    return read(body(
            alice,
            HttpMethod.POST,
            "/events",
            event(name, node, day, from, to, recurrence, true, "")))
        .asText();
  }

  /** A marked meeting of two hours that starts at {@code start}. */
  String meetingAt(String name, OffsetDateTime start, String recurrence) {
    return read(body(
            alice,
            HttpMethod.POST,
            "/events",
            ("{\"name\":\"%s\",\"organizationId\":\"%s\",\"startTime\":\"%s\","
                    + "\"endTime\":\"%s\",\"regularMeeting\":true,\"recurrence\":%s}")
                .formatted(name, location, start, start.plusHours(2), recurrence)))
        .asText();
  }

  void share(String eventId) {
    body(
        alice,
        HttpMethod.PUT,
        "/events/" + eventId + "/sharing",
        "{\"generalAccess\":\"ANYONE_WITH_LINK\"}");
  }

  void edit(JsonNode event, String name, String from, String option) {
    edit(event, name, from, option, "", 200);
  }

  /** Saves {@code event} again, at {@code from} (Lima) on its own day, for two hours. */
  void edit(JsonNode event, String name, String from, String option, String more, int expected) {
    edit(alice, event, name, from, option, more, expected);
  }

  void edit(
      String subject,
      JsonNode event,
      String name,
      String from,
      String option,
      String more,
      int expected) {
    var start =
        OffsetDateTime.parse(event.get("start").asText().split("\\[")[0])
            .withOffsetSameInstant(ZoneOffset.ofHours(-5))
            .with(LocalTime.parse(from));
    var body =
        ("{\"name\":\"%s\",\"organizationId\":\"%s\",\"startTime\":\"%s\",\"endTime\":\"%s\","
                + "\"timeZone\":\"America/Lima\",\"option\":\"%s\"%s}")
            .formatted(name, location, start, start.plusHours(2), option, more);
    assertThat(
            client
                .put()
                .uri("/events/" + event.get("id").asText())
                .headers(h -> h.setBearerAuth(token(subject)))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value())
        .isEqualTo(expected);
  }

  void delete(String eventId, String option) {
    body(alice, HttpMethod.DELETE, "/events/" + eventId, "{\"option\":\"" + option + "\"}");
  }

  List<JsonNode> occurrences(String node, String name) {
    return occurrencesUntil("2097-04-01", node, name);
  }

  List<JsonNode> occurrencesUntil(String end, String node, String name) {
    var found = new ArrayList<JsonNode>();
    json(
            alice,
            "/events?organizationId=%s&start=2097-01-01T00:00:00&end=%sT00:00:00"
                .formatted(node, end))
        .forEach(found::add);
    return found.stream()
        .filter(e -> e.get("title").asText().equals(name))
        .sorted(Comparator.comparing(e -> Instant.parse(e.get("start").asText().split("\\[")[0])))
        .toList();
  }

  JsonNode schedule(String node) {
    return json(alice, "/organizations/" + node + "/schedule");
  }

  /** The names of the meetings on a weekday, in the order given. */
  List<String> names(String node) {
    return schedule(node).get("days").findValuesAsString("name");
  }

  static JsonNode first(JsonNode schedule) {
    return schedule.get("days").get(0).get("meetings").get(0);
  }

  static List<String> describe(JsonNode meetings) {
    var described = new ArrayList<String>();
    meetings.forEach(
        m ->
            described.add(
                "%s %s-%s"
                    .formatted(
                        m.get("name").asText(), m.get("start").asText(), m.get("end").asText())));
    return described;
  }

  String group(String name) {
    return read(body(
            alice,
            HttpMethod.POST,
            "/organizations/locations/childs",
            "{\"name\":\"%s\",\"type\":\"GROUP\",\"parentId\":\"%s\"}".formatted(name, location)))
        .get("id")
        .asText();
  }

  void setScheduleText(String text) {
    body(
        alice,
        HttpMethod.PUT,
        "/organizations/locations/" + location,
        "{\"name\":\"Sede\",\"parentId\":\"%s\",\"schedule\":%s}"
            .formatted(churchId, text == null ? "null" : "\"" + text + "\""));
  }

  JsonNode publicPage(String node) {
    var slug = json(alice, "/organizations/" + node).get("slug").asText();
    return read(
        client
            .get()
            .uri("/public/organizations/" + slug)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody());
  }

  JsonNode directoryNode(String node) {
    for (var row : json(alice, "/organizations/" + churchId + "/directory")) {
      if (row.get("id").asText().equals(node)) {
        return row;
      }
    }
    throw new AssertionError("Node not in the directory: " + node);
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(
        new SyncCurrentUserCommand(subject, subject.replace("auth0|", "") + "@example.org", true));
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
