package org.ouracademy.ovejafiel.attendance.command.change_attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.attendance.AttendanceFixtures.eventAttendance;
import static org.ouracademy.ovejafiel.event.EventFixtures.singleEvent;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;
import static org.ouracademy.ovejafiel.person.PersonFixtures.person;
import static org.ouracademy.ovejafiel.person.PersonFixtures.personResult;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.attendance.domain.EventAttendance;
import org.ouracademy.ovejafiel.attendance.domain.PersonEventAttendance;
import org.ouracademy.ovejafiel.attendance.repository.EventAttendanceRepository;
import org.ouracademy.ovejafiel.event.domain.CheckInSource;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.query.FindEventResult;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQuery;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQueryHandler;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.domain.Person;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQueryHandler;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;

@ExtendWith(MockitoExtension.class)
class ChangeAttendanceCommandHandlerImplTests {

  @Mock EventAttendanceRepository eventAttendanceRepository;
  @Mock FindEventByIdQueryHandler findEventByIdQueryHandler;
  @Mock FindPeopleByIdsQueryHandler findPeopleByIdsQueryHandler;
  @Mock EntityManager entityManager;

  ChangeAttendanceCommandHandlerImpl handler;

  EventId eventId = EventId.generate();
  Event event =
      singleEvent(
          eventId,
          "Culto",
          organization(PartyId.generate(), "Iglesia", Organization.Type.CHURCH),
          List.of());
  Person ana = person(PartyId.generate(), "Ana", "Paz");
  Person luis = person(PartyId.generate(), "Luis", "Rey");
  EventAttendance attendance = eventAttendance(event, List.of());

  @BeforeEach
  void setUp() {
    handler =
        new ChangeAttendanceCommandHandlerImpl(
            eventAttendanceRepository,
            findEventByIdQueryHandler,
            findPeopleByIdsQueryHandler,
            entityManager);
  }

  /** The event, Ana and Luis exist, and the event's sheet is {@code attendance}. */
  private void eventAndPeopleExist() {
    when(findEventByIdQueryHandler.handle(new FindEventByIdQuery(eventId)))
        .thenReturn(Optional.of(FindEventResult.from(event)));
    when(findPeopleByIdsQueryHandler.handle(any(FindPeopleByIdsQuery.class)))
        .thenAnswer(
            call ->
                call.<FindPeopleByIdsQuery>getArgument(0).ids().stream()
                    .filter(id -> id.equals(ana.getId()) || id.equals(luis.getId()))
                    .map(id -> personResult(id, "Nombre", "Apellido"))
                    .toList());
    when(eventAttendanceRepository.findByEventId(eventId)).thenReturn(Optional.of(attendance));
    lenient().when(entityManager.getReference(Person.class, ana.getId())).thenReturn(ana);
    lenient().when(entityManager.getReference(Person.class, luis.getId())).thenReturn(luis);
  }

  private ChangeAttendanceCommand command(List<Person> present, List<Person> absent) {
    return new ChangeAttendanceCommand(
        eventId,
        present.stream().map(Person::getId).toList(),
        absent.stream().map(Person::getId).toList());
  }

  private ChangeAttendanceResult change(List<Person> present, List<Person> absent) {
    return handler.handle(command(present, absent));
  }

  @Test
  void markingSomeoneKeepsWhoCheckedInByQr() {
    eventAndPeopleExist();
    attendance.markPresent(ana, CheckInSource.QR_EVENT, null);

    var result = change(List.of(luis), List.of());

    assertThat(result.personIds()).containsExactlyInAnyOrder(ana.getId(), luis.getId());
    assertThat(sources())
        .containsEntry(ana.getId(), CheckInSource.QR_EVENT)
        .containsEntry(luis.getId(), CheckInSource.MANUAL);
    verify(eventAttendanceRepository).createIfMissing(eventId.value());
    verify(eventAttendanceRepository).save(attendance);
  }

