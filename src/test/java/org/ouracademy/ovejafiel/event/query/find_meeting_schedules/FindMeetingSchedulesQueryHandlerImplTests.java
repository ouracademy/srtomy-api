package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.event.domain.EventSeries;
import org.ouracademy.ovejafiel.event.domain.Recurrence;
import org.ouracademy.ovejafiel.event.domain.Recurrence.EndType;
import org.ouracademy.ovejafiel.event.domain.Recurrence.Frequency;
import org.ouracademy.ovejafiel.event.repository.EventRepository;
import org.ouracademy.ovejafiel.event.repository.EventSeriesRepository;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.FindOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQuery;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;

@ExtendWith(MockitoExtension.class)
class FindMeetingSchedulesQueryHandlerImplTests {

  @Mock EventSeriesRepository eventSeriesRepository;
  @Mock EventRepository eventRepository;
  @Mock FindSoleLocationQueryHandler findSoleLocationQueryHandler;
  @Mock FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  @Captor ArgumentCaptor<List<PartyId>> asked;

  final InMemoryFeatureFlags flags = new InMemoryFeatureFlags();
  final Organization church = organization(PartyId.generate(), "Iglesia", Organization.Type.CHURCH);
  final Organization location =
      organization(PartyId.generate(), "Sede", Organization.Type.LOCATION);
  FindMeetingSchedulesQueryHandlerImpl handler;

  @BeforeEach
  void setUp() {
    handler =
        new FindMeetingSchedulesQueryHandlerImpl(
            eventSeriesRepository,
            eventRepository,
            findSoleLocationQueryHandler,
            findOrganizationByIdQueryHandler,
            flags,
            Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void eachNodeGetsItsOwnMeetingsAndAnEmptyScheduleWhenItHasNone() {
    given(eventSeriesRepository.findRegularMeetingsInForce(any(), any()))
        .willReturn(List.of(sundayService(church)));

    var schedules = handle(false).byNode();

    assertThat(schedules.get(church.getId()).days()).extracting("day").containsExactly("Domingo");
    assertThat(schedules.get(location.getId()).days()).isEmpty();
  }

  @Test
  void theSoleLocationAndItsChurchShowTheMeetingsOfBoth() {
    singleLocation();
    given(eventSeriesRepository.findRegularMeetingsInForce(any(), any()))
        .willReturn(List.of(sundayService(church)));

    var schedules = handle(false).byNode();

    assertThat(schedules.get(location.getId()).days()).hasSize(1);
    verify(eventSeriesRepository).findRegularMeetingsInForce(asked.capture(), any());
    assertThat(asked.getValue()).containsExactlyInAnyOrder(church.getId(), location.getId());
  }

  @Test
  void onAPublicPageANodeThatIsNotPublicDoesNotLendItsMeetings() {
    singleLocation();
    given(findOrganizationByIdQueryHandler.handle(new FindOrganizationByIdQuery(location.getId())))
        .willReturn(Optional.of(withVisibility(location, MemberVisibility.LEADERS)));
    given(eventSeriesRepository.findRegularMeetingsInForce(any(), any())).willReturn(List.of());

    handler.handle(new FindMeetingSchedulesQuery(List.of(node(church, null)), true));

    verify(eventSeriesRepository).findRegularMeetingsInForce(asked.capture(), any());
    assertThat(asked.getValue()).containsExactly(church.getId());
  }

  private void singleLocation() {
    flags.set(FeatureFlagRegistry.SINGLE_LOCATION.key(), true);
    given(findSoleLocationQueryHandler.handle(new FindSoleLocationQuery(church.getId())))
        .willReturn(Optional.of(new FindSoleLocationResult(location.getId())));
  }

  private FindMeetingSchedulesResult handle(boolean publicPage) {
    return handler.handle(
        new FindMeetingSchedulesQuery(
            List.of(node(church, null), node(location, church)), publicPage));
  }

  private static FindMeetingSchedulesQuery.Node node(Organization node, Organization parent) {
    return new FindMeetingSchedulesQuery.Node(
        node.getId(), node.getType(), parent == null ? null : parent.getId());
  }

  private static FindOrganizationResult withVisibility(
      Organization node, MemberVisibility visibility) {
    node.setMemberVisibility(visibility);
    return FindOrganizationResult.from(node);
  }

  /** On Sunday the 6th of January 2030, every week. */
  private static EventSeries sundayService(Organization node) {
    var series =
        new EventSeries(
            "Culto",
            LocalDateTime.parse("2030-01-06T09:00"),
            Duration.ofHours(2),
            ZoneId.of("America/Lima"),
            Recurrence.of(Frequency.WEEKLY, 1, null, null, EndType.NEVER, null, null));
    series.setOrganization(node);
    return series;
  }
}
