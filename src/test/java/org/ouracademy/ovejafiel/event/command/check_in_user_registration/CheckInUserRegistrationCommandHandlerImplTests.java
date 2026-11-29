package org.ouracademy.ovejafiel.event.command.check_in_user_registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.event.EventFixtures.registration;
import static org.ouracademy.ovejafiel.event.EventFixtures.singleEvent;
import static org.ouracademy.ovejafiel.event.EventFixtures.ticket;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.domain.CheckInSource;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.RegistrationStatus;
import org.ouracademy.ovejafiel.event.repository.EventRegistrationRepository;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.user.domain.UserId;

@Story(value = "Eventos › Eventos compuestos", issue = 125)
class CheckInUserRegistrationCommandHandlerImplTests {

  EventRegistrationRepository repository = mock(EventRegistrationRepository.class);
  org.ouracademy.ovejafiel.event.repository.EventRepository eventRepository =
      mock(org.ouracademy.ovejafiel.event.repository.EventRepository.class);
  org.ouracademy.ovejafiel.event.repository.SubEventCheckInRepository subEventCheckIns =
      mock(org.ouracademy.ovejafiel.event.repository.SubEventCheckInRepository.class);
  org.ouracademy.ovejafiel.event.query.InheritedCheckIns inheritedCheckIns =
      new org.ouracademy.ovejafiel.event.query.InheritedCheckIns(subEventCheckIns);
  CheckInUserRegistrationCommandHandlerImpl handler =
      new CheckInUserRegistrationCommandHandlerImpl(repository, eventRepository, inheritedCheckIns);

  Event event =
      singleEvent(
          EventId.generate(),
          "Curso",
          organization(PartyId.generate(), "Iglesia", Organization.Type.CHURCH),
          List.of());
  UserId userId = UserId.generate();

  @Test
  @DisplayName("escanear el QR del evento marca el ingreso del lugar de esa cuenta")
  void scanningTheEventQrChecksInTheSeatOfThatAccount() {
    var registration =
        registration(event, ticket(event, "General", 5), "lu@x.org", RegistrationStatus.CONFIRMED);
    when(repository.findFirstByEventIdAndUserIdAndStatusNot(
            event.getId(), userId, RegistrationStatus.CANCELLED))
        .thenReturn(Optional.of(registration));

    var result =
        handler.handle(new CheckInUserRegistrationCommand(event.getId(), userId, "lu@x.org"));

    assertThat(result).isPresent();
    assertThat(registration.getCheckInSource()).isEqualTo(CheckInSource.QR_EVENT);
  }

  @Test
  @DisplayName("si la inscripción no tenía cuenta, se busca por el correo verificado")
  void fallsBackToTheVerifiedEmailWhenTheSignUpHadNoAccount() {
    var registration =
        registration(event, ticket(event, "General", 5), "lu@x.org", RegistrationStatus.CONFIRMED);
    when(repository.findFirstByEventIdAndUserIdAndStatusNot(any(), any(), any()))
        .thenReturn(Optional.empty());
    when(repository.findFirstByEventIdAndEmailIgnoreCaseAndStatusNot(
            event.getId(), "lu@x.org", RegistrationStatus.CANCELLED))
        .thenReturn(Optional.of(registration));

    assertThat(
            handler.handle(new CheckInUserRegistrationCommand(event.getId(), userId, "lu@x.org")))
        .isPresent();
    assertThat(registration.isCheckedIn()).isTrue();
  }

  @Test
  @DisplayName("quien no tiene lugar no queda marcado")
  void whoHasNoSeatIsNotCheckedIn() {
    when(repository.findFirstByEventIdAndUserIdAndStatusNot(any(), any(), any()))
        .thenReturn(Optional.empty());
    when(repository.findFirstByEventIdAndEmailIgnoreCaseAndStatusNot(any(), any(), any()))
        .thenReturn(Optional.empty());

    assertThat(handler.handle(new CheckInUserRegistrationCommand(event.getId(), userId, "x@x.org")))
        .isEmpty();
    assertThat(handler.handle(new CheckInUserRegistrationCommand(event.getId(), userId, null)))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "el QR de un sub-evento que hereda encuentra la inscripción al evento y marca el sub-evento")
  void theEventQrInASubEventThatInheritsFindsTheSignUpOfTheMegaEventAndMarksTheSubEvent() {
    var child =
        org.ouracademy.ovejafiel.event.EventFixtures.childOf(
            event, EventId.generate(), "Taller", event.getStart(), event.getEnd());
    when(eventRepository.findById(child.getId())).thenReturn(Optional.of(child));
    when(subEventCheckIns.save(any())).thenAnswer(call -> call.getArgument(0));
    var registration =
        registration(event, ticket(event, "General", 5), "lu@x.org", RegistrationStatus.CONFIRMED);
    when(repository.findFirstByEventIdAndUserIdAndStatusNot(
            event.getId(), userId, RegistrationStatus.CANCELLED))
        .thenReturn(Optional.of(registration));

    var result =
        handler.handle(new CheckInUserRegistrationCommand(child.getId(), userId, "lu@x.org"));

    assertThat(result).isPresent();
    assertThat(result.get().inherited()).isTrue();
    assertThat(result.get().alreadyCheckedIn()).isFalse();
    assertThat(registration.isCheckedIn()).isFalse();
    org.mockito.Mockito.verify(subEventCheckIns).save(any());
  }
}
