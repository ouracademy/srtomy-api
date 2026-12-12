package org.ouracademy.ovejafiel.attendance.command.change_attendance;

import jakarta.persistence.EntityManager;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.attendance.repository.EventAttendanceRepository;
import org.ouracademy.ovejafiel.event.domain.CheckInSource;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQuery;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.domain.Person;
import org.ouracademy.ovejafiel.person.query.FindPersonResult;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQueryHandler;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes only the people it names, so a mark made by QR while a leader has the list open is not
 * lost. The sheet is created the same way as a QR mark creates it, so both can run at once.
 */
@Service
@RequiredArgsConstructor
class ChangeAttendanceCommandHandlerImpl implements ChangeAttendanceCommandHandler {

  private final EventAttendanceRepository eventAttendanceRepository;
  private final FindEventByIdQueryHandler findEventByIdQueryHandler;
  private final FindPeopleByIdsQueryHandler findPeopleByIdsQueryHandler;
  private final EntityManager entityManager;

  @Override
  @Transactional
  public ChangeAttendanceResult handle(ChangeAttendanceCommand command) {
    validateTheLists(command.present(), command.absent());
    var eventId = command.eventId();
    validateEventExists(eventId);
    validatePeopleExist(Stream.concat(command.present().stream(), command.absent().stream()));

    eventAttendanceRepository.createIfMissing(eventId.value());
    var attendance =
        eventAttendanceRepository
            .findByEventId(eventId)
            .orElseThrow(() -> new NoSuchElementException("Event not found: " + eventId.value()));
    command.absent().forEach(attendance::markAbsent);
    command
        .present()
        .forEach(
            personId ->
                attendance.markPresent(
                    entityManager.getReference(Person.class, personId),
                    CheckInSource.MANUAL,
                    null));
    eventAttendanceRepository.save(attendance);

    return new ChangeAttendanceResult(eventId, attendance.getPersonIds());
  }

  private static void validateTheLists(List<PartyId> present, List<PartyId> absent) {
    if (present.isEmpty() && absent.isEmpty()) {
      throw new DomainValidationException(
          "present, absent: indica al menos una persona para marcar o quitar");
    }
    if (absent.stream().anyMatch(present::contains)) {
      throw new DomainValidationException(
          "absent: una persona no puede estar a la vez en present y en absent");
    }
  }

  private void validateEventExists(EventId eventId) {
    findEventByIdQueryHandler
        .handle(new FindEventByIdQuery(eventId))
        .orElseThrow(() -> new NoSuchElementException("Event not found: " + eventId.value()));
  }

  /** The same rule, and the same error, as saving the whole list. */
  private void validatePeopleExist(Stream<PartyId> people) {
    var personIds = people.distinct().toList();
    var missing = new HashSet<>(personIds);
    findPeopleByIdsQueryHandler.handle(new FindPeopleByIdsQuery(personIds)).stream()
        .map(FindPersonResult::id)
        .forEach(missing::remove);
    if (!missing.isEmpty()) {
      throw new NoSuchElementException(
          "People not found: " + missing.stream().map(PartyId::value).toList());
    }
  }
}
