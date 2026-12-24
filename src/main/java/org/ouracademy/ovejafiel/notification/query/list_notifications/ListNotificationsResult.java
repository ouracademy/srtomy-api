package org.ouracademy.ovejafiel.notification.query.list_notifications;

import org.springframework.data.domain.Page;

public record ListNotificationsResult(Page<NotificationResult> notifications) {}
