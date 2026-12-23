package org.ouracademy.ovejafiel.notification.command.mark_all_notifications_read;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQuery;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MarkAllNotificationsReadCommandHandlerImpl implements MarkAllNotificationsReadCommandHandler {

  private final NotificationRepository notificationRepository;
  private final FindUserBySubjectQueryHandler findUserBySubjectQueryHandler;
  private final Clock clock;

  @Override
  @Transactional
  public MarkAllNotificationsReadResult handle(MarkAllNotificationsReadCommand command) {
    var now = clock.instant();
    var marked =
        findUserBySubjectQueryHandler
            .handle(new FindUserBySubjectQuery(command.subject()))
            .map(
                user ->
                    notificationRepository.markAllRead(
                        user.id(), Notification.oldestKept(now), now))
            .orElse(0);
    return new MarkAllNotificationsReadResult(marked);
  }
}
