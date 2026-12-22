package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.attendance.query.get_attendance.GetAttendanceQuery;
import org.ouracademy.ovejafiel.attendance.query.get_attendance.GetAttendanceQueryHandler;
import org.ouracademy.ovejafiel.attendance.query.get_attendance.GetAttendanceResult;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.query.FindEventResult;
import org.ouracademy.ovejafiel.event.query.find_events_in_range.FindEventsInRangeQuery;
import org.ouracademy.ovejafiel.event.query.find_events_in_range.FindEventsInRangeQueryHandler;
import org.ouracademy.ovejafiel.organization.command.OrganizationInfo;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommand;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommandHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.query.FindPersonResult;
import org.ouracademy.ovejafiel.person.query.search_people.SearchPeopleQuery;
import org.ouracademy.ovejafiel.person.query.search_people.SearchPeopleQueryHandler;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The seed against the real Postgres. The demo church has a fixed owner, so the shared test
 * database keeps it from one test to the next: the tests do not assume it is absent, and prove
 * repeatability by comparing what a run leaves with what the run before left.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestSecurityConfig.class)
@Story(value = "Iglesia › Iglesia de demo", issue = 222)
class SeedDemoChurchIntegrationTests {

  private static final Instant FROM = Instant.parse("2000-01-01T00:00:00Z");
  private static final Instant TO = Instant.parse("2100-01-01T00:00:00Z");
  private static final Set<String> TABLES =
      Set.of(
          "party",
          "person",
          "organization",
          "app_user",
          "accountability",
          "role_binding",
          "event",
          "event_attendance",
          "person_event_attendance");

  @Autowired SeedDemoChurchCommandHandler seed;
  @Autowired SearchPeopleQueryHandler searchPeople;
  @Autowired FindEventsInRangeQueryHandler eventsInRange;
  @Autowired GetAttendanceQueryHandler getAttendance;
  @Autowired CreateChurchCommandHandler createChurch;
  @Autowired JdbcTemplate jdbc;

  /** What the demo church holds, as the API reads it. */
  record Snapshot(
      List<FindPersonResult> people,
      List<FindEventResult> events,
      List<Optional<GetAttendanceResult>> attendance) {}

  @Test
  @DisplayName(
      "la semilla crea una iglesia de demo con al menos 20 personas, 5 eventos y asistencia")
  void createsTheDemoChurchWithPeopleEventsAndAttendance() {
    var result = seed.handle(new SeedDemoChurchCommand("local"));

    var snapshot = snapshot(result.churchId(), result.locationId());
    assertThat(snapshot.people()).hasSizeGreaterThanOrEqualTo(20);
    assertThat(snapshot.events()).hasSizeGreaterThanOrEqualTo(5);
    assertThat(snapshot.attendance()).isNotEmpty();
    assertThat(snapshot.events().stream().map(FindEventResult::title))
        .containsAll(DemoChurchData.EVENTS.stream().map(DemoChurchData.EventSeed::title).toList());
  }

  @Test
  @DisplayName("correrla dos veces deja los mismos datos, sin duplicar ni cambiar ids")
  void runningTwiceLeavesTheSameData() {
    var first = seed.handle(new SeedDemoChurchCommand("dev"));
    var before = snapshot(first.churchId(), first.locationId());
    var rowsBefore = rowCounts();

    var second = seed.handle(new SeedDemoChurchCommand("dev"));

    assertThat(second.churchId()).isEqualTo(first.churchId());
    assertThat(second.locationId()).isEqualTo(first.locationId());
    assertThat(second.peopleCreated()).isZero();
    assertThat(second.eventsCreated()).isZero();
    assertThat(second.attendanceMarked()).isZero();
    assertThat(snapshot(second.churchId(), second.locationId())).isEqualTo(before);
    assertThat(rowCounts()).isEqualTo(rowsBefore);
  }

  @Test
  @DisplayName("si una corrida quedó a medias, la siguiente completa lo que falta sin duplicar")
  void aRunAfterAPartialOneCompletesWhatIsMissing() {
    var first = seed.handle(new SeedDemoChurchCommand("local"));
    var before = snapshot(first.churchId(), first.locationId());
    var removed =
        jdbc.update(
            "delete from person_event_attendance where event_attendance_id = ?",
            eventWithAttendance(before).value());
    assertThat(removed).isPositive();

    var again = seed.handle(new SeedDemoChurchCommand("local"));

    assertThat(again.attendanceMarked()).isEqualTo(removed);
    assertThat(again.peopleCreated()).isZero();
    assertThat(again.eventsCreated()).isZero();
    assertThat(snapshot(again.churchId(), again.locationId()).people()).isEqualTo(before.people());
    assertThat(snapshot(again.churchId(), again.locationId()).events()).isEqualTo(before.events());
  }

