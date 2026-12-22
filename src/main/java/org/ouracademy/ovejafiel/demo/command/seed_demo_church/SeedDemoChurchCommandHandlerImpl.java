package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.attendance.command.mark_person_present.MarkPersonPresentCommand;
import org.ouracademy.ovejafiel.attendance.command.mark_person_present.MarkPersonPresentCommandHandler;
import org.ouracademy.ovejafiel.event.command.create_event.CreateEventCommand;
import org.ouracademy.ovejafiel.event.command.create_event.CreateEventCommandHandler;
import org.ouracademy.ovejafiel.event.domain.CheckInSource;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.query.FindEventResult;
import org.ouracademy.ovejafiel.event.query.find_events_in_range.FindEventsInRangeQuery;
import org.ouracademy.ovejafiel.event.query.find_events_in_range.FindEventsInRangeQueryHandler;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.AccessibleOrganizationResult;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.FindAccessibleOrganizationsQuery;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.FindAccessibleOrganizationsQueryHandler;
import org.ouracademy.ovejafiel.organization.command.OrganizationInfo;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommand;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommandHandler;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.command.PersonInfo;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommand;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommandHandler;
import org.ouracademy.ovejafiel.person.domain.MemberState;
import org.ouracademy.ovejafiel.person.query.find_people_by_email.FindPeopleByEmailQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_email.FindPeopleByEmailQueryHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class SeedDemoChurchCommandHandlerImpl implements SeedDemoChurchCommandHandler {

  /** The only places where made-up data may be written: never a real church's database. */
  static final Set<String> ALLOWED_ENVIRONMENTS = Set.of("local", "dev");

  private final CreateChurchCommandHandler createChurchCommandHandler;
  private final FindAccessibleOrganizationsQueryHandler findAccessibleOrganizationsQueryHandler;
  private final FindPeopleByEmailQueryHandler findPeopleByEmailQueryHandler;
  private final CreatePersonCommandHandler createPersonCommandHandler;
  private final FindEventsInRangeQueryHandler findEventsInRangeQueryHandler;
  private final CreateEventCommandHandler createEventCommandHandler;
  private final MarkPersonPresentCommandHandler markPersonPresentCommandHandler;

  @Override
  @Transactional
  public SeedDemoChurchResult handle(SeedDemoChurchCommand command) {
    if (command.environment() == null || !ALLOWED_ENVIRONMENTS.contains(command.environment())) {
      throw new IllegalStateException(
          "The demo seed only runs in "
              + ALLOWED_ENVIRONMENTS
              + " (demo.seed.environment), not in «"
              + command.environment()
              + "»");
    }

    var nodes =
        findAccessibleOrganizationsQueryHandler.handle(
            new FindAccessibleOrganizationsQuery(DemoChurchData.OWNER_SUBJECT));
    var church = find(nodes, Organization.Type.CHURCH, DemoChurchData.CHURCH_NAME, null);
    if (church == null) {
      createChurchCommandHandler.handle(newChurch());
      nodes =
          findAccessibleOrganizationsQueryHandler.handle(
              new FindAccessibleOrganizationsQuery(DemoChurchData.OWNER_SUBJECT));
      church = find(nodes, Organization.Type.CHURCH, DemoChurchData.CHURCH_NAME, null);
    }
    var location =
        find(nodes, Organization.Type.LOCATION, DemoChurchData.LOCATION_NAME, church.id());

    var people = new HashMap<String, PartyId>();
    int peopleCreated = 0;
    for (var seed : DemoChurchData.PEOPLE) {
      var existing =
          findPeopleByEmailQueryHandler
              .handle(new FindPeopleByEmailQuery(seed.email(), location.id()))
              .personIds();
      if (existing.isEmpty()) {
        var created =
            createPersonCommandHandler.handle(
                new CreatePersonCommand(
                    DemoChurchData.OWNER_SUBJECT,
                    new PersonInfo(
                        seed.firstName(),
                        seed.lastName(),
                        seed.phone(),
                        seed.email(),
                        null,
                        seed.birthdate(),
                        false),
                    location.id(),
                    Set.of(),
                    MemberState.MEMBER));
        people.put(seed.email(), created.id());
        peopleCreated++;
      } else {
        people.put(seed.email(), existing.getFirst());
      }
    }

    var known = knownEvents(church.id(), location.id());
    int eventsCreated = 0;
    int attendanceMarked = 0;
    for (var seed : DemoChurchData.EVENTS) {
      var eventId = known.get(eventKey(seed.title(), seed.start().toInstant()));
      if (eventId == null) {
        eventId = createEvent(seed, location.id());
        eventsCreated++;
      }
      for (var email : seed.attendees()) {
        var marked =
            markPersonPresentCommandHandler.handle(
                new MarkPersonPresentCommand(
                    eventId, people.get(email), CheckInSource.MANUAL, null));
        if (!marked.alreadyMarked()) {
          attendanceMarked++;
        }
      }
    }
    return new SeedDemoChurchResult(
        church.id(), location.id(), peopleCreated, eventsCreated, attendanceMarked);
  }

  private static AccessibleOrganizationResult find(
      List<AccessibleOrganizationResult> nodes,
      Organization.Type type,
      String name,
      PartyId parentId) {
    return nodes.stream()
        .filter(node -> node.type() == type && node.name().equals(name))
        .filter(node -> parentId == null || parentId.equals(node.parentId()))
        .findFirst()
        .orElse(null);
  }

  private static CreateChurchCommand newChurch() {
    return new CreateChurchCommand(
        new OrganizationInfo(
            DemoChurchData.CHURCH_NAME,
            "Iglesia de demostración: todos sus datos son inventados.",
            null,
            null),
        new OrganizationInfo(DemoChurchData.LOCATION_NAME, null, null, null),
        List.of(),
        new CreateChurchCommand.Creator(
            DemoChurchData.OWNER_FIRST_NAME,
            DemoChurchData.OWNER_LAST_NAME,
            DemoChurchData.OWNER_POSITION),
        DemoChurchData.OWNER_SUBJECT,
        DemoChurchData.OWNER_EMAIL,
        false);
  }

  /** The demo events already stored, by title and start: a repeated run finds them there. */
  private Map<String, EventId> knownEvents(PartyId churchId, PartyId locationId) {
    var starts = DemoChurchData.EVENTS.stream().map(e -> e.start().toInstant()).sorted().toList();
    var stored =
        findEventsInRangeQueryHandler.handle(
            new FindEventsInRangeQuery(
                List.of(churchId, locationId),
                starts.getFirst().minusSeconds(60),
                starts.getLast().plus(Duration.ofDays(1))));
    var known = new HashMap<String, EventId>();
    for (FindEventResult event : stored) {
      known.put(eventKey(event.title(), event.start().toInstant()), event.id());
    }
    return known;
  }

  private EventId createEvent(DemoChurchData.EventSeed seed, PartyId locationId) {
    return createEventCommandHandler
        .handle(
            new CreateEventCommand(
                seed.title(),
                seed.start(),
                seed.end(),
                null,
                "Evento de demostración con datos inventados.",
                false,
                locationId,
                List.of(),
                null,
                null,
                null,
                null))
        .id();
  }

  private static String eventKey(String title, Instant start) {
    return title + "|" + start;
  }
}