  @Test
  void unmarkingSomeoneLeavesTheOthers() {
    eventAndPeopleExist();
    attendance.markPresent(ana, CheckInSource.MANUAL, null);
    attendance.markPresent(luis, CheckInSource.QR_TICKET, null);

    change(List.of(), List.of(ana));

    assertThat(attendance.getPersonIds()).containsExactly(luis.getId());
  }

  @Test
  void markingAndUnmarkingAtOnce() {
    eventAndPeopleExist();
    attendance.markPresent(ana, CheckInSource.MANUAL, null);

    change(List.of(luis), List.of(ana));

    assertThat(attendance.getPersonIds()).containsExactly(luis.getId());
  }

  @Test
  void markingWhoIsPresentOrUnmarkingWhoIsNotChangesNothing() {
    eventAndPeopleExist();
    attendance.markPresent(ana, CheckInSource.QR_EVENT, null);
    var markedAt = attendance.getPersonEventAttendances().get(0).getDateTime();

    change(List.of(ana), List.of(luis));

    assertThat(attendance.getPersonEventAttendances())
        .singleElement()
        .satisfies(
            mark -> {
              assertThat(mark.getPerson()).isSameAs(ana);
              assertThat(mark.getSource()).isEqualTo(CheckInSource.QR_EVENT);
              assertThat(mark.getDateTime()).isEqualTo(markedAt);
            });
  }

  @Test
  void theSamePersonInBothListsIsRefused() {
    var command = command(List.of(ana, luis), List.of(luis));

    assertThatThrownBy(() -> handler.handle(command))
        .isInstanceOf(DomainValidationException.class)
        .hasMessageContaining("absent");

    verifyNoInteractions(
        eventAttendanceRepository,
        findEventByIdQueryHandler,
        findPeopleByIdsQueryHandler,
        entityManager);
  }

  @Test
  void nothingToChangeIsRefused() {
    var command = command(List.of(), List.of());

    assertThatThrownBy(() -> handler.handle(command))
        .isInstanceOf(DomainValidationException.class)
        .hasMessageContaining("present")
        .hasMessageContaining("absent");

    verifyNoInteractions(
        eventAttendanceRepository,
        findEventByIdQueryHandler,
        findPeopleByIdsQueryHandler,
        entityManager);
  }

  @Test
  void anUnknownEventIsNotFound() {
    when(findEventByIdQueryHandler.handle(new FindEventByIdQuery(eventId)))
        .thenReturn(Optional.empty());

    var command = command(List.of(ana), List.of());

    assertThatThrownBy(() -> handler.handle(command))
        .isInstanceOf(NoSuchElementException.class)
        .hasMessageContaining(eventId.value().toString());

    verifyNoInteractions(eventAttendanceRepository, entityManager);
  }

  @Test
  void anUnknownPersonInEitherListIsNotFound() {
    var stranger = person(PartyId.generate(), "X", "Y");
    for (var lists :
        List.of(
            List.of(List.of(ana, stranger), List.<Person>of()),
            List.of(List.of(ana), List.of(stranger)))) {
      when(findEventByIdQueryHandler.handle(new FindEventByIdQuery(eventId)))
          .thenReturn(Optional.of(FindEventResult.from(event)));
      when(findPeopleByIdsQueryHandler.handle(any(FindPeopleByIdsQuery.class)))
          .thenReturn(List.of(personResult(ana.getId(), "Ana", "Paz")));

      var command = command(lists.get(0), lists.get(1));

      assertThatThrownBy(() -> handler.handle(command))
          .isInstanceOf(NoSuchElementException.class)
          .hasMessageStartingWith("People not found")
          .hasMessageContaining(stranger.getId().value().toString())
          .hasMessageNotContaining(ana.getId().value().toString());
    }

    verifyNoInteractions(eventAttendanceRepository, entityManager);
  }

  private java.util.Map<PartyId, CheckInSource> sources() {
    return attendance.getPersonEventAttendances().stream()
        .collect(
            Collectors.toMap(mark -> mark.getPerson().getId(), PersonEventAttendance::getSource));
  }
}
