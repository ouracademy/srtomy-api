package org.ouracademy.ovejafiel.notification.command.mark_notification_read;

import org.ouracademy.ovejafiel.notification.domain.NotificationId;

public record MarkNotificationReadCommand(String subject, NotificationId notificationId) {}
