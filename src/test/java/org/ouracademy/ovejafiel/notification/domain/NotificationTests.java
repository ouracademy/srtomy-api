package org.ouracademy.ovejafiel.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.domain.UserId;

class NotificationTests {

  static final Instant CREATED = Instant.parse("2026-01-10T12:00:00Z");

  Notification notification =
      new Notification(
          NotificationType.INVITATION_ACCEPTED,
          UserId.generate(),
          PartyId.generate(),
          PartyId.generate(),
          Map.of(),
          CREATED);

  @Test
  void markingItReadAgainKeepsTheFirstDate() {
    notification.markRead(CREATED.plusSeconds(60));
    notification.markRead(CREATED.plusSeconds(120));

    assertThat(notification.getReadAt()).isEqualTo(CREATED.plusSeconds(60));
  }

  @Test
  void theTextNamesThePersonAndTheNode() {
    var type = NotificationType.INVITATION_ACCEPTED;

    assertThat(type.text("Ana Ruiz", "Jóvenes"))
        .isEqualTo("Ana Ruiz aceptó tu invitación a Jóvenes");
    assertThat(type.text(null, "Jóvenes")).isEqualTo("Alguien aceptó tu invitación a Jóvenes");
    assertThat(type.text("Ana Ruiz", null)).isEqualTo("Ana Ruiz aceptó tu invitación");
  }
}
