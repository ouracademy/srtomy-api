package org.ouracademy.ovejafiel.event.query.find_meeting_schedules;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The schedule of a node: {@code days}, Monday to Sunday and only the ones with meetings, and
 * {@code others} for the meetings with no fixed weekday (their rule says when). Meetings go by
 * start, end and name.
 */
public record MeetingScheduleResult(List<DayResult> days, List<MeetingResult> others) {

  /** {@code day} is the name of the weekday, as shown to the reader. */
  public record DayResult(String day, List<MeetingResult> meetings) {}

  /**
   * {@code start} and {@code end} are {@code HH:mm} in {@code zone}; a meeting that crosses
   * midnight ends before it starts. {@code rule} is null for a weekly one. {@code slug} is the
   * shared page ({@code /e/{slug}}) of the next date, null unless anyone with the link may open it.
   */
  public record MeetingResult(
      String name, String start, String end, String zone, String rule, String slug) {}

  /** A meeting with the weekdays it falls on; none when it has no fixed one. */
  record Placed(Set<DayOfWeek> days, MeetingResult meeting) {}

  private static final Locale SPANISH = Locale.forLanguageTag("es");
  private static final Comparator<MeetingResult> IN_ORDER =
      Comparator.comparing(MeetingResult::start)
          .thenComparing(MeetingResult::end)
          .thenComparing(MeetingResult::name, String.CASE_INSENSITIVE_ORDER);

  static MeetingScheduleResult of(List<Placed> meetings) {
    var days =
        Arrays.stream(DayOfWeek.values())
            .map(
                day ->
                    new DayResult(
                        capitalized(day.getDisplayName(TextStyle.FULL, SPANISH)),
                        sorted(meetings.stream().filter(m -> m.days().contains(day)).toList())))
            .filter(day -> !day.meetings().isEmpty())
            .toList();
    return new MeetingScheduleResult(
        days, sorted(meetings.stream().filter(m -> m.days().isEmpty()).toList()));
  }

  private static List<MeetingResult> sorted(List<Placed> meetings) {
    return meetings.stream().map(Placed::meeting).sorted(IN_ORDER).toList();
  }

  private static String capitalized(String word) {
    return word.substring(0, 1).toUpperCase(SPANISH) + word.substring(1);
  }
}
