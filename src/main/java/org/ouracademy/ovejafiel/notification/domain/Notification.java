package org.ouracademy.ovejafiel.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.domain.UserId;

/**
 * A notice for one user. Only ids are kept: the title, the text and where it links to are built
 * when it is read, so they show the names of that moment (ADR 0014).
 */
@Entity
@Getter
public class Notification {

  /** How long a notice is listed; the daily sweep deletes what is older. */
  private static final Duration KEPT_FOR = Duration.ofDays(90);

  @Id NotificationId id = NotificationId.generate();

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  NotificationType type;

  @Column(nullable = false)
  UserId recipientId;

  /** The node it happened in. */
  @Column(nullable = false)
  PartyId organizationId;

  /** The person it is about; null when it is about none. */
  PartyId aboutPersonId;

  /** The little more a type needs to build its text; never names, emails or phones. */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  Map<String, String> data;

  @Column(nullable = false)
  Instant createdAt;

  /** Null while unread. */
  Instant readAt;

  protected Notification() {
    // jpa only
  }

  public Notification(
      NotificationType type,
      UserId recipientId,
      PartyId organizationId,
      PartyId aboutPersonId,
      Map<String, String> data,
      Instant createdAt) {
    this.type = type;
    this.recipientId = recipientId;
    this.organizationId = organizationId;
    this.aboutPersonId = aboutPersonId;
    this.data = Map.copyOf(data);
    this.createdAt = createdAt;
  }

  /** The oldest creation date still listed at {@code now}. */
  public static Instant oldestKept(Instant now) {
    return now.minus(KEPT_FOR);
  }

  /** Marking a read notice again is allowed and keeps the first date. */
  public void markRead(Instant now) {
    if (readAt == null) {
      readAt = now;
    }
  }
}
