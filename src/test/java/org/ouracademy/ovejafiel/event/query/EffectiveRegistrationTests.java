package org.ouracademy.ovejafiel.event.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ouracademy.ovejafiel.event.EventFixtures.childOf;
import static org.ouracademy.ovejafiel.event.EventFixtures.singleEvent;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.RegistrationMode;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Eventos › Eventos compuestos", issue = 125)
class EffectiveRegistrationTests {

  EffectiveRegistration effective = new EffectiveRegistration();

  Event conference =
      singleEvent(
          EventId.generate(),
          "Mega evento",
          organization(PartyId.generate(), "Iglesia", Organization.Type.CHURCH),
          List.of());

  private Event child(RegistrationMode mode) {
    var child =
        childOf(
            conference, EventId.generate(), "Taller", conference.getStart(), conference.getEnd());
    child.setRegistrationMode(mode);
    return child;
  }

  @Test
  @DisplayName("un evento suelto usa su propia inscripción")
  void anEventOnItsOwnAnswersToItself() {
    assertThat(effective.governing(conference)).containsSame(conference);
    assertThat(effective.isOwn(conference)).isTrue();
  }

  @Test
  @DisplayName("un sub-evento que hereda usa la inscripción de su evento")
  void aSubEventThatInheritsAnswersToItsContainer() {
    var child = child(RegistrationMode.INHERIT);

    assertThat(effective.governing(child)).containsSame(conference);
    assertThat(effective.isOwn(child)).isFalse();
  }

  @Test
  @DisplayName("un sub-evento con inscripción propia usa la suya")
  void aSubEventWithItsOwnRegistrationAnswersToItself() {
    var child = child(RegistrationMode.OWN);

    assertThat(effective.governing(child)).containsSame(child);
    assertThat(effective.isOwn(child)).isTrue();
  }

  @Test
  @DisplayName("un sub-evento abierto no usa ninguna inscripción")
  void anOpenSubEventAnswersToNobody() {
    var child = child(RegistrationMode.OPEN);

    assertThat(effective.governing(child)).isEmpty();
    assertThat(effective.isOwn(child)).isFalse();
  }
}
