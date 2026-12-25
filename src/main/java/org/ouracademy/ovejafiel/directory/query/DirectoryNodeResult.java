package org.ouracademy.ovejafiel.directory.query;

import java.util.List;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * The basic information of a node, which the church directory always shows: its name, what it is,
 * when it meets and who leads it. {@code memberVisibility} says who sees its people.
 */
public record DirectoryNodeResult(
    PartyId id,
    String name,
    Organization.Type type,
    PartyId parentId,
    String description,
    String schedule,
    MemberVisibility memberVisibility,
    List<String> team,
    MeetingScheduleResult meetingSchedule) {

  /** With a {@code meetingSchedule} the free-text schedule is left empty. */
  public static DirectoryNodeResult of(
      Organization node, List<String> team, MeetingScheduleResult meetingSchedule) {
    return new DirectoryNodeResult(
        node.getId(),
        node.getName(),
        node.getType(),
        node.getParent() == null ? null : node.getParent().getId(),
        node.getDescription(),
        meetingSchedule == null ? node.getSchedule() : null,
        node.getMemberVisibility(),
        team,
        meetingSchedule);
  }
}