  @Test
  @DisplayName("ningún dato de las personas de la demo parece de una persona real")
  void noStoredPersonLooksReal() {
    var result = seed.handle(new SeedDemoChurchCommand("local"));

    var people = snapshot(result.churchId(), result.locationId()).people();
    var demoPeople = people.stream().filter(p -> p.email() != null).toList();
    assertThat(demoPeople).hasSizeGreaterThanOrEqualTo(20);
    for (var person : demoPeople) {
      assertThat(person.email()).matches("^[a-z0-9.]+@example\\.(com|org)$");
      assertThat(person.phoneNumber()).matches("^\\+1202555\\d{4}$");
      assertThat(person.firstName()).isIn(DemoChurchData.FIRST_NAMES);
      assertThat(person.lastName()).isIn(DemoChurchData.LAST_NAMES);
    }
    var owner = people.stream().filter(p -> p.email() == null).toList();
    assertThat(owner)
        .extracting(FindPersonResult::name)
        .containsExactly(DemoChurchData.OWNER_FIRST_NAME + " " + DemoChurchData.OWNER_LAST_NAME);
  }

  @Test
  @DisplayName("no toca otra iglesia: lo que no creó la semilla queda igual")
  void leavesAnotherChurchUntouched() {
    var other = createOtherChurch();
    var before = snapshot(other.church(), other.location());

    seed.handle(new SeedDemoChurchCommand("local"));

    assertThat(snapshot(other.church(), other.location())).isEqualTo(before);
  }

  @Test
  @DisplayName("en otro ambiente (prod) se niega y no escribe nada")
  void refusesInAnotherEnvironmentAndWritesNothing() {
    seed.handle(new SeedDemoChurchCommand("local"));
    var rowsBefore = rowCounts();

    var command = new SeedDemoChurchCommand("prod");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> seed.handle(command))
        .isInstanceOf(IllegalStateException.class);

    assertThat(rowCounts()).isEqualTo(rowsBefore);
  }

  /** The first event the seed marked people in (the last demo event is announced and empty). */
  private static EventId eventWithAttendance(Snapshot snapshot) {
    return snapshot.attendance().stream()
        .flatMap(Optional::stream)
        .filter(attendance -> !attendance.personIds().isEmpty())
        .findFirst()
        .orElseThrow()
        .eventId();
  }

  private record OtherChurch(PartyId church, PartyId location) {}

  private OtherChurch createOtherChurch() {
    var result =
        createChurch.handle(
            new CreateChurchCommand(
                new OrganizationInfo("Otra iglesia " + UUID.randomUUID(), null, null, null),
                new OrganizationInfo("Otra sede", null, null, null),
                List.of(),
                new CreateChurchCommand.Creator("Ejemplo", "Aparte", ""),
                "auth0|other-" + UUID.randomUUID(),
                null,
                false));
    return new OtherChurch(result.organization().id(), result.location().id());
  }

  private Snapshot snapshot(PartyId church, PartyId location) {
    var people =
        searchPeople
            .handle(new SearchPeopleQuery(church, null, PageRequest.of(0, 500)))
            .people()
            .getContent()
            .stream()
            .sorted(Comparator.comparing(person -> person.id().value()))
            .toList();
    var events =
        eventsInRange
            .handle(new FindEventsInRangeQuery(List.of(church, location), FROM, TO))
            .stream()
            .sorted(Comparator.comparing(event -> event.id().value()))
            .toList();
    var attendance =
        events.stream()
            .map(event -> getAttendance.handle(new GetAttendanceQuery(event.id())))
            .toList();
    return new Snapshot(people, events, attendance);
  }

  private java.util.Map<String, Integer> rowCounts() {
    var counts = new java.util.TreeMap<String, Integer>();
    TABLES.forEach(
        table ->
            counts.put(table, jdbc.queryForObject("select count(*) from " + table, Integer.class)));
    return counts;
  }
}
