package org.ouracademy.ovejafiel.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.AccessibleOrganizationResult;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.FindAccessibleOrganizationsQuery;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.FindAccessibleOrganizationsQueryHandler;
import org.ouracademy.ovejafiel.iam.query.get_effective_permissions.EffectivePermissionsResult;
import org.ouracademy.ovejafiel.iam.query.get_effective_permissions.GetEffectivePermissionsQuery;
import org.ouracademy.ovejafiel.iam.query.get_effective_permissions.GetEffectivePermissionsQueryHandler;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQuery;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQueryHandler;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsResult;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQuery;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommand;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserCommandHandler;
import org.ouracademy.ovejafiel.user.command.sync_current_user.SyncCurrentUserResult;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.ouracademy.ovejafiel.user.query.UserResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(MeController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class})
class MeControllerTests {

  @Autowired MockMvcTester mvc;
  @Autowired JwtEncoder jwtEncoder;

  @MockitoBean SyncCurrentUserCommandHandler syncCurrentUserCommandHandler;
  @MockitoBean FindAccessibleOrganizationsQueryHandler findAccessibleOrganizationsQueryHandler;
  @MockitoBean GetEffectivePermissionsQueryHandler getEffectivePermissionsQueryHandler;

  @MockitoBean CountLocationsQueryHandler countLocationsQueryHandler;
  @MockitoBean FindChurchOfOrganizationQueryHandler findChurchOfOrganizationQueryHandler;
  @MockitoBean FindSoleLocationQueryHandler findSoleLocationQueryHandler;
  @MockitoBean FeatureFlags featureFlags;

  String bearer() {
    return "Bearer " + TestSecurityConfig.validToken(jwtEncoder);
  }

  @Nested
  @Story(value = "Accesos › Identidad y permisos", issue = 117)
  class AcceptanceCriteria {

    @Test
    @DisplayName("la primera vez se registra el usuario con los datos de su token")
    void meRegistersTheUserFromTheToken() {
      var id = UserId.generate();
      given(
              syncCurrentUserCommandHandler.handle(
                  new SyncCurrentUserCommand("test-user", null, false)))
          .willReturn(
              new SyncCurrentUserResult(new UserResult(id, "test-user", null, false), true));

      assertThat(mvc.get().uri("/v1/me").header("Authorization", bearer()))
          .hasStatusOk()
          .bodyJson()
          .extractingPath("$.id")
          .isEqualTo(id.value().toString());
    }

    @Test
    @DisplayName("los nodos del usuario llegan con su padre y sus niveles")
    void organizationsListsTheNodesWithTheirParentAndRoles() {
      var church = PartyId.generate();
      var location = PartyId.generate();
      given(
              findAccessibleOrganizationsQueryHandler.handle(
                  new FindAccessibleOrganizationsQuery("test-user")))
          .willReturn(
              List.of(
                  new AccessibleOrganizationResult(
                      church,
                      "Iglesia",
                      Organization.Type.CHURCH,
                      null,
                      true,
                      List.of("Propietario")),
                  new AccessibleOrganizationResult(
                      location, "Sede", Organization.Type.LOCATION, church, true, List.of())));

      var body =
          assertThat(mvc.get().uri("/v1/me/organizations").header("Authorization", bearer()))
              .hasStatusOk()
              .bodyJson();
      body.extractingPath("$[0].roles[0]").isEqualTo("Propietario");
      body.extractingPath("$[1].parentId").isEqualTo(church.value().toString());
    }
  }

  @Test
  void organizationsCountsTheLocationsOnlyOnTheChurchRow() {
    var church = PartyId.generate();
    var location = PartyId.generate();
    singleLocationIsOn();
    given(
            findAccessibleOrganizationsQueryHandler.handle(
                new FindAccessibleOrganizationsQuery("test-user")))
        .willReturn(
            List.of(
                new AccessibleOrganizationResult(
                    church, "Iglesia", Organization.Type.CHURCH, null, true, List.of()),
                new AccessibleOrganizationResult(
                    location, "Sede", Organization.Type.LOCATION, church, true, List.of())));
    given(countLocationsQueryHandler.handle(new CountLocationsQuery(church)))
        .willReturn(new CountLocationsResult(2));

    var body =
        assertThat(mvc.get().uri("/v1/me/organizations").header("Authorization", bearer()))
            .hasStatusOk()
            .bodyJson();
    body.extractingPath("$[0].locationCount").isEqualTo(2);
    body.doesNotHavePath("$[1].locationCount");
  }

  @Test
  void permissionsOnTheSoleLocationLeaveOutDeletingWithoutItOnTheChurch() {
    var church = PartyId.generate();
    var location = PartyId.generate();
    soleLocationOf(church, location);
    permissionsOn(location, Permission.MEMBERS_WRITE, Permission.MEMBERS_DELETE);
    permissionsOn(church);

    assertThat(permissionsOf(location))
        .hasStatusOk()
        .bodyText()
        .contains("members.write")
        .doesNotContain("members.delete");
  }

  @Test
  void permissionsOnTheSoleLocationKeepDeletingWithItOnTheChurch() {
    var church = PartyId.generate();
    var location = PartyId.generate();
    soleLocationOf(church, location);
    permissionsOn(location, Permission.MEMBERS_DELETE);
    permissionsOn(church, Permission.MEMBERS_DELETE);

    assertThat(permissionsOf(location)).hasStatusOk().bodyText().contains("members.delete");
  }

  private void singleLocationIsOn() {
    given(featureFlags.isEnabled(FeatureFlagRegistry.SINGLE_LOCATION)).willReturn(true);
  }

  private void soleLocationOf(PartyId church, PartyId location) {
    singleLocationIsOn();
    given(findChurchOfOrganizationQueryHandler.handle(new FindChurchOfOrganizationQuery(location)))
        .willReturn(Optional.of(new FindChurchOfOrganizationResult(church)));
    given(findSoleLocationQueryHandler.handle(new FindSoleLocationQuery(church)))
        .willReturn(Optional.of(new FindSoleLocationResult(location)));
  }

  private void permissionsOn(PartyId node, Permission... permissions) {
    var held = EnumSet.noneOf(Permission.class);
    Collections.addAll(held, permissions);
    given(
            getEffectivePermissionsQueryHandler.handle(
                new GetEffectivePermissionsQuery("test-user", node)))
        .willReturn(new EffectivePermissionsResult(held));
  }

  private MvcTestResult permissionsOf(PartyId node) {
    return mvc.get()
        .uri("/v1/me/permissions?organizationId=" + node.value())
        .header("Authorization", bearer())
        .exchange();
  }

  @Test
  @DisplayName("los permisos llegan con su nombre público")
  void permissionsAreReturnedAsTheirWireValues() {
    var node = PartyId.generate();
    given(
            getEffectivePermissionsQueryHandler.handle(
                new GetEffectivePermissionsQuery("test-user", node)))
        .willReturn(
            new EffectivePermissionsResult(
                EnumSet.of(Permission.ORG_READ, Permission.MEMBERS_WRITE)));

    assertThat(
            mvc.get()
                .uri("/v1/me/permissions?organizationId=" + node.value())
                .header("Authorization", bearer()))
        .hasStatusOk()
        .bodyText()
        .contains("org.read", "members.write");
  }
}
