package org.ouracademy.ovejafiel.notification.query.count_unread_notifications;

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
class CountUnreadNotificationsQueryHandlerImpl implements CountUnreadNotificationsQueryHandler {

  private final NotificationRepository notificationRepository;
  private final FindUserBySubjectQueryHandler findUserBySubjectQueryHandler;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public CountUnreadNotificationsResult handle(CountUnreadNotificationsQuery query) {
    var count =
        findUserBySubjectQueryHandler
            .handle(new FindUserBySubjectQuery(query.subject()))
            .map(
                user ->
                    notificationRepository
                        .countByRecipientIdAndReadAtIsNullAndCreatedAtGreaterThanEqual(
                            user.id(), Notification.oldestKept(clock.instant())))
            .orElse(0L);
    return new CountUnreadNotificationsResult(count);
  }
}
