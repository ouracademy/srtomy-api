package org.ouracademy.ovejafiel.notification.command.mark_notification_read;

import java.time.Clock;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQuery;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MarkNotificationReadCommandHandlerImpl implements MarkNotificationReadCommandHandler {

  private final NotificationRepository notificationRepository;
  private final FindUserBySubjectQueryHandler findUserBySubjectQueryHandler;
  private final Clock clock;

  @Override
  @Transactional
  public MarkNotificationReadResult handle(MarkNotificationReadCommand command) {
    var now = clock.instant();
    var notification =
        findUserBySubjectQueryHandler
            .handle(new FindUserBySubjectQuery(command.subject()))
            .flatMap(
                user ->
                    notificationRepository.findByIdAndRecipientIdAndCreatedAtGreaterThanEqual(
                        command.notificationId(), user.id(), Notification.oldestKept(now)))
            .orElseThrow(() -> new NoSuchElementException("Notification not found"));
    notification.markRead(now);
    return new MarkNotificationReadResult(notification.getId());
  }
}
