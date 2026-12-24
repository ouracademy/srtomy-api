package org.ouracademy.ovejafiel.notification.command.purge_old_notifications;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class PurgeOldNotificationsCommandHandlerImpl implements PurgeOldNotificationsCommandHandler {

  private final NotificationRepository notificationRepository;
  private final Clock clock;

  @Override
  @Transactional
  public PurgeOldNotificationsResult handle(PurgeOldNotificationsCommand command) {
    return new PurgeOldNotificationsResult(
        notificationRepository.deleteCreatedBefore(Notification.oldestKept(clock.instant())));
  }
}
