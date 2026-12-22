package org.ouracademy.ovejafiel.billing.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record PlanTemplateId(UUID value) implements EntityId {

  public static PlanTemplateId generate() {
    return new PlanTemplateId(IdGenerator.newUuidV7());
  }
}
