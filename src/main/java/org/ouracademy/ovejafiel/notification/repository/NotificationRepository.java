package org.ouracademy.ovejafiel.notification.repository;

import java.time.Instant;
import java.util.Optional;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.domain.NotificationId;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, NotificationId> {

  Page<Notification> findByRecipientIdAndCreatedAtGreaterThanEqual(
      UserId recipientId, Instant oldest, Pageable pageable);

  long countByRecipientIdAndReadAtIsNullAndCreatedAtGreaterThanEqual(
      UserId recipientId, Instant oldest);

  Optional<Notification> findByIdAndRecipientIdAndCreatedAtGreaterThanEqual(
      NotificationId id, UserId recipientId, Instant oldest);

  @Modifying
  @Query(
      """
      update Notification n set n.readAt = :now
      where n.recipientId = :recipientId and n.readAt is null and n.createdAt >= :oldest
      """)
  int markAllRead(UserId recipientId, Instant oldest, Instant now);

  @Modifying
  @Query("delete from Notification n where n.createdAt < :oldest")
  int deleteCreatedBefore(Instant oldest);
}
