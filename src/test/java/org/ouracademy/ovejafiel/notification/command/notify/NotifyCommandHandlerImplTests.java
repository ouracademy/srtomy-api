package org.ouracademy.ovejafiel.notification.command.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.notification.domain.NotificationChannel;
import org.ouracademy.ovejafiel.notification.domain.NotificationType;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;
import org.ouracademy.ovejafiel.user.domain.UserId;

@Story(value = "Notificaciones › Centro de avisos", issue = 249)
class NotifyCommandHandlerImplTests {

  ChannelDelivery app = channel(NotificationChannel.APP);
  ChannelDelivery email = channel(NotificationChannel.EMAIL);
  ChannelDelivery whatsApp = channel(NotificationChannel.WHATSAPP);
  InMemoryFeatureFlags flags = new InMemoryFeatureFlags();
  NotifyCommandHandlerImpl handler =
      new NotifyCommandHandlerImpl(List.of(app, email, whatsApp), flags);

  NotifyCommand command =
      new NotifyCommand(
          NotificationType.INVITATION_ACCEPTED,
          UserId.generate(),
          PartyId.generate(),
          PartyId.generate(),
          Map.of());

  static ChannelDelivery channel(NotificationChannel channel) {
    var delivery = mock(ChannelDelivery.class);
    when(delivery.channel()).thenReturn(channel);
    return delivery;
  }

  @Test
  @DisplayName("un canal «próximamente» nunca se llama")
  void aComingSoonChannelIsNeverCalled() {
    flags.set(FeatureFlagRegistry.NOTIFICATIONS.key(), true);

    var result = handler.handle(command);

    assertThat(result.delivered()).containsExactly(NotificationChannel.APP);
    verify(app).deliver(command);
    verify(email, never()).deliver(any());
    verify(whatsApp, never()).deliver(any());
  }

  @Test
  @DisplayName("con la función apagada no se entrega nada")
  void nothingIsDeliveredWithTheFlagOff() {
    var result = handler.handle(command);

    assertThat(result.delivered()).isEmpty();
    verify(app, never()).deliver(any());
  }
}
