package org.ouracademy.ovejafiel.attendance.command.change_attendance;

import java.util.List;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * Marks {@code present} as present and takes {@code absent} off the attendee list of an event,
 * leaving everybody else as they were.
 */
public record ChangeAttendanceCommand(
    EventId eventId, List<PartyId> present, List<PartyId> absent) {}
