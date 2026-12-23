package org.ouracademy.ovejafiel.notification.command.notify;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.domain.NotificationChannel;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.springframework.stereotype.Component;

/** The bell: delivering is saving the notice, for the web app to read. */
@Component
@RequiredArgsConstructor
class AppChannelDelivery implements ChannelDelivery {

  private final NotificationRepository notificationRepository;
  private final Clock clock;

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.APP;
  }

  @Override
  public void deliver(NotifyCommand command) {
    notificationRepository.save(
        new Notification(
            command.type(),
            command.recipientId(),
            command.organizationId(),
            command.aboutPersonId(),
            command.data(),
            clock.instant()));
  }
}
