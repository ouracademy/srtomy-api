package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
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
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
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
  private final FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  private final FeatureFlags featureFlags;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public FindMeetingSchedulesResult handle(FindMeetingSchedulesQuery query) {
    var sources = sources(query);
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
    // Soonest date first: of two that read the same, its link is the one shown.
    var soonestFirst =
        series.stream()
            .sorted(
                Comparator.comparing(
                    (EventSeries one) -> startOf(next.get(one.getId())),
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    for (var one : soonestFirst) {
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
  private Map<PartyId, List<PartyId>> sources(FindMeetingSchedulesQuery query) {
    var joinsChurch = featureFlags.isEnabled(FeatureFlagRegistry.SINGLE_LOCATION);
    var soleLocations = new HashMap<PartyId, Optional<PartyId>>();
    return query.nodes().stream()
        .collect(
            toMap(
                FindMeetingSchedulesQuery.Node::id,
                node -> {
                  var church = churchOf(node);
                  if (!joinsChurch || church == null) {
                    return List.of(node.id());
                  }
                  var location = soleLocations.computeIfAbsent(church, this::soleLocationOf);
                  if (location.isEmpty()
                      || !(node.id().equals(church) || node.id().equals(location.get()))) {
                    return List.of(node.id());
                  }
                  return Stream.of(church, location.get())
                      .filter(id -> !query.publicPage() || id.equals(node.id()) || isPublic(id))
                      .toList();
                }));
  }

  /** The church a church or a location belongs to; null for a group or ministry. */
  private static PartyId churchOf(FindMeetingSchedulesQuery.Node node) {
    return switch (node.type()) {
      case CHURCH -> node.id();
      case LOCATION -> node.parentId();
      case GROUP, MINISTRY -> null;
    };
  }

  private boolean isPublic(PartyId id) {
    return findOrganizationByIdQueryHandler
        .handle(new FindOrganizationByIdQuery(id))
        .filter(node -> node.memberVisibility() == MemberVisibility.PUBLIC)
        .isPresent();
  }

  private Optional<PartyId> soleLocationOf(PartyId church) {
    return findSoleLocationQueryHandler
        .handle(new FindSoleLocationQuery(church))
        .map(FindSoleLocationResult::locationId);
  }

  private static Instant startOf(Event event) {
    return event == null ? null : event.getStart().toInstant();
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
