package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SUNDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult.DayResult;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult.MeetingResult;
import org.ouracademy.ovejafiel.event.query.find_meeting_schedules.MeetingScheduleResult.Placed;

class MeetingScheduleResultTests {

  @Test
  void theDaysGoFromMondayToSundayAndOnlyTheOnesWithMeetings() {
    var service = meeting("Culto", "09:00", "11:00");

    var schedule = MeetingScheduleResult.of(List.of(new Placed(Set.of(SUNDAY, MONDAY), service)));

    assertThat(schedule.days())
        .containsExactly(
            new DayResult("Lunes", List.of(service)), new DayResult("Domingo", List.of(service)));
    assertThat(schedule.others()).isEmpty();
  }

  @Test
  void theMeetingsOfADayGoByStartThenEndThenName() {
    var night = meeting("Noche", "19:00", "22:00");
    var longer = meeting("Alabanza", "09:00", "11:00");
    var shorter = meeting("Oración", "09:00", "10:00");
    var same = meeting("escuela", "09:00", "11:00");

    var schedule =
        MeetingScheduleResult.of(
            List.of(night, longer, shorter, same).stream()
                .map(m -> new Placed(Set.of(SUNDAY), m))
                .toList());

    assertThat(schedule.days().getFirst().meetings()).containsExactly(shorter, longer, same, night);
  }

  @Test
  void whatHasNoFixedWeekdayGoesApartInTheSameOrder() {
    var late = meeting("Vigilia", "22:00", "01:00");
    var early = meeting("Ayuno", "06:00", "07:00");

    var schedule =
        MeetingScheduleResult.of(List.of(new Placed(Set.of(), late), new Placed(Set.of(), early)));

    assertThat(schedule.days()).isEmpty();
    assertThat(schedule.others()).containsExactly(early, late);
  }

  @Test
  void whatReadsTheSameIsListedOnceWithTheFirstLink() {
    var earlier = new MeetingResult("Culto", "09:00", "11:00", "America/Lima", null, "abc");
    var later = meeting("Culto", "09:00", "11:00");

    var schedule =
        MeetingScheduleResult.of(
            List.of(
                new Placed(Set.of(SUNDAY), earlier),
                new Placed(Set.of(SUNDAY, MONDAY), later),
                new Placed(Set.of(), earlier),
                new Placed(Set.of(), later)));

    assertThat(schedule.days())
        .containsExactly(
            new DayResult("Lunes", List.of(later)), new DayResult("Domingo", List.of(earlier)));
    assertThat(schedule.others()).containsExactly(earlier);
  }

  private static MeetingResult meeting(String name, String start, String end) {
    return new MeetingResult(name, start, end, "America/Lima", null, null);
  }
}
