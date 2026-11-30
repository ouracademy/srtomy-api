package org.ouracademy.ovejafiel.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.notification.TestEmailConfig;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.user.command.link_user_to_person.LinkUserToPersonCommand;
import org.ouracademy.ovejafiel.user.command.link_user_to_person.LinkUserToPersonCommandHandler;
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

/**
 * Composite events over the real schema: a three-day mega event with sub-events, the registration
 * the sub-events inherit (or override), the ticket check-in in a sub-event and deleting it all.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestSecurityConfig.class, TestEmailConfig.class})
@Story(value = "Eventos › Eventos compuestos", issue = 125)
class CompositeEventsIntegrationTests {

  static final ObjectMapper JSON = new ObjectMapper();

  @LocalServerPort int port;
  @Autowired JwtEncoder jwtEncoder;
  @Autowired SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @Autowired LinkUserToPersonCommandHandler linkUserToPersonCommandHandler;
  @Autowired JdbcTemplate jdbc;

  RestTestClient client;
  String alice;
  String carol;
  String churchId;
  String location;
  String conference;
  String conferenceSlug;

  @BeforeEach
  void setUp() {
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port + "/v1").build();
    alice = signUp("alice");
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
    location = json(alice, "/organizations/" + churchId + "/childs").get(0).get("id").asText();
    conference =
        createEvent("Mega evento", "2030-01-05T00:00:00Z", "2030-01-07T23:00:00Z", null, null);
    // Sub-events copy who can open the mega event when they are created.
    body(alice, HttpMethod.PUT, "/events/" + conference + "/sharing", sharing("ANYONE_WITH_LINK"));
    conferenceSlug = json(alice, "/events/" + conference + "/sharing").get("slug").asText();
  }

  @Test
  @DisplayName("un evento compuesto lista sus sub-eventos y cada uno sabe de cuál es")
  void aMegaEventListsItsSubEventsAndEachOneKnowsItsContainer() {
    var workshop = subEvent("Taller", "INHERIT");
    // After the workshop: two sub-events that start together have no order of their own.
    var dinner =
        createEvent("Cena", "2030-01-06T19:00:00Z", "2030-01-06T21:00:00Z", conference, "OWN");

    var detail = json(alice, "/events/" + conference);
    assertThat(detail.get("children"))
        .extracting(child -> child.get("title").asText())
        .containsExactly("Taller", "Cena");
    assertThat(detail.get("parentEventId").isNull()).isTrue();
    var child = json(alice, "/events/" + workshop);
    assertThat(child.get("parentEventId").asText()).isEqualTo(conference);
    assertThat(child.get("parentTitle").asText()).isEqualTo("Mega evento");
    assertThat(child.get("registrationMode").asText()).isEqualTo("INHERIT");
    assertThat(json(alice, "/events/" + dinner).get("registrationMode").asText()).isEqualTo("OWN");

    // The calendar list says how big the program of each event is, without loading it.
    var listed =
        json(
            alice,
            "/events?organizationId="
                + churchId
                + "&start=2030-01-01T00:00:00&end=2030-02-01T00:00:00");
    var megaInList = find(listed, "Mega evento");
    assertThat(megaInList.get("programSize").asInt()).isEqualTo(2);
    assertThat(find(listed, "Taller").get("programSize").asInt()).isZero();
  }

  /*
   * Only that the rules of a sub-event are wired to the HTTP answer. Each rule is a unit test:
   * the dates, nesting and series in EventCompositeTests, repeating and a missing container in
   * CreateEventCommandHandlerImplTests, and the status of each exception in
   * GlobalExceptionHandlerTests (the testing skill).
   */
  @Test
  @DisplayName("un sub-evento fuera de las fechas del evento se rechaza")
  void aSubEventOutsideTheMegaEventIsRefused() {
    assertThat(
            createEventStatus("Fuera", "2030-01-08T10:00:00Z", "2030-01-08T11:00:00Z", conference))
        .isEqualTo(400);
  }

  @Test
  @DisplayName("el programa de la página compartida dice qué incluye el ticket del evento")
  void theProgramOfTheSharedPageSaysWhatTheMegaTicketIncludes() {
    subEvent("Taller", "INHERIT");
    // After the workshop: two sub-events that start together have no order of their own.
    createEvent("Cena", "2030-01-06T19:00:00Z", "2030-01-06T21:00:00Z", conference, "OWN");

    var page = publicPage(conferenceSlug);

    assertThat(page.get("program"))
        .extracting(
            item -> item.get("title").asText(), item -> item.get("includedInTicket").asBoolean())
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Taller", true),
            org.assertj.core.groups.Tuple.tuple("Cena", false));
    assertThat(page.toString()).doesNotContain("cancelCode");
  }

  @Test
  @DisplayName(
      "en un sub-evento que hereda o es abierto no hay inscripción propia; en uno con la suya, sí")
  void aSubEventThatInheritsOrIsOpenCannotBeSignedUpForButAnOwnOneCan() {
    var workshop = subEvent("Taller", "INHERIT");
    var open = subEvent("Culto", "OPEN");
    var dinner = subEvent("Cena", "OWN");
    var ticket = openRegistration(conference);
    var dinnerTicket = openRegistration(dinner);

    assertThat(registerStatus(slugOf(workshop), ticket)).isEqualTo(400);
    assertThat(registerStatus(slugOf(open), ticket)).isEqualTo(400);
    assertThat(registerStatus(slugOf(dinner), dinnerTicket)).isEqualTo(201);
    var inherited = publicPage(slugOf(workshop));
    assertThat(inherited.get("canRegister").asBoolean()).isFalse();
    assertThat(inherited.get("registration").get("tickets")).hasSize(1);
    assertThat(inherited.get("container").get("slug").asText()).isEqualTo(conferenceSlug);
    assertThat(publicPage(slugOf(open)).get("registration").isNull()).isTrue();
  }

  @Test
  @DisplayName(
      "el ticket del evento marca a la persona en el sub-evento sin tocar su inscripción al evento")
  void theMegaTicketChecksThePersonInTheSubEventAndLeavesTheMegaSignUpUntouched() {
    var workshop = subEvent("Taller", "INHERIT");
    var dinner = subEvent("Cena", "OWN");
    var ticket = openRegistration(conference);
    var personId = linkToAPerson(carol);
    var mine =
        read(
            body(
                carol,
                HttpMethod.POST,
                "/public/events/" + conferenceSlug + "/registrations",
                register(ticket, "carol@example.org")));
    var scan = "{\"ticketCode\":\"%s\"}".formatted(mine.get("ticketCode").asText());

    var first =
        read(body(alice, HttpMethod.POST, "/events/" + workshop + "/attendance/check-in", scan));
    assertThat(first.get("alreadyCheckedIn").asBoolean()).isFalse();
    var again =
        read(body(alice, HttpMethod.POST, "/events/" + workshop + "/attendance/check-in", scan));
    assertThat(again.get("alreadyCheckedIn").asBoolean()).isTrue();

    assertThat(json(alice, "/events/" + workshop + "/attendance").get("personIds"))
        .extracting(JsonNode::asText)
        .containsExactly(personId);
    // The person came in with the ticket and is marked in the list: counted once.
    var summary = json(alice, "/events/" + workshop + "/attendance/summary");
    assertThat(summary.get("people").asInt()).isEqualTo(1);
    assertThat(summary.get("ticketOnly").asInt()).isZero();
    assertThat(summary.get("total").asInt()).isEqualTo(1);
    // Nobody was marked in the mega event itself: it has no attendance at all (204).
    assertThat(status(alice, HttpMethod.GET, "/events/" + conference + "/attendance"))
        .isEqualTo(204);
    assertThat(
            json(alice, "/events/" + conference + "/registrations")
                .get(0)
                .get("checkedInAt")
                .isNull())
        .isTrue();
    // The dinner has its own registration: the mega ticket is not enough there.
    assertThat(status(alice, HttpMethod.POST, "/events/" + dinner + "/attendance/check-in", scan))
        .isEqualTo(400);
  }

  @Test
  @DisplayName(
      "el ticket del evento marca a alguien sin persona vinculada, y el sub-evento sabe a quién espera")
  void theMegaTicketChecksInSomeoneWithoutALinkedPersonAndTheSubEventKnowsWhoIsExpected() {
    // The database is shared between runs: names that cannot be mistaken for older ones.
    var run = UUID.randomUUID().toString().substring(0, 8);
    var workshopName = "Taller " + run;
    var otherName = "Charla " + run;
    var workshop = subEvent(workshopName, "INHERIT");
    var other = subEvent(otherName, "INHERIT");
    var ticket = openRegistration(conference);
    // Carol has an account but no person of the church linked to it.
    var mine =
        read(
            body(
                carol,
                HttpMethod.POST,
                "/public/events/" + conferenceSlug + "/registrations",
                register(ticket, "carol@example.org")));
    var scan = "{\"ticketCode\":\"%s\"}".formatted(mine.get("ticketCode").asText());

    var expected = json(alice, "/events/" + workshop + "/registrations");
    assertThat(expected).hasSize(1);
    assertThat(expected.get(0).get("checkedInAt").isNull()).isTrue();

    var first =
        read(body(alice, HttpMethod.POST, "/events/" + workshop + "/attendance/check-in", scan));
    assertThat(first.get("alreadyCheckedIn").asBoolean()).isFalse();
    var again =
        read(body(alice, HttpMethod.POST, "/events/" + workshop + "/attendance/check-in", scan));
    assertThat(again.get("alreadyCheckedIn").asBoolean()).isTrue();
    assertThat(again.get("checkedInAt").asText()).isEqualTo(first.get("checkedInAt").asText());

    // Nobody is marked in the list, but the ticket counts as one person.
    var summary = json(alice, "/events/" + workshop + "/attendance/summary");
    assertThat(summary.get("people").asInt()).isZero();
    assertThat(summary.get("ticketOnly").asInt()).isEqualTo(1);
    assertThat(summary.get("total").asInt()).isEqualTo(1);
    assertThat(json(alice, "/events/" + other + "/attendance/summary").get("total").asInt())
        .isZero();

    // In this sub-event they came in; in the other and in the mega event they did not.
    assertThat(
            json(alice, "/events/" + workshop + "/registrations")
                .get(0)
                .get("checkedInAt")
                .isNull())
        .isFalse();
    assertThat(
            json(alice, "/events/" + other + "/registrations").get(0).get("checkedInAt").isNull())
        .isTrue();
    assertThat(
            json(alice, "/events/" + conference + "/registrations")
                .get(0)
                .get("checkedInAt")
                .isNull())
        .isTrue();
    assertThat(find(json(carol, "/me/events"), workshopName).get("attended").asBoolean()).isTrue();
    assertThat(find(json(carol, "/me/events"), otherName).get("attended").asBoolean()).isFalse();

    // The usher can take the mark back by hand, and mark it again.
    var registrationId = expected.get(0).get("id").asText();
    var path = "/events/" + workshop + "/registrations/" + registrationId + "/check-in";
    body(alice, HttpMethod.PUT, path, "{\"checkedIn\":false}");
    assertThat(
            json(alice, "/events/" + workshop + "/registrations")
                .get(0)
                .get("checkedInAt")
                .isNull())
        .isTrue();
    body(alice, HttpMethod.PUT, path, "{\"checkedIn\":true}");
    assertThat(find(json(carol, "/me/events"), workshopName).get("attended").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("cambiar el acceso del evento llega a su programa solo si se pide")
  void changingTheAccessOfTheMegaEventReachesItsProgramOnlyWhenAskedTo() {
    var workshop = subEvent("Taller", "INHERIT");
    var access =
        (java.util.function.Function<String, String>)
            id -> json(alice, "/events/" + id + "/sharing").get("generalAccess").asText();
    assertThat(access.apply(workshop)).isEqualTo("ANYONE_WITH_LINK");

    body(alice, HttpMethod.PUT, "/events/" + conference + "/sharing", sharing("CHURCH"));
    assertThat(access.apply(conference)).isEqualTo("CHURCH");
    assertThat(access.apply(workshop)).isEqualTo("ANYONE_WITH_LINK");

    body(
        alice,
        HttpMethod.PUT,
        "/events/" + conference + "/sharing",
        "{\"generalAccess\":\"CHURCH\",\"applyToProgram\":true}");
    assertThat(access.apply(workshop)).isEqualTo("CHURCH");
  }

  @Test
  @DisplayName("un sub-evento dice a qué curso o sala pertenece, y editarlo lo cambia")
  void aSubEventSaysWhichCourseOrRoomItBelongsToAndEditingChangesIt() {
    var clase =
        read(body(
                alice,
                HttpMethod.POST,
                "/events",
                eventJson("Clase 1", "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", conference)
                    .replace("}", ",\"track\":\"  Curso de liderazgo \"}")))
            .asText();

    assertThat(json(alice, "/events/" + clase).get("track").asText())
        .isEqualTo("Curso de liderazgo");
    assertThat(json(alice, "/events/" + conference).get("children").get(0).get("track").asText())
        .isEqualTo("Curso de liderazgo");
    assertThat(publicPage(conferenceSlug).get("program").get(0).get("track").asText())
        .isEqualTo("Curso de liderazgo");

    body(
        alice,
        HttpMethod.PUT,
        "/events/" + clase,
        editJson(
            "Clase 1", "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", ",\"track\":\"Sala 2\""));
    assertThat(json(alice, "/events/" + clase).get("track").asText()).isEqualTo("Sala 2");
    // Clearing it leaves the sub-event without one.
    body(
        alice,
        HttpMethod.PUT,
        "/events/" + clase,
        editJson("Clase 1", "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", ",\"track\":\" \""));
    assertThat(json(alice, "/events/" + clase).get("track").isNull()).isTrue();
  }

  @Test
  @DisplayName("un ticket que da acceso a algunos sub-eventos deja entrar solo a esos")
  void aTicketThatGivesAccessToSomeSubEventsLetsInOnlyThose() {
    var friday = subEvent("Viernes", "INHERIT");
    var saturday =
        createEvent(
            "Sabado", "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", conference, "INHERIT");
    var setup =
        read(
            body(
                alice,
                HttpMethod.PUT,
                "/events/" + conference + "/registration",
                "{\"requiresAccount\":false,\"tickets\":["
                    + "{\"name\":\"Pase completo\",\"priceCents\":0,\"currency\":\"PEN\"},"
                    + "{\"name\":\"Pase sabado\",\"priceCents\":0,\"currency\":\"PEN\","
                    + "\"subEventIds\":[\""
                    + saturday
                    + "\"]}]}"));
    var tickets = setup.get("tickets");
    var full = tickets.get(0).get("id").asText();
    var partial = tickets.get(1).get("id").asText();
    assertThat(tickets.get(0).get("subEventIds")).isEmpty();
    assertThat(tickets.get(1).get("subEventIds").get(0).asText()).isEqualTo(saturday);

    var fullTicket =
        read(
            body(
                carol,
                HttpMethod.POST,
                "/public/events/" + conferenceSlug + "/registrations",
                register(full, "completo-" + UUID.randomUUID() + "@example.org")));
    var partialTicket =
        read(
            body(
                carol,
                HttpMethod.POST,
                "/public/events/" + conferenceSlug + "/registrations",
                register(partial, "sabado-" + UUID.randomUUID() + "@example.org")));
    var scanFull = "{\"ticketCode\":\"%s\"}".formatted(fullTicket.get("ticketCode").asText());
    var scanPartial = "{\"ticketCode\":\"%s\"}".formatted(partialTicket.get("ticketCode").asText());

    // The partial ticket opens Saturday but not Friday; the full one opens both.
    assertThat(
            status(
                alice,
                HttpMethod.POST,
                "/events/" + saturday + "/attendance/check-in",
                scanPartial))
        .isEqualTo(200);
    assertThat(
            status(
                alice, HttpMethod.POST, "/events/" + friday + "/attendance/check-in", scanPartial))
        .isEqualTo(400);
    assertThat(
            status(alice, HttpMethod.POST, "/events/" + friday + "/attendance/check-in", scanFull))
        .isEqualTo(200);
    // Only the tickets that give access are expected in each sub-event.
    assertThat(json(alice, "/events/" + friday + "/registrations")).hasSize(1);
    assertThat(json(alice, "/events/" + saturday + "/registrations")).hasSize(2);
    // A ticket cannot point at an event outside the program.
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                "/events/" + conference + "/registration",
                "{\"requiresAccount\":false,\"tickets\":["
                    + "{\"id\":\"%s\",\"name\":\"Pase completo\",\"priceCents\":0,".formatted(full)
                    + "\"subEventIds\":[\""
                    + conference
                    + "\"]}]}"))
        .isEqualTo(400);
  }

  @Test
  @DisplayName("un sub-evento extra puede pedir primero un lugar en el evento")
  void anExtraSubEventCanAskForAPlaceInTheMegaEventFirst() {
    var extra =
        read(body(
                alice,
                HttpMethod.POST,
                "/events",
                eventJson(
                        "Taller extra", "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", conference)
                    .replace(
                        "}",
                        ",\"registrationMode\":\"OWN\",\"requiresContainerRegistration\":true}")))
            .asText();
    assertThat(json(alice, "/events/" + extra).get("requiresContainerRegistration").asBoolean())
        .isTrue();
    var extraTicket = openRegistration(extra);
    var megaTicket = openRegistration(conference);
    var email = "lucia-" + UUID.randomUUID() + "@example.org";

    // Without a place in the mega event there is no place in the extra one.
    assertThat(
            status(
                carol,
                HttpMethod.POST,
                "/public/events/" + slugOf(extra) + "/registrations",
                register(extraTicket, email)))
        .isEqualTo(400);

    // With it, there is.
    body(
        carol,
        HttpMethod.POST,
        "/public/events/" + conferenceSlug + "/registrations",
        register(megaTicket, email));
    assertThat(
            status(
                carol,
                HttpMethod.POST,
                "/public/events/" + slugOf(extra) + "/registrations",
                register(extraTicket, email)))
        .isEqualTo(201);

    // The organizer can stop asking for it.
    body(
        alice,
        HttpMethod.PUT,
        "/events/" + extra,
        editJson(
            "Taller extra",
            "2030-01-06T10:00:00Z",
            "2030-01-06T12:00:00Z",
            ",\"requiresContainerRegistration\":false"));
    assertThat(json(alice, "/events/" + extra).get("requiresContainerRegistration").asBoolean())
        .isFalse();
    assertThat(
            status(
                carol,
                HttpMethod.POST,
                "/public/events/" + slugOf(extra) + "/registrations",
                register(extraTicket, "otra-" + UUID.randomUUID() + "@example.org")))
        .isEqualTo(201);
  }

  @Test
  @DisplayName(
      "los avisos de un evento salen en su página pública para quien la abra, con o sin cuenta")
  void theNoticesOfAnEventShowOnItsPublicPageForWhoeverOpensItWithOrWithoutAnAccount() {
    var workshop = subEvent("Taller", "INHERIT");
    var slug = slugOf(workshop);

    // The organizers write an announcement.
    body(
        alice,
        HttpMethod.POST,
        "/events/" + workshop + "/notices",
        "{\"message\":\"  Traer Biblia \"}");
    // Changing the place and the hour is written by the system.
    body(
        alice,
        HttpMethod.PUT,
        "/events/" + workshop,
        editJson(
                "Taller",
                "2030-01-06T11:00:00Z",
                "2030-01-06T13:00:00Z",
                ",\"address\":\"Salón 3\"")
            .replace("\"isACourse\":false", "\"isACourse\":false"));

    // Anyone with the link sees them, newest first, without signing in.
    var page = publicPage(slug);
    var notices = page.get("notices");
    assertThat(notices).hasSize(2);
    assertThat(notices.get(0).get("kind").asText()).isEqualTo("CHANGED");
    assertThat(notices.get(0).get("message").asText()).contains("Nuevo lugar: Salón 3");
    assertThat(notices.get(1).get("kind").asText()).isEqualTo("ANNOUNCEMENT");
    assertThat(notices.get(1).get("message").asText()).isEqualTo("Traer Biblia");
    // The organizers read them on their screen too; an empty announcement is refused.
    assertThat(json(alice, "/events/" + workshop + "/notices")).hasSize(2);
    assertThat(
            status(
                alice, HttpMethod.POST, "/events/" + workshop + "/notices", "{\"message\":\" \"}"))
        .isEqualTo(400);
    // Another event has its own.
    assertThat(publicPage(conferenceSlug).get("notices")).isEmpty();

    // Deleting the sub-event leaves a notice on the program of the mega event.
    status(alice, HttpMethod.DELETE, "/events/" + workshop, "{\"option\":\"THIS_EVENT\"}");
    assertThat(publicPage(conferenceSlug).get("notices").get(0).get("message").asText())
        .isEqualTo("Se canceló «Taller» del programa.");
  }

  @Test
  @DisplayName("mis eventos listan los sub-eventos del evento para el que tengo ticket")
  void myEventsListTheSubEventsOfAMegaEventIHaveATicketFor() {
    var workshop = subEvent("Taller", "INHERIT");
    var dinner = subEvent("Cena", "OWN");
    var ticket = openRegistration(conference);
    body(
        carol,
        HttpMethod.POST,
        "/public/events/" + conferenceSlug + "/registrations",
        register(ticket, "carol@example.org"));

    var mine = json(carol, "/me/events");

    assertThat(mine)
        .extracting(item -> item.get("title").asText())
        .contains("Mega evento", "Taller")
        .doesNotContain("Cena");
    var inherited = find(mine, "Taller");
    assertThat(inherited.get("registered").asBoolean()).isTrue();
    assertThat(inherited.get("parentTitle").asText()).isEqualTo("Mega evento");
    assertThat(find(mine, "Mega evento").get("parentTitle").isNull()).isTrue();
    assertThat(workshop).isNotEqualTo(dinner);
  }

  @Test
  @DisplayName("eliminar el evento elimina sus sub-eventos; eliminar uno deja el evento")
  void deletingTheMegaEventDeletesItsSubEventsButDeletingOneLeavesTheMegaEvent() {
    var workshop = subEvent("Taller", "INHERIT");
    var dinner = subEvent("Cena", "OWN");

    assertThat(status(alice, HttpMethod.DELETE, "/events/" + dinner, "{\"option\":\"THIS_EVENT\"}"))
        .isEqualTo(200);
    assertThat(status(alice, HttpMethod.GET, "/events/" + conference)).isEqualTo(200);
    assertThat(json(alice, "/events/" + conference).get("children")).hasSize(1);

    assertThat(
            status(
                alice, HttpMethod.DELETE, "/events/" + conference, "{\"option\":\"THIS_EVENT\"}"))
        .isEqualTo(200);
    assertThat(status(alice, HttpMethod.GET, "/events/" + workshop)).isEqualTo(404);
    assertThat(status(alice, HttpMethod.GET, "/events/" + conference)).isEqualTo(404);
  }

  /** The PUT body that keeps the data of the event and changes its dates. */
  String editJson(String name, String start, String end, String extra) {
    return ("{\"name\":\"%s\",\"startTime\":\"%s\",\"endTime\":\"%s\","
            + "\"organizationId\":\"%s\",\"isACourse\":false,\"option\":\"THIS_EVENT\"%s}")
        .formatted(name, start, end, location, extra);
  }

  @Test
  @DisplayName("editar un sub-evento lo mantiene dentro de su evento y deja cambiar cómo se entra")
  void editingASubEventKeepsItInsideItsMegaEventAndLetsItChangeHowItIsEntered() {
    var workshop = subEvent("Taller", "INHERIT");
    var path = "/events/" + workshop;

    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                path,
                editJson("Taller", "2030-01-08T10:00:00Z", "2030-01-08T12:00:00Z", "")))
        .isEqualTo(400);
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                path,
                editJson(
                    "Taller",
                    "2030-01-07T09:00:00Z",
                    "2030-01-07T11:00:00Z",
                    ",\"registrationMode\":\"OWN\"")))
        .isEqualTo(200);

    var edited = json(alice, path);
    assertThat(edited.get("start").asText()).startsWith("2030-01-07T09:00");
    assertThat(edited.get("registrationMode").asText()).isEqualTo("OWN");
    assertThat(edited.get("parentEventId").asText()).isEqualTo(conference);
  }

  @Test
  @DisplayName(
      "un evento no se edita dejando fuera a un sub-evento, ni se pasa a otro, ni se repite")
  void aMegaEventCannotBeEditedLeavingASubEventOutNorMovedToAnotherEventNorRepeat() {
    var workshop = subEvent("Taller", "INHERIT");
    var path = "/events/" + conference;

    // The workshop is on the 6th: the mega event cannot end on the 5th.
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                path,
                editJson("Mega evento", "2030-01-05T00:00:00Z", "2030-01-05T23:00:00Z", "")))
        .isEqualTo(400);
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                path,
                editJson(
                    "Mega evento",
                    "2030-01-05T00:00:00Z",
                    "2030-01-07T23:00:00Z",
                    ",\"recurrence\":{\"frequency\":\"DAILY\",\"interval\":1,"
                        + "\"endType\":\"COUNT\",\"count\":2}")))
        .isEqualTo(400);
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                "/events/" + workshop,
                editJson(
                    "Taller",
                    "2030-01-06T10:00:00Z",
                    "2030-01-06T12:00:00Z",
                    ",\"parentEventId\":\"" + UUID.randomUUID() + "\"")))
        .isEqualTo(400);
    // It can grow, and the sub-event is still its child.
    assertThat(
            status(
                alice,
                HttpMethod.PUT,
                path,
                editJson("Mega evento", "2030-01-04T00:00:00Z", "2030-01-08T23:00:00Z", "")))
        .isEqualTo(200);
    assertThat(json(alice, path).get("children")).hasSize(1);
  }

  @Test
  @DisplayName(
      "mover un sub-evento avisa una vez a los inscritos del evento, y a nadie si es abierto")
  void movingASubEventEmailsThePeopleOfTheMegaEventOnceAndNobodyForAnOpenOne() {
    var workshop = subEvent("Taller", "INHERIT");
    var open = subEvent("Culto", "OPEN");
    var ticket = openRegistration(conference);
    // Unique, because the outbox table keeps what earlier runs sent.
    var email = "carol-" + UUID.randomUUID() + "@example.org";
    body(
        carol,
        HttpMethod.POST,
        "/public/events/" + conferenceSlug + "/registrations",
        register(ticket, email));

    var moved =
        read(
            body(
                alice,
                HttpMethod.PUT,
                "/events/" + workshop,
                editJson("Taller", "2030-01-07T09:00:00Z", "2030-01-07T11:00:00Z", "")));
    var openMoved =
        read(
            body(
                alice,
                HttpMethod.PUT,
                "/events/" + open,
                editJson("Culto", "2030-01-07T09:00:00Z", "2030-01-07T11:00:00Z", "")));

    assertThat(moved.get("notifiedPeople").asInt()).isEqualTo(1);
    assertThat(openMoved.get("notifiedPeople").asInt()).isZero();
    assertThat(
            jdbc.queryForList(
                "select recipient from outbox_message where type = 'EVENT_CHANGED' "
                    + "and recipient = ?",
                String.class,
                email))
        .hasSize(1);
  }

  @Test
  @DisplayName(
      "eliminar un evento avisa a los inscritos, y pasar un sub-evento propio a heredado cancela sus inscripciones")
  void deletingAnEventTellsWhoSignedUpAndChangingAnOwnSubEventToInheritCancelsItsSignUps() {
    var dinner = subEvent("Cena", "OWN");
    var ticket = openRegistration(dinner);
    var email = "tomas-" + UUID.randomUUID() + "@example.org";
    body(
        carol,
        HttpMethod.POST,
        "/public/events/" + slugOf(dinner) + "/registrations",
        register(ticket, email));

    // Changing how it is entered cancels the sign-up of the dinner and tells its holder.
    body(
        alice,
        HttpMethod.PUT,
        "/events/" + dinner,
        editJson(
            "Cena",
            "2030-01-06T10:00:00Z",
            "2030-01-06T12:00:00Z",
            ",\"registrationMode\":\"INHERIT\""));
    assertThat(
            jdbc.queryForList(
                "select recipient from outbox_message where type = 'REGISTRATION_CHANGED' "
                    + "and recipient = ?",
                String.class,
                email))
        .hasSize(1);
    assertThat(json(alice, "/events/" + dinner + "/registrations")).isEmpty();

    // Deleting the mega event tells whoever signed up to it.
    var megaEmail = "lucia-" + UUID.randomUUID() + "@example.org";
    body(
        carol,
        HttpMethod.POST,
        "/public/events/" + conferenceSlug + "/registrations",
        register(openRegistration(conference), megaEmail));
    status(alice, HttpMethod.DELETE, "/events/" + conference, "{\"option\":\"THIS_EVENT\"}");
    assertThat(
            jdbc.queryForList(
                "select recipient from outbox_message where type = 'EVENT_CANCELLED' "
                    + "and recipient = ?",
                String.class,
                megaEmail))
        .hasSize(1);
  }

  JsonNode find(JsonNode list, String title) {
    for (var item : list) {
      if (item.get("title").asText().equals(title)) {
        return item;
      }
    }
    throw new AssertionError("Not in the list: " + title);
  }

  String slugOf(String eventId) {
    return json(alice, "/events/" + eventId + "/sharing").get("slug").asText();
  }

  String subEvent(String name, String mode) {
    return createEvent(name, "2030-01-06T10:00:00Z", "2030-01-06T12:00:00Z", conference, mode);
  }

  String eventJson(String name, String start, String end, String parent) {
    return "{\"name\":\"%s\",\"startTime\":\"%s\",\"endTime\":\"%s\",\"organizationId\":\"%s\"%s}"
        .formatted(
            name,
            start,
            end,
            location,
            parent == null ? "" : ",\"parentEventId\":\"" + parent + "\"");
  }

  String createEvent(String name, String start, String end, String parent, String mode) {
    var json = eventJson(name, start, end, parent);
    if (mode != null) {
      json = json.replace("}", ",\"registrationMode\":\"" + mode + "\"}");
    }
    return read(body(alice, HttpMethod.POST, "/events", json)).asText();
  }

  int createEventStatus(String name, String start, String end, String parent) {
    return status(alice, HttpMethod.POST, "/events", eventJson(name, start, end, parent));
  }

  /** Opens the registration of the event with one ticket and returns the ticket id. */
  String openRegistration(String eventId) {
    var ticket =
        read(body(
                alice,
                HttpMethod.PUT,
                "/events/" + eventId + "/registration",
                "{\"requiresAccount\":false,\"tickets\":["
                    + "{\"name\":\"General\",\"priceCents\":0,\"currency\":\"PEN\","
                    + "\"quantity\":10}]}"))
            .get("tickets")
            .get(0)
            .get("id")
            .asText();
    body(alice, HttpMethod.PUT, "/events/" + eventId + "/registration/open", "{\"open\":true}");
    return ticket;
  }

  String register(String ticket, String email) {
    return "{\"ticketTypeId\":\"%s\",\"firstName\":\"Carol\",\"lastName\":\"Paz\",\"email\":\"%s\"}"
        .formatted(ticket, email);
  }

  int registerStatus(String slug, String ticket) {
    return client
        .post()
        .uri("/public/events/" + slug + "/registrations")
        .contentType(MediaType.APPLICATION_JSON)
        .body(register(ticket, "anon@example.org"))
        .exchange()
        .returnResult(String.class)
        .getStatus()
        .value();
  }

  JsonNode publicPage(String slug) {
    return read(
        client
            .get()
            .uri("/public/events/" + slug)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody());
  }

  /** Makes the account of {@code subject} a person of the church; returns that person's id. */
  String linkToAPerson(String subject) {
    var personId =
        read(body(
                alice,
                HttpMethod.POST,
                "/people",
                "{\"firstName\":\"Carol\",\"lastName\":\"Paz\",\"organizationId\":\"%s\"}"
                    .formatted(location)))
            .asText();
    var user =
        syncCurrentUserCommandHandler
            .handle(new SyncCurrentUserCommand(subject, email(subject), true))
            .user();
    linkUserToPersonCommandHandler.handle(
        new LinkUserToPersonCommand(
            user.id(),
            new PartyId(UUID.fromString(personId)),
            new PartyId(UUID.fromString(churchId))));
    return personId;
  }

  static String sharing(String generalAccess) {
    return "{\"generalAccess\":\"%s\"}".formatted(generalAccess);
  }

  String signUp(String name) {
    var subject = "auth0|" + name + "-" + UUID.randomUUID();
    syncCurrentUserCommandHandler.handle(new SyncCurrentUserCommand(subject, email(subject), true));
    return subject;
  }

  static String email(String subject) {
    return subject.replace("auth0|", "").replaceAll("-.*", "") + "@example.org";
  }

  int status(String subject, HttpMethod method, String uri) {
    return status(subject, method, uri, null);
  }

  int status(String subject, HttpMethod method, String uri, String body) {
    var request = client.method(method).uri(uri).headers(h -> h.setBearerAuth(token(subject)));
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).body(body);
    }
    return request.exchange().returnResult(String.class).getStatus().value();
  }

  String body(String subject, HttpMethod method, String uri, String body) {
    var request = client.method(method).uri(uri).headers(h -> h.setBearerAuth(token(subject)));
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).body(body);
    }
    return request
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
