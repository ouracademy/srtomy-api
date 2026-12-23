package org.ouracademy.ovejafiel.notification.query.list_notifications;

import java.time.Instant;
import org.ouracademy.ovejafiel.notification.domain.NotificationId;
import org.ouracademy.ovejafiel.notification.domain.NotificationType;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/** A notice as the recipient reads it, with its texts already built. */
public record NotificationResult(
    NotificationId id,
    NotificationType type,
    String title,
    String text,
    Instant createdAt,
    boolean read,
    Target target) {

  /** What the notice links to: a kind of screen and the ids it needs, never a URL. */
  public record Target(Screen screen, PartyId organizationId, PartyId personId) {}

  public enum Screen {
    PERSON,
    ORGANIZATION
  }
}
