package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Iglesia › Iglesia de demo", issue = 222)
class DemoChurchDataTests {

  private static final Pattern FICTIONAL_PHONE = Pattern.compile("^\\+1202555\\d{4}$");

  @Test
  @DisplayName("la iglesia de demo trae al menos 20 personas, 5 eventos y asistencia en 3 de ellos")
  void hasEnoughPeopleEventsAndAttendance() {
    assertThat(DemoChurchData.PEOPLE).hasSizeGreaterThanOrEqualTo(20);
    assertThat(DemoChurchData.EVENTS).hasSizeGreaterThanOrEqualTo(5);
    assertThat(DemoChurchData.EVENTS.stream().filter(e -> !e.attendees().isEmpty()).count())
        .isGreaterThanOrEqualTo(3);
  }

  @Test
  @DisplayName("ningún dato de una persona parece de una persona real")
  void noPersonLooksReal() {
    var emails = new HashSet<String>();
    for (var person : DemoChurchData.PEOPLE) {
      assertThat(person.email()).matches("^[a-z0-9.]+@example\\.(com|org)$");
      assertThat(emails.add(person.email())).as("email %s is unique", person.email()).isTrue();
      assertThat(person.phone()).matches(FICTIONAL_PHONE);
      assertThat(DemoChurchData.FIRST_NAMES).contains(person.firstName());
      assertThat(DemoChurchData.LAST_NAMES).contains(person.lastName());
    }
    assertThat(DemoChurchData.OWNER_EMAIL).matches("^[a-z0-9.]+@example\\.(com|org)$");
  }

  @Test
  @DisplayName("la lista de nombres inventados no repite a nadie y todos son adultos")
  void namesAreUniqueAndAdults() {
    var fullNames = new HashSet<String>();
    for (var person : DemoChurchData.PEOPLE) {
      assertThat(fullNames.add(person.firstName() + " " + person.lastName())).isTrue();
      assertThat(person.birthdate().getYear()).isBetween(1960, 2000);
    }
  }

  @Test
  @DisplayName("los asistentes de cada evento son personas de la lista")
  void attendeesAreListedPeople() {
    var emails = DemoChurchData.PEOPLE.stream().map(DemoChurchData.PersonSeed::email).toList();
    DemoChurchData.EVENTS.forEach(event -> assertThat(emails).containsAll(event.attendees()));
  }
}
