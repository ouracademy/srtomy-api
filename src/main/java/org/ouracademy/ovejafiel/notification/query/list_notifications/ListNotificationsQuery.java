package org.ouracademy.ovejafiel.notification.query.list_notifications;

import org.springframework.data.domain.Pageable;

public record ListNotificationsQuery(String subject, Pageable pageable) {}
