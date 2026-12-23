package org.ouracademy.ovejafiel.billing.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record ReminderUsageId(UUID value) implements EntityId {

  public static ReminderUsageId generate() {
    return new ReminderUsageId(IdGenerator.newUuidV7());
  }
}
