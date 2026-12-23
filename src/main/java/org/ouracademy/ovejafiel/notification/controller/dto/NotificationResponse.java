package org.ouracademy.ovejafiel.notification.controller.dto;

import java.time.Instant;
import java.util.UUID;
import org.ouracademy.ovejafiel.notification.query.list_notifications.NotificationResult;

/**
 * A notice of the signed-in user.
 *
 * @param id Id of the notice, to mark it as read.
 * @param type What kind of notice it is, such as {@code INVITATION_ACCEPTED}.
 * @param title Short title, in Spanish, ready to show.
 * @param text What happened, in Spanish, ready to show.
 * @param createdAt When it happened.
 * @param read Whether the user already read it.
 * @param target What the notice is about, to link to it.
 */
public record NotificationResponse(
    UUID id,
    String type,
    String title,
    String text,
    Instant createdAt,
    boolean read,
    Target target) {

  /**
   * The screen a notice links to.
   *
   * @param screen {@code PERSON} (the record of a person in a node) or {@code ORGANIZATION} (the
   *     node).
   * @param organizationId Id of the node.
   * @param personId Id of the person, only for {@code PERSON}.
   */
  public record Target(String screen, UUID organizationId, UUID personId) {}

  public static NotificationResponse from(NotificationResult result) {
    var target = result.target();
    return new NotificationResponse(
        result.id().value(),
        result.type().name(),
        result.title(),
        result.text(),
        result.createdAt(),
        result.read(),
        new Target(
            target.screen().name(),
            target.organizationId().value(),
            target.personId() == null ? null : target.personId().value()));
  }
}
