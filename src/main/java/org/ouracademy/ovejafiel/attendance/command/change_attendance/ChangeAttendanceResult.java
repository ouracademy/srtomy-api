package org.ouracademy.ovejafiel.attendance.command.change_attendance;

import java.util.List;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/** The attendees of the event after the change. */
public record ChangeAttendanceResult(EventId eventId, List<PartyId> personIds) {}
