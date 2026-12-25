package org.ouracademy.ovejafiel.event.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQuery;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQueryHandler;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The schedule of a node, which comes from its events: the organization module knows none. */
@RestController
@AllArgsConstructor
@Tag(name = "events")
public class MeetingScheduleController {

  FindMeetingSchedulesQueryHandler findMeetingSchedulesQueryHandler;
  FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  AuthorizeQueryHandler authorizeQueryHandler;
  FeatureFlags featureFlags;

  /**
   * Gets the schedule of a node, built from its regular meetings that have not ended. Returns, for
   * each weekday from Monday to Sunday that has any, the meetings with their name, start and end
   * ({@code HH:mm} in {@code zone}), rule when not weekly and the slug of the shared page when
   * anyone with the link may open it; {@code others} holds the meetings with no fixed weekday. A
   * church with a single location and that location show the meetings of both. Needs {@code
   * org.read}; 404 when the node does not exist.
   *
   * @param id Id of the node: a church, location, group or ministry.
   */
  @GetMapping("organizations/{id}/schedule")
  public MeetingScheduleResult schedule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)) {
      throw new NoSuchElementException("Not found");
    }
    var node =
        findOrganizationByIdQueryHandler
            .handle(new FindOrganizationByIdQuery(new PartyId(id)))
            .orElseThrow(() -> new NoSuchElementException("Organization not found"));
    authorizeQueryHandler.handle(
        new AuthorizeQuery(jwt.getSubject(), node.id(), Permission.ORG_READ));
    return findMeetingSchedulesQueryHandler
        .handle(
            new FindMeetingSchedulesQuery(
                List.of(
                    new FindMeetingSchedulesQuery.Node(node.id(), node.type(), node.parentId())),
                false))
        .byNode()
        .get(node.id());
  }
}
