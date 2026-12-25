package org.ouracademy.ovejafiel.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQuery;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesQueryHandler;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.FindMeetingSchedulesResult;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.FindOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(MeetingScheduleController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class})
class MeetingScheduleControllerTests {

  @Autowired MockMvcTester mvc;
  @Autowired JwtEncoder jwtEncoder;

  @MockitoBean FeatureFlags featureFlags;
  @MockitoBean FindMeetingSchedulesQueryHandler findMeetingSchedulesQueryHandler;
  @MockitoBean FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  @MockitoBean AuthorizeQueryHandler authorizeQueryHandler;

  final PartyId id = PartyId.generate();

  @BeforeEach
  void theFunctionIsOnAndTheNodeExists() {
    given(featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)).willReturn(true);
    given(findOrganizationByIdQueryHandler.handle(new FindOrganizationByIdQuery(id)))
        .willReturn(
            Optional.of(
                FindOrganizationResult.from(
                    organization(id, "Iglesia", Organization.Type.CHURCH))));
  }

  @Test
  void theScheduleOfTheNodeIsReturned() {
    var meeting =
        new MeetingScheduleResult.MeetingResult(
            "Culto", "09:00", "11:00", "America/Lima", null, null);
    var schedule =
        new MeetingScheduleResult(
            List.of(new MeetingScheduleResult.DayResult("Domingo", List.of(meeting))), List.of());
    given(
            findMeetingSchedulesQueryHandler.handle(
                new FindMeetingSchedulesQuery(
                    List.of(new FindMeetingSchedulesQuery.Node(id, Organization.Type.CHURCH, null)),
                    false)))
        .willReturn(new FindMeetingSchedulesResult(Map.of(id, schedule)));

    assertThat(get(id.value()))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.days[0].meetings[0].name")
        .isEqualTo("Culto");
  }

  @Test
  void withoutOrgReadOnTheNodeItIsForbidden() {
    given(authorizeQueryHandler.handle(any(AuthorizeQuery.class)))
        .willThrow(new AccessDeniedException("no"));

    assertThat(get(id.value())).hasStatus(403);
    verify(authorizeQueryHandler).handle(new AuthorizeQuery("test-user", id, Permission.ORG_READ));
    verifyNoInteractions(findMeetingSchedulesQueryHandler);
  }

  @Test
  void aNodeThatDoesNotExistIsNotFound() {
    assertThat(get(UUID.randomUUID())).hasStatus(404);
  }

  @Test
  void withTheFunctionOffItIsNotFound() {
    given(featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)).willReturn(false);

    assertThat(get(id.value())).hasStatus(404);
  }

  private MvcTestResult get(UUID node) {
    return mvc.get()
        .uri("/v1/organizations/{id}/schedule", node)
        .header("Authorization", "Bearer " + TestSecurityConfig.validToken(jwtEncoder))
        .exchange();
  }
}
