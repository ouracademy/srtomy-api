package org.ouracademy.ovejafiel.accountability.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.party.domain.PartyId;

class MemberStateEventTests {

  @Test
  void aNewEventGetsATypedUuidV7Id() {
    var event = new MemberStateEvent(PartyId.generate(), PartyId.generate(), null, "Visitor");

    assertThat(event.getId().value().version()).isEqualTo(7);
  }
}
