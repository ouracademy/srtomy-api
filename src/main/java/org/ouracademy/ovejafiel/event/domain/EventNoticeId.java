package org.ouracademy.ovejafiel.event.domain;

import java.util.UUID;
import org.ouracademy.ovejafiel.shared.domain.EntityId;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;

public record EventNoticeId(UUID value) implements EntityId {

  public static EventNoticeId generate() {
    return new EventNoticeId(IdGenerator.newUuidV7());
  }
}
