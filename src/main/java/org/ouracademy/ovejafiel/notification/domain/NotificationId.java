package org.ouracademy.ovejafiel.notification.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record NotificationId(UUID value) implements EntityId {

  public static NotificationId generate() {
    return new NotificationId(IdGenerator.newUuidV7());
  }
}
