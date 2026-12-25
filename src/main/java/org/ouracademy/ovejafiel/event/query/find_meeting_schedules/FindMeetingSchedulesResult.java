package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import java.util.Map;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/** One entry for every node asked for, empty when it has no meetings. */
public record FindMeetingSchedulesResult(Map<PartyId, MeetingScheduleResult> byNode) {}
