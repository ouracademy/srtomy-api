package org.ouracademy.ovejafiel.event.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Where a repeating meeting goes in a weekly schedule: the weekdays it falls on and, when it is not
 * every week, its rule in words. No days means it has no fixed weekday, and the rule says when.
 */
public record MeetingSlot(Set<DayOfWeek> days, String rule) {

  private static final Locale SPANISH = Locale.forLanguageTag("es");
  private static final List<String> ORDINALS =
      List.of("Primer", "Segundo", "Tercer", "Cuarto", "Último");

  /** {@code first} is the first date of the series. */
  public static MeetingSlot of(Recurrence recurrence, LocalDate first) {
    var every = recurrence.getInterval();
    return switch (recurrence.getFrequency()) {
      case DAILY -> daily(every, first);
      case WEEKLY -> new MeetingSlot(weekdays(recurrence, first), weeks(every));
      case MONTHLY ->
          recurrence.getMonthlyMode() == Recurrence.MonthlyMode.NTH_WEEKDAY
              ? nthWeekday(every, first, recurrence.isOnLastWeekday(first))
              : new MeetingSlot(
                  Set.of(), "El día " + first.getDayOfMonth() + months(every, " de cada mes"));
      case YEARLY -> yearly(every, first);
    };
  }

  private static MeetingSlot daily(int every, LocalDate first) {
    if (every == 1) {
      return new MeetingSlot(EnumSet.allOf(DayOfWeek.class), null);
    }
    if (every % 7 == 0) {
      return new MeetingSlot(Set.of(first.getDayOfWeek()), weeks(every / 7));
    }
    return new MeetingSlot(Set.of(), each(every, "días"));
  }

  private static MeetingSlot yearly(int every, LocalDate first) {
    var often = every == 1 ? "Cada año" : each(every, "años");
    var month = first.getMonth().getDisplayName(TextStyle.FULL, SPANISH);
    return new MeetingSlot(Set.of(), often + ", el " + first.getDayOfMonth() + " de " + month);
  }

  private static String each(int every, String units) {
    return "Cada " + every + " " + units;
  }

  private static String weeks(int every) {
    return every == 1 ? null : each(every, "semanas");
  }

  /** How a monthly rule ends: {@code usual} when it is every month. */
  private static String months(int every, String usual) {
    return every == 1 ? usual : " cada " + every + " meses";
  }

  private static Set<DayOfWeek> weekdays(Recurrence recurrence, LocalDate first) {
    var days = recurrence.getDaysOfWeek();
    if (days == null || days.isEmpty()) {
      return Set.of(first.getDayOfWeek());
    }
    // Recurrence counts from Sunday = 0; DayOfWeek from Monday = 1.
    return days.stream().map(day -> DayOfWeek.of(day == 0 ? 7 : day)).collect(Collectors.toSet());
  }

  private static MeetingSlot nthWeekday(int every, LocalDate first, boolean last) {
    var weekday = first.getDayOfWeek();
    var nth = last ? ORDINALS.size() : (first.getDayOfMonth() - 1) / 7 + 1;
    var rule =
        ORDINALS.get(nth - 1)
            + " "
            + weekday.getDisplayName(TextStyle.FULL, SPANISH)
            + months(every, " del mes");
    return new MeetingSlot(Set.of(weekday), rule);
  }
}
