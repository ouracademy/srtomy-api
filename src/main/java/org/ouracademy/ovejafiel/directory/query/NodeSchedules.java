package org.ouracademy.ovejafiel.directory.query;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQuery;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQueryHandler;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Component;

/** The built schedules the directory and the public pages show instead of the free text. */
@Component
@RequiredArgsConstructor
public class NodeSchedules {

  private final FindMeetingSchedulesQueryHandler findMeetingSchedulesQueryHandler;
  private final FeatureFlags featureFlags;

  /** One per node, read at once; none while {@code release_meeting_schedule} is off. */
  public Map<PartyId, MeetingScheduleResult> of(List<Organization> nodes) {
    return of(nodes, false);
  }

  /** As shown to anyone: a node that is not public does not lend its meetings. Null when off. */
  public MeetingScheduleResult onPublicPage(Organization node) {
    return of(List.of(node), true).get(node.getId());
  }

  private Map<PartyId, MeetingScheduleResult> of(List<Organization> nodes, boolean publicPage) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)) {
      return Map.of();
    }
    return findMeetingSchedulesQueryHandler
        .handle(
            new FindMeetingSchedulesQuery(
                nodes.stream()
                    .map(
                        node ->
                            new FindMeetingSchedulesQuery.Node(
                                node.getId(),
                                node.getType(),
                                node.getParent() == null ? null : node.getParent().getId()))
                    .toList(),
                publicPage))
        .byNode();
  }
}
