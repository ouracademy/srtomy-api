package org.ouracademy.ovejafiel.iam.command;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.iam.repository.RoleBindingRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
@Story(value = "Accesos › Cargos y permisos", issue = 118)
class GrantRulesTests {

  @Mock RoleBindingRepository roleBindingRepository;
  @InjectMocks GrantRules rules;

  PartyId node = PartyId.generate();

  @Test
  @DisplayName("quien tiene un nivel puede otorgarlo")
  void aRoleTheCallerHoldsCanBeGranted() {
    when(roleBindingRepository.holdsRole(any(), any(), any())).thenReturn(true);

    assertThatCode(
            () ->
                rules.requireCanGrant(
                    "me", PredefinedRoles.LEADER, List.of("org.read", "iam.manage"), node))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("quien ya tiene todos los permisos de un nivel puede otorgarlo")
  void aRoleWhosePermissionsTheCallerAlreadyHasCanBeGranted() {
    when(roleBindingRepository.findPermissions(any(), any()))
        .thenReturn(List.of("org.read", "events.read", "iam.manage"));

    assertThatCode(
            () ->
                rules.requireCanGrant(
                    "me", PredefinedRoles.MEMBER, List.of("org.read", "events.read"), node))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("un nivel con permisos que quien otorga no tiene se rechaza")
  void aRoleWithPermissionsTheCallerLacksIsDenied() {
    when(roleBindingRepository.findPermissions(any(), any())).thenReturn(List.of("org.read"));

    assertThatThrownBy(
            () ->
                rules.requireCanGrant(
                    "me", PredefinedRoles.MEMBER, List.of("org.read", "events.read"), node))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("solo un Propietario da o quita Propietario")
  void ownerCanOnlyBeGrantedOrRevokedByAnOwner() {
    when(roleBindingRepository.holdsRole(any(), any(), any())).thenReturn(false);

    assertThatThrownBy(() -> rules.requireCanGrant("me", PredefinedRoles.OWNER, List.of(), node))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> rules.requireCanRevoke("me", PredefinedRoles.OWNER, node))
        .isInstanceOf(AccessDeniedException.class);

    when(roleBindingRepository.holdsRole(any(), any(), any())).thenReturn(true);
    assertThatCode(() -> rules.requireCanGrant("me", PredefinedRoles.OWNER, List.of(), node))
        .doesNotThrowAnyException();
    assertThatCode(() -> rules.requireCanRevoke("me", PredefinedRoles.OWNER, node))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("quitar cualquier otro nivel no pide nada más")
  void revokingAnyOtherRoleNeedsNothingExtra() {
    assertThatCode(() -> rules.requireCanRevoke("me", PredefinedRoles.LEADER, node))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("los permisos que uno tiene se pueden dar con un cargo")
  void permissionsTheCallerHoldsCanBeHandedOutThroughAPosition() {
    when(roleBindingRepository.findPermissions(any(), any()))
        .thenReturn(List.of("org.read", "events.read", "iam.manage"));

    assertThatCode(() -> rules.requireHoldsAll("me", List.of("org.read", "events.read"), node))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("los permisos que uno no tiene no se pueden dar")
  void permissionsTheCallerLacksCannotBeHandedOut() {
    when(roleBindingRepository.findPermissions(any(), any())).thenReturn(List.of("org.read"));

    assertThatThrownBy(() -> rules.requireHoldsAll("me", List.of("org.read", "iam.manage"), node))
        .isInstanceOf(AccessDeniedException.class);
  }
}
