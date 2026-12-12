package org.ouracademy.ovejafiel.event.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.EventFixtures;

class SubEventCheckInTests {

  @Test
  void aNewCheckInGetsATypedUuidV7Id() {
    var event = new Event("Taller", EventFixtures.START, EventFixtures.END);
    var ticket = EventFixtures.ticket(event, "General", 5);
    var registration =
        EventFixtures.registration(event, ticket, "lu@x.org", RegistrationStatus.CONFIRMED);

    var checkIn = new SubEventCheckIn(registration, event, CheckInSource.MANUAL);

    assertThat(checkIn.getId().value().version()).isEqualTo(7);
  }
}
