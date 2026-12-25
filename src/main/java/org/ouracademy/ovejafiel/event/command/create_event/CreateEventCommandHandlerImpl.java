package org.ouracademy.ovejafiel.event.command.create_event;

import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventSeries;
import org.ouracademy.ovejafiel.event.repository.EventRepository;
import org.ouracademy.ovejafiel.event.repository.EventSeriesRepository;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.domain.Person;
import org.ouracademy.ovejafiel.person.query.FindPersonResult;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQueryHandler;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The organization and the speakers are validated through their modules' query handlers; the JPA
 * references for {@code Event.organization}/{@code Event.speakers} are then plain {@link
 * EntityManager#getReference} calls so this module never touches their repositories.
 */
@Service
@RequiredArgsConstructor
class CreateEventCommandHandlerImpl implements CreateEventCommandHandler {

  private final EventRepository eventRepository;
  private final EventSeriesRepository eventSeriesRepository;
  private final FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  private final FindPeopleByIdsQueryHandler findPeopleByIdsQueryHandler;
  private final FindOrganizationSubtreeQueryHandler findOrganizationSubtreeQueryHandler;
  private final EntityManager entityManager;

  @Override
  @Transactional
  public CreateEventResult handle(CreateEventCommand command) {
    validateOrganizationExists(command.organizationId());
    validateSpeakersExist(command);

    var start = command.startTime().atZoneSameInstant(ZoneId.of("UTC"));
    var end = command.endTime().atZoneSameInstant(ZoneId.of("UTC"));
    if (command.parentEventId() != null && command.recurrence() != null) {
      throw new DomainValidationException("Un sub-evento no puede repetirse");
    }
    if (Boolean.TRUE.equals(command.regularMeeting())) {
      EventSeries.requireCanBeRegularMeeting(
          command.recurrence() != null, Boolean.TRUE.equals(command.isACourse()));
    }
    if (command.recurrence() == null) {
      var event = new Event(command.name(), start, end);
      mapToModel(command, event);
      if (command.parentEventId() != null) {
        attachToContainer(command, event);
      }
      return new CreateEventResult(eventRepository.save(event).getId());
    }
    return createSeries(command);
  }

  private CreateEventResult createSeries(CreateEventCommand command) {
    var zone = command.timeZone();
    var series =
        new EventSeries(
            command.name(),
            command.startTime().atZoneSameInstant(zone).toLocalDateTime(),
            Duration.between(command.startTime(), command.endTime()),
            zone,
            command.recurrence());
    series.setOrganization(
        entityManager.getReference(Organization.class, command.organizationId()));
    series.setAddress(command.address());
    series.setDescription(command.description());
    series.setIsACourse(command.isACourse());
    series.setSpeakers(speakersOf(command));
    series.setRegularMeeting(Boolean.TRUE.equals(command.regularMeeting()));
    var occurrences = series.materialize(series.horizonFrom(LocalDate.now(zone)));
    if (occurrences.isEmpty()) {
      throw new DomainValidationException("La repetición no genera ningún evento");
    }
    // After materialize: save() merges a copy (the id is already set), so it must carry how far the
    // dates were created, or the daily job creates them all again.
    eventSeriesRepository.save(series);
    return new CreateEventResult(eventRepository.saveAll(occurrences).getFirst().getId());
  }

  /** The sub-event lives in the container's node or below it, and fits inside its dates. */
  private void attachToContainer(CreateEventCommand command, Event event) {
    var container =
        eventRepository
            .findById(command.parentEventId())
            .orElseThrow(
                () ->
                    new NoSuchElementException(
                        "Event not found: " + command.parentEventId().value()));
    var allowed =
        findOrganizationSubtreeQueryHandler
            .handle(new FindOrganizationSubtreeQuery(container.getOrganization().getId()))
            .ids();
    if (!allowed.contains(command.organizationId())) {
      throw new DomainValidationException(
          "El sub-evento debe estar en la misma sede del evento o dentro de ella");
    }
    event.attachTo(container);
    if (command.registrationMode() != null) {
      event.setRegistrationMode(command.registrationMode());
    }
    event.setTrack(blankToNull(command.track()));
    event.setRequiresContainerRegistration(
        Boolean.TRUE.equals(command.requiresContainerRegistration()));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void validateOrganizationExists(PartyId organizationId) {
    findOrganizationByIdQueryHandler
        .handle(new FindOrganizationByIdQuery(organizationId))
        .orElseThrow(
            () -> new NoSuchElementException("Organization not found: " + organizationId.value()));
  }

  private void validateSpeakersExist(CreateEventCommand command) {
    var found =
        findPeopleByIdsQueryHandler.handle(new FindPeopleByIdsQuery(command.speakerIds())).stream()
            .map(FindPersonResult::id)
            .toList();
    var missing = new HashSet<>(command.speakerIds());
    found.forEach(missing::remove);
    if (!missing.isEmpty()) {
      throw new NoSuchElementException(
          "Speakers not found: " + missing.stream().map(PartyId::value).toList());
    }
  }

  private void mapToModel(CreateEventCommand command, Event event) {
    event.setOrganization(entityManager.getReference(Organization.class, command.organizationId()));
    event.setAddress(command.address());
    event.setSpeakers(speakersOf(command));
    event.setDescription(command.description());
    event.setIsACourse(command.isACourse());
  }

  private List<Person> speakersOf(CreateEventCommand command) {
    return command.speakerIds().stream()
        .map(id -> entityManager.getReference(Person.class, id))
        .toList();
  }
}
