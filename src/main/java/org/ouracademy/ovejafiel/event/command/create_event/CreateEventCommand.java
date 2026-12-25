package org.ouracademy.ovejafiel.event.command.create_event;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.Recurrence;
import org.ouracademy.ovejafiel.event.domain.RegistrationMode;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * Creates a one-off event, or a series (when {@code recurrence} is set) with its first occurrences.
 * {@code timeZone} is the zone the series repeats in; it is ignored for a one-off event. With
 * {@code parentEventId} the event is created inside that container; {@code registrationMode} (null
 * means inherit) says how it is entered. {@code regularMeeting} puts the series on the schedule of
 * its node; only a repeating event that is not a course can.
 */
public record CreateEventCommand(
    String name,
    OffsetDateTime startTime,
    OffsetDateTime endTime,
    String address,
    String description,
    Boolean isACourse,
    PartyId organizationId,
    List<PartyId> speakerIds,
    Recurrence recurrence,
    ZoneId timeZone,
    EventId parentEventId,
    RegistrationMode registrationMode,
    String track,
    Boolean requiresContainerRegistration,
    Boolean regularMeeting) {

  public CreateEventCommand(
      String name,
      OffsetDateTime startTime,
      OffsetDateTime endTime,
      String address,
      String description,
      Boolean isACourse,
      PartyId organizationId,
      List<PartyId> speakerIds,
      Recurrence recurrence,
      ZoneId timeZone,
      EventId parentEventId,
      RegistrationMode registrationMode) {
    this(
        name,
        startTime,
        endTime,
        address,
        description,
        isACourse,
        organizationId,
        speakerIds,
        recurrence,
        timeZone,
        parentEventId,
        registrationMode,
        null,
        null,
        null);
  }
}
