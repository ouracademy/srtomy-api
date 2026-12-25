package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Everything the demo church holds, written down once and fixed, so a run always writes the same
 * rows. It is all made up on purpose, and nothing is read from a real source:
 *
 * <ul>
 *   <li>names come only from {@link #FIRST_NAMES} and {@link #LAST_NAMES}, invented words;
 *   <li>emails use the reserved domains {@code example.com} and {@code example.org};
 *   <li>phones are in the range {@code +1 202 555 01xx}, which the North American numbering plan
 *       keeps for fiction;
 *   <li>birth dates are generated from the position in the list, never copied.
 * </ul>
 */
final class DemoChurchData {

  static final String OWNER_SUBJECT = "demo-seed|owner";
  static final String OWNER_EMAIL = "demo.owner@example.org";
  static final String OWNER_FIRST_NAME = "Aldrina";
  static final String OWNER_LAST_NAME = "Ficticia";
  static final String OWNER_POSITION = "Pastor demo";

  static final String CHURCH_NAME = "Iglesia Demo (datos ficticios)";
  static final String LOCATION_NAME = "Sede Demo";

  static final List<String> FIRST_NAMES =
      List.of(
          "Brunelio",
          "Calendia",
          "Dorvalo",
          "Elmira",
          "Farnelio",
          "Gelsomina",
          "Heliodoro",
          "Isaurelia",
          "Jovenal",
          "Kalinda",
          "Lisardo",
          "Mirtalia",
          "Nerviano",
          "Odalmira",
          "Peregrino",
          "Quiteria",
          "Rosendal",
          "Silvanda",
          "Tarsilio",
          "Ursolina",
          "Valdemaro",
          "Wilmerta",
          "Xaviolo",
          "Yolandrea");

  static final List<String> LAST_NAMES =
      List.of(
          "Demoazul",
          "Ejemplar",
          "Pruebas",
          "Simulada",
          "Muestrario",
          "Inventada",
          "Ficticio",
          "Maquetal");

  /** One made-up person; {@code email} is also the key that says the person is already there. */
  record PersonSeed(
      String firstName, String lastName, String email, String phone, LocalDate birthdate) {}

  /** One made-up event with the emails of the people marked present. */
  record EventSeed(
      String title, OffsetDateTime start, OffsetDateTime end, List<String> attendees) {}

  static final List<PersonSeed> PEOPLE = people();

  static final List<EventSeed> EVENTS = events();

  private DemoChurchData() {}

  private static List<PersonSeed> people() {
    return IntStream.range(0, FIRST_NAMES.size())
        .mapToObj(
            i ->
                new PersonSeed(
                    FIRST_NAMES.get(i),
                    LAST_NAMES.get(i % LAST_NAMES.size()),
                    "demo.persona" + (i + 1) + "@example.com",
                    String.format("+1202555%04d", 100 + i),
                    LocalDate.of(1960 + (i * 7) % 41, 1 + (i * 5) % 12, 1 + (i * 3) % 28)))
        .toList();
  }

  /**
   * Six past Sundays at fixed dates, so the data does not move with the day the script runs. The
   * first five have attendance; the last one is announced and empty.
   */
  private static List<EventSeed> events() {
    var offset = ZoneOffset.ofHours(-3);
    var result = new ArrayList<EventSeed>();
    for (int week = 0; week < 6; week++) {
      var start = OffsetDateTime.of(2026, 9, 6, 10, 0, 0, 0, offset).plusWeeks(week);
      var attendees = new ArrayList<String>();
      if (week < 5) {
        for (int i = 0; i < PEOPLE.size(); i++) {
          if ((i + week) % 3 != 0) {
            attendees.add(PEOPLE.get(i).email());
          }
        }
      }
      result.add(
          new EventSeed(
              "Culto dominical demo " + (week + 1),
              start,
              start.plusHours(2),
              List.copyOf(attendees)));
    }
    return List.copyOf(result);
  }
}
