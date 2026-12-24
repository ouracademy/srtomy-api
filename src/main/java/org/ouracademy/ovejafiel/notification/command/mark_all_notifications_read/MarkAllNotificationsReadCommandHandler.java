package org.ouracademy.ovejafiel.notification.command.mark_all_notifications_read;

public interface MarkAllNotificationsReadCommandHandler {
  MarkAllNotificationsReadResult handle(MarkAllNotificationsReadCommand command);
}
