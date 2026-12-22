package org.ouracademy.ovejafiel.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BillingPropertiesTests {

  BillingProperties defaults = new BillingProperties();

  @Test
  void aMonthIsAMonthOfLimaNotOfUtc() {
    // 22:30 in Lima on March 31 is already April 1 in UTC.
    var clock = Clock.fixed(Instant.parse("2027-04-01T03:30:00Z"), ZoneOffset.UTC);

    assertThat(defaults.currentMonth(clock)).isEqualTo(LocalDate.of(2027, 3, 1));
  }

  @Test
  @DisplayName("el día se cuenta en Lima: a las 23:59 y a las 00:01 son días distintos")
  void theDayIsCountedInLima() {
    var beforeMidnight = Clock.fixed(Instant.parse("2026-03-11T04:59:00Z"), ZoneOffset.UTC);
    var afterMidnight = Clock.fixed(Instant.parse("2026-03-11T05:01:00Z"), ZoneOffset.UTC);

    assertThat(defaults.getZone().getId()).isEqualTo("America/Lima");
    assertThat(defaults.today(beforeMidnight)).isEqualTo(LocalDate.of(2026, 3, 10));
    assertThat(defaults.today(afterMidnight)).isEqualTo(LocalDate.of(2026, 3, 11));
  }
}
