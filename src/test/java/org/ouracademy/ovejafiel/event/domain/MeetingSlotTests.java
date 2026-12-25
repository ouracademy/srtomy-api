package org.ouracademy.ovejafiel.event.domain;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.domain.Recurrence.EndType;
import org.ouracademy.ovejafiel.event.domain.Recurrence.Frequency;
import org.ouracademy.ovejafiel.event.domain.Recurrence.MonthlyMode;

class MeetingSlotTests {

  /** A Saturday, the first of its month. */
  static final LocalDate FIRST = LocalDate.of(2030, 1, 5);

  @Test
  void aWeeklyMeetingFallsOnItsDaysWithoutARule() {
    var slot = slot(Frequency.WEEKLY, 1, List.of(0, 3), null, FIRST);

    assertThat(slot.days()).containsExactlyInAnyOrder(SUNDAY, WEDNESDAY);
    assertThat(slot.rule()).isNull();
  }

  @Test
  void aWeeklyMeetingWithoutDaysFallsOnTheWeekdayOfItsFirstDate() {
    assertThat(slot(Frequency.WEEKLY, 1, null, null, FIRST).days()).containsExactly(SATURDAY);
  }

  @Test
  void everySeveralWeeksSaysSo() {
    assertThat(slot(Frequency.WEEKLY, 2, null, null, FIRST).rule()).isEqualTo("Cada 2 semanas");
  }

  @Test
  void theNthWeekdayOfTheMonthFallsOnThatWeekday() {
    var slot = slot(Frequency.MONTHLY, 1, null, MonthlyMode.NTH_WEEKDAY, FIRST);

    assertThat(slot.days()).containsExactly(SATURDAY);
    assertThat(slot.rule()).isEqualTo("Primer sábado del mes");
  }

  @Test
  void theOrdinalsOfTheMonthGoUpToTheLast() {
    assertThat(nth(LocalDate.of(2030, 1, 12))).isEqualTo("Segundo sábado del mes");
    assertThat(nth(LocalDate.of(2030, 1, 18))).isEqualTo("Tercer viernes del mes");
    assertThat(nth(LocalDate.of(2030, 1, 28))).isEqualTo("Cuarto lunes del mes");
    assertThat(nth(LocalDate.of(2030, 1, 29))).isEqualTo("Último martes del mes");
    assertThat(slot(Frequency.MONTHLY, 2, null, MonthlyMode.NTH_WEEKDAY, FIRST).rule())
        .isEqualTo("Primer sábado cada 2 meses");
  }

  @Test
  void aDayOfTheMonthHasNoFixedWeekday() {
    var slot =
        slot(Frequency.MONTHLY, 1, null, MonthlyMode.DAY_OF_MONTH, LocalDate.of(2030, 1, 15));

    assertThat(slot.days()).isEmpty();
    assertThat(slot.rule()).isEqualTo("El día 15 de cada mes");
    assertThat(slot(Frequency.MONTHLY, 3, null, null, FIRST).rule())
        .isEqualTo("El día 5 cada 3 meses");
  }

  @Test
  void aDailyMeetingFallsOnEveryDayUnlessItSkipsDays() {
    assertThat(slot(Frequency.DAILY, 1, null, null, FIRST).days())
        .containsExactlyInAnyOrder(DayOfWeek.values());
    assertThat(slot(Frequency.DAILY, 3, null, null, FIRST))
        .isEqualTo(new MeetingSlot(java.util.Set.of(), "Cada 3 días"));
    assertThat(slot(Frequency.DAILY, 14, null, null, FIRST))
        .isEqualTo(new MeetingSlot(java.util.Set.of(SATURDAY), "Cada 2 semanas"));
  }

  @Test
  void aYearlyMeetingHasNoFixedWeekday() {
    assertThat(slot(Frequency.YEARLY, 1, null, null, FIRST))
        .isEqualTo(new MeetingSlot(java.util.Set.of(), "El 5 de enero de cada año"));
    assertThat(slot(Frequency.YEARLY, 2, null, null, FIRST).rule())
        .isEqualTo("El 5 de enero cada 2 años");
  }

  private static String nth(LocalDate day) {
    var slot = slot(Frequency.MONTHLY, 1, null, MonthlyMode.NTH_WEEKDAY, day);
    assertThat(slot.days()).containsExactly(day.getDayOfWeek());
    assertThat(List.of(MONDAY, TUESDAY, FRIDAY, SATURDAY)).contains(day.getDayOfWeek());
    return slot.rule();
  }

  private static MeetingSlot slot(
      Frequency frequency, int interval, List<Integer> days, MonthlyMode mode, LocalDate first) {
    return MeetingSlot.of(
        Recurrence.of(frequency, interval, days, mode, EndType.NEVER, null, null), first);
  }
}
