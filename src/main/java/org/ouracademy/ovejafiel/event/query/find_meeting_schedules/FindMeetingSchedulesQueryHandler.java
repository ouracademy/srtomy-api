package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

/**
 * Builds the schedule of each node from its regular meetings that have not ended. A church with a
 * single location is that location (ADR 0016): both show the meetings of the two, when {@code
 * release_single_location} is on. Permissions and the {@code release_meeting_schedule} flag are the
 * caller's to check.
 */
public interface FindMeetingSchedulesQueryHandler {
  FindMeetingSchedulesResult handle(FindMeetingSchedulesQuery query);
}
