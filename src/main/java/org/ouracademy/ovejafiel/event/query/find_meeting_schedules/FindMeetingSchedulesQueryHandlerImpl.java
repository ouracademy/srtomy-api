package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventSeries;
import org.ouracademy.ovejafiel.event.domain.EventSeriesId;
import org.ouracademy.ovejafiel.event.domain.GeneralAccess;
import org.ouracademy.ovejafiel.event.domain.MeetingSlot;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult.MeetingResult;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult.Placed;
import org.ouracademy.ovejafiel.event.repository.EventRepository;
import org.ouracademy.ovejafiel.event.repository.EventSeriesRepository;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQuery;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FindMeetingSchedulesQueryHandlerImpl implements FindMeetingSchedulesQueryHandler {

  private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

  private final EventSeriesRepository eventSeriesRepository;
  private final EventRepository eventRepository;
  private final FindSoleLocationQueryHandler findSoleLocationQueryHandler;
  private final FeatureFlags featureFlags;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public FindMeetingSchedulesResult handle(FindMeetingSchedulesQuery query) {
    var sources = sources(query.nodes());
    var now = ZonedDateTime.now(clock.withZone(ZoneId.of("UTC")));
    var series =
        eventSeriesRepository.findRegularMeetingsInForce(
            sources.values().stream().flatMap(List::stream).distinct().toList(), now);
    var next =
        series.isEmpty()
            ? Map.<EventSeriesId, Event>of()
            : eventRepository.findNextOfSeries(series, now).stream()
                .collect(toMap(e -> e.getSeries().getId(), Function.identity(), (a, b) -> a));
    var byOrganization = new HashMap<PartyId, List<Placed>>();
    for (var one : series) {
      byOrganization
          .computeIfAbsent(one.getOrganization().getId(), id -> new ArrayList<>())
          .add(placed(one, next.get(one.getId())));
    }
    return new FindMeetingSchedulesResult(
        sources.entrySet().stream()
            .collect(
                toMap(
                    Map.Entry::getKey,
                    node ->
                        MeetingScheduleResult.of(
                            node.getValue().stream()
                                .flatMap(id -> byOrganization.getOrDefault(id, List.of()).stream())
                                .toList()))));
  }

  /** For each node, the organizations whose meetings are on its schedule. */
  private Map<PartyId, List<PartyId>> sources(List<FindMeetingSchedulesQuery.Node> nodes) {
    var joinsChurch = featureFlags.isEnabled(FeatureFlagRegistry.SINGLE_LOCATION);
    var soleLocations = new HashMap<PartyId, PartyId>(); // church to location, null when several
    return nodes.stream()
        .collect(
            toMap(
                FindMeetingSchedulesQuery.Node::id,
                node -> {
                  var church =
                      node.type() == Organization.Type.CHURCH
                          ? node.id()
                          : node.type() == Organization.Type.LOCATION ? node.parentId() : null;
                  if (!joinsChurch || church == null) {
                    return List.of(node.id());
                  }
                  if (!soleLocations.containsKey(church)) {
                    soleLocations.put(church, soleLocationOf(church));
                  }
                  var location = soleLocations.get(church);
                  return location != null
                          && (node.id().equals(church) || node.id().equals(location))
                      ? List.of(church, location)
                      : List.of(node.id());
                }));
  }

  private PartyId soleLocationOf(PartyId church) {
    return findSoleLocationQueryHandler
        .handle(new FindSoleLocationQuery(church))
        .map(FindSoleLocationResult::locationId)
        .orElse(null);
  }

  private static Placed placed(EventSeries series, Event next) {
    var slot = MeetingSlot.of(series.getRecurrence(), series.getStartLocal().toLocalDate());
    var start = series.getStartLocal().toLocalTime();
    var open = next != null && next.getGeneralAccess() == GeneralAccess.ANYONE_WITH_LINK;
    return new Placed(
        slot.days(),
        new MeetingResult(
            series.getTitle(),
            HOUR.format(start),
            HOUR.format(start.plus(series.duration())),
            series.getTimeZone(),
            slot.rule(),
            open ? next.getShareSlug() : null));
  }
}
