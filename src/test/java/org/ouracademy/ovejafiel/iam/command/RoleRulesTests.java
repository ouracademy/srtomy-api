package org.ouracademy.ovejafiel.iam.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.iam.domain.IamRoleId;
import org.ouracademy.ovejafiel.iam.repository.IamRoleRepository;
import org.ouracademy.ovejafiel.iam.repository.RoleBindingRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class RoleRulesTests {

  @Mock IamRoleRepository iamRoleRepository;
  @Mock RoleBindingRepository roleBindingRepository;
  @InjectMocks RoleRules rules;

  PartyId church = PartyId.generate();

  @Test
  @DisplayName("los permisos repetidos se guardan una vez")
  void permissionsAreDeduplicated() {
    when(roleBindingRepository.findPermissions(any(), any()))
        .thenReturn(List.of("org.read", "events.read"));

    assertThat(rules.requirePermissions("me", church, List.of("org.read", "org.read")))
        .containsExactly("org.read");
  }

  @Nested
  @Story(value = "Accesos › Cargos y permisos", issue = 118)
  class AcceptanceCriteria {

    @Test
    @DisplayName("una lista de permisos vacía o con uno que no existe se rechaza")
    void emptyOrUnknownPermissionsAreRejected() {
      assertThatThrownBy(() -> rules.requirePermissions("me", church, List.of()))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> rules.requirePermissions("me", church, null))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> rules.requirePermissions("me", church, List.of("org.fly")))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("org.fly");
    }

    @Test
    @DisplayName("nadie crea o edita un nivel con permisos que no tiene")
    void permissionsTheEditorLacksAreDenied() {
      when(roleBindingRepository.findPermissions(any(), any())).thenReturn(List.of("org.read"));

      assertThatThrownBy(() -> rules.requirePermissions("me", church, List.of("events.write")))
          .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("el nombre se guarda sin espacios de más y no puede repetirse")
    void theNameIsTrimmedAndMustBeFree() {
      var id = IamRoleId.generate();
      when(iamRoleRepository.nameTaken(church, "Tesorero", id)).thenReturn(false);
      when(iamRoleRepository.nameTaken(church, "Líder", id)).thenReturn(true);

      assertThat(rules.requireAvailableName(church, "  Tesorero ", id)).isEqualTo("Tesorero");
      assertThatThrownBy(() -> rules.requireAvailableName(church, "Líder", id))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> rules.requireAvailableName(church, "  ", id))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> rules.requireAvailableName(church, null, id))
          .isInstanceOf(DomainValidationException.class);
    }
  }
}
