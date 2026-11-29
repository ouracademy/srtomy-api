package org.ouracademy.ovejafiel.invitation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.ouracademy.ovejafiel.invitation.InvitationFixtures.invitation;
import static org.ouracademy.ovejafiel.invitation.InvitationFixtures.organization;
import static org.ouracademy.ovejafiel.invitation.InvitationFixtures.user;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;

class InvitationTests {

  LocalDateTime now = LocalDateTime.of(2026, 10, 24, 12, 0);

  Invitation pending(LocalDateTime expiresAt) {
    return invitation(
        "Beto@Example.org",
        organization(PartyId.generate(), "Sede"),
        null,
        null,
        user("auth0|a", "a@x.org"),
        expiresAt);
  }

  @Nested
  @Story(value = "Accesos › Invitaciones", issue = 120)
  class AcceptanceCriteria {

    @Test
    @DisplayName("una invitación pendiente pasada su fecha está vencida")
    void aPendingInvitationPastItsDeadlineIsExpired() {
      assertThat(pending(now.plusDays(1)).effectiveStatus(now)).isEqualTo(InvitationStatus.PENDING);
      assertThat(pending(now).effectiveStatus(now)).isEqualTo(InvitationStatus.EXPIRED);
      assertThat(pending(now.minusDays(1)).effectiveStatus(now))
          .isEqualTo(InvitationStatus.EXPIRED);
    }

    @Test
    @DisplayName("solo una invitación pendiente se puede aceptar")
    void onlyAPendingInvitationCanBeAccepted() {
      assertThatCode(() -> pending(now.plusDays(1)).requireAcceptable(now))
          .doesNotThrowAnyException();
      assertThatThrownBy(() -> pending(now.minusDays(1)).requireAcceptable(now))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("venció");

      var accepted = pending(now.plusDays(1));
      accepted.accept(user("auth0|b", "b@x.org"));
      assertThatThrownBy(() -> accepted.requireAcceptable(now))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("aceptada");

      var revoked = pending(now.plusDays(1));
      revoked.revoke();
      assertThatThrownBy(() -> revoked.requireAcceptable(now))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("cancelada");
    }

    @Test
    @DisplayName("una invitación que no está pendiente no se acepta de nuevo")
    void anInvitationThatIsNotPendingCannotBeAcceptedAgain() {
      var bob = user("auth0|b", "b@x.org");
      var accepted = pending(now.plusDays(1));
      accepted.accept(bob);
      var revoked = pending(now.plusDays(1));
      revoked.revoke();

      assertThatIllegalStateException().isThrownBy(() -> accepted.accept(bob));
      assertThatIllegalStateException().isThrownBy(() -> revoked.accept(bob));
      assertThat(accepted.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
      assertThat(revoked.getStatus()).isEqualTo(InvitationStatus.REVOKED);
    }

    @Test
    @DisplayName("revocar una invitación aceptada no cambia nada")
    void revokingAnAcceptedInvitationChangesNothing() {
      var invitation = pending(now.plusDays(1));
      invitation.accept(user("auth0|b", "b@x.org"));

      invitation.revoke();

      assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    }

    @Test
    @DisplayName("el correo se compara sin importar mayúsculas ni espacios")
    void theEmailIsComparedIgnoringCaseAndSpaces() {
      var invitation = pending(now);

      assertThat(invitation.isFor("beto@example.org ")).isTrue();
      assertThat(invitation.isFor("other@example.org")).isFalse();
      assertThat(invitation.isFor(null)).isFalse();
    }
  }

  @Test
  @DisplayName("aceptar guarda quién lo hizo")
  void acceptingRecordsWhoDidIt() {
    var invitation = pending(now.plusDays(1));
    var bob = user("auth0|b", "b@x.org");

    invitation.accept(bob);

    assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(invitation.getAcceptedBy()).isSameAs(bob);
  }

  @Test
  @DisplayName("revocar dos veces no cambia nada")
  void revokingTwiceChangesNothing() {
    var invitation = pending(now.plusDays(1));
    invitation.revoke();

    invitation.revoke();

    assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.REVOKED);
  }
}
