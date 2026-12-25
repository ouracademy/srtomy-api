package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import java.util.List;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * The schedules of several nodes at once. For a public page, only nodes that are public lend their
 * meetings to another.
 */
public record FindMeetingSchedulesQuery(List<Node> nodes, boolean publicPage) {

  /** A node as its caller already knows it; {@code parentId} is null for a church. */
  public record Node(PartyId id, Organization.Type type, PartyId parentId) {}
}
