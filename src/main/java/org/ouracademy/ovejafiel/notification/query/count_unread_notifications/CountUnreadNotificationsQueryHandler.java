package org.ouracademy.ovejafiel.notification.query.count_unread_notifications;

public interface CountUnreadNotificationsQueryHandler {
  CountUnreadNotificationsResult handle(CountUnreadNotificationsQuery query);
}
