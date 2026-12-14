package org.ouracademy.ovejafiel.event.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record SubEventCheckInId(UUID value) implements EntityId {

  public static SubEventCheckInId generate() {
    return new SubEventCheckInId(IdGenerator.newUuidV7());
  }
}
