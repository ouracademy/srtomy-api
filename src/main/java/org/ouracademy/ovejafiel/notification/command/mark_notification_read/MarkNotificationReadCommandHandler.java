package org.ouracademy.ovejafiel.notification.command.mark_notification_read;

public interface MarkNotificationReadCommandHandler {
  /** Fails with not found for a notice that is not of the user, or is no longer listed. */
  MarkNotificationReadResult handle(MarkNotificationReadCommand command);
}
