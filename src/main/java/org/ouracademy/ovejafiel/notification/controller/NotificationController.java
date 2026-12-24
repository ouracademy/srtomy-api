package org.ouracademy.ovejafiel.notification.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.NoSuchElementException;
import java.util.UUID;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.notification.command.mark_all_notifications_read.MarkAllNotificationsReadCommand;
import org.ouracademy.ovejafiel.notification.command.mark_all_notifications_read.MarkAllNotificationsReadCommandHandler;
import org.ouracademy.ovejafiel.notification.command.mark_notification_read.MarkNotificationReadCommand;
import org.ouracademy.ovejafiel.notification.command.mark_notification_read.MarkNotificationReadCommandHandler;
import org.ouracademy.ovejafiel.notification.controller.dto.NotificationResponse;
import org.ouracademy.ovejafiel.notification.controller.dto.UnreadNotificationsResponse;
import org.ouracademy.ovejafiel.notification.domain.NotificationId;
import org.ouracademy.ovejafiel.notification.query.count_unread_notifications.CountUnreadNotificationsQuery;
import org.ouracademy.ovejafiel.notification.query.count_unread_notifications.CountUnreadNotificationsQueryHandler;
import org.ouracademy.ovejafiel.notification.query.list_notifications.ListNotificationsQuery;
import org.ouracademy.ovejafiel.notification.query.list_notifications.ListNotificationsQueryHandler;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The notices of the signed-in user: each one only ever sees and changes their own. */
@RestController
@RequestMapping("me/notifications")
@AllArgsConstructor
@Tag(name = "notifications")
public class NotificationController {

  ListNotificationsQueryHandler listNotificationsQueryHandler;
  CountUnreadNotificationsQueryHandler countUnreadNotificationsQueryHandler;
  MarkNotificationReadCommandHandler markNotificationReadCommandHandler;
  MarkAllNotificationsReadCommandHandler markAllNotificationsReadCommandHandler;
  FeatureFlags featureFlags;

  /**
   * Lists the signed-in user's notices of the last 90 days, newest first, each with its title,
   * text, date, whether it was read and the screen it links to. Answers 404 while notices are not
   * available.
   *
   * @param pageable Which page and how many per page; the order is always newest first.
   */
  @GetMapping
  public Page<NotificationResponse> list(
      @AuthenticationPrincipal Jwt jwt, @ParameterObject Pageable pageable) {
    requireAvailable();
    return listNotificationsQueryHandler
        .handle(new ListNotificationsQuery(jwt.getSubject(), pageable))
        .notifications()
        .map(NotificationResponse::from);
  }

  /**
   * Counts the signed-in user's unread notices of the last 90 days. Answers 404 while notices are
   * not available.
   */
  @GetMapping("unread-count")
  public UnreadNotificationsResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
    requireAvailable();
    return new UnreadNotificationsResponse(
        countUnreadNotificationsQueryHandler
            .handle(new CountUnreadNotificationsQuery(jwt.getSubject()))
            .count());
  }

  /**
   * Marks one notice of the signed-in user as read; marking it again changes nothing. Answers 404
   * if the user has no such notice or notices are not available.
   *
   * @param id Id of the notice, from the list of notices.
   */
  @PostMapping("{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    requireAvailable();
    markNotificationReadCommandHandler.handle(
        new MarkNotificationReadCommand(jwt.getSubject(), new NotificationId(id)));
  }

  /**
   * Marks every notice of the signed-in user as read. Answers 404 while notices are not available.
   */
  @PostMapping("read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void markAllRead(@AuthenticationPrincipal Jwt jwt) {
    requireAvailable();
    markAllNotificationsReadCommandHandler.handle(
        new MarkAllNotificationsReadCommand(jwt.getSubject()));
  }

  private void requireAvailable() {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.NOTIFICATIONS)) {
      throw new NoSuchElementException("Notifications are not available");
    }
  }
}
