package org.ouracademy.ovejafiel.accountability.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record MemberStateEventId(UUID value) implements EntityId {

  public static MemberStateEventId generate() {
    return new MemberStateEventId(IdGenerator.newUuidV7());
  }
}
