package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.ouracademy.ovejafiel.attendance.command.mark_person_present.MarkPersonPresentCommandHandler;
import org.ouracademy.ovejafiel.event.command.create_event.CreateEventCommandHandler;
import org.ouracademy.ovejafiel.event.query.find_events_in_range.FindEventsInRangeQueryHandler;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.FindAccessibleOrganizationsQueryHandler;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommandHandler;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommandHandler;
import org.ouracademy.ovejafiel.person.query.find_people_by_email.FindPeopleByEmailQueryHandler;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Iglesia › Iglesia de demo", issue = 222)
class SeedDemoChurchEnvironmentTests {

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "prod", "production", "DEV ", "staging"})
  @DisplayName("fuera de local y dev se niega y no escribe ni lee nada")
  void refusesAnyOtherEnvironmentWithoutTouchingAnything(String environment) {
    var createChurch = mock(CreateChurchCommandHandler.class);
    var createPerson = mock(CreatePersonCommandHandler.class);
    var createEvent = mock(CreateEventCommandHandler.class);
    var markPresent = mock(MarkPersonPresentCommandHandler.class);
    var accessible = mock(FindAccessibleOrganizationsQueryHandler.class);
    var peopleByEmail = mock(FindPeopleByEmailQueryHandler.class);
    var eventsInRange = mock(FindEventsInRangeQueryHandler.class);
    var handler =
        new SeedDemoChurchCommandHandlerImpl(
            createChurch,
            accessible,
            peopleByEmail,
            createPerson,
            eventsInRange,
            createEvent,
            markPresent);

    var command = new SeedDemoChurchCommand(environment);
    assertThatThrownBy(() -> handler.handle(command))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("demo.seed.environment");

    verifyNoInteractions(
        createChurch,
        createPerson,
        createEvent,
        markPresent,
        accessible,
        peopleByEmail,
        eventsInRange);
  }
}
