package org.ouracademy.ovejafiel.notification.command.purge_old_notifications;

public interface PurgeOldNotificationsCommandHandler {
  PurgeOldNotificationsResult handle(PurgeOldNotificationsCommand command);
}
