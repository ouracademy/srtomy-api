package org.ouracademy.ovejafiel.event.query.get_shared_event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.event.EventFixtures.childOf;
import static org.ouracademy.ovejafiel.event.EventFixtures.eventSeries;
import static org.ouracademy.ovejafiel.event.EventFixtures.occurrenceOf;
import static org.ouracademy.ovejafiel.event.EventFixtures.registrationSetup;
import static org.ouracademy.ovejafiel.event.EventFixtures.singleEvent;
import static org.ouracademy.ovejafiel.event.EventFixtures.ticket;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.domain.AccessLevel;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.EventRegistration;
import org.ouracademy.ovejafiel.event.domain.EventRegistrationSetup;
import org.ouracademy.ovejafiel.event.domain.GeneralAccess;
import org.ouracademy.ovejafiel.event.domain.RegistrationMode;
import org.ouracademy.ovejafiel.event.domain.RegistrationStatus;
import org.ouracademy.ovejafiel.event.domain.TicketType;
import org.ouracademy.ovejafiel.event.query.EffectiveRegistration;
import org.ouracademy.ovejafiel.event.query.EventAccess;
import org.ouracademy.ovejafiel.event.query.Seats;
import org.ouracademy.ovejafiel.event.repository.EventRegistrationRepository;
import org.ouracademy.ovejafiel.event.repository.EventRegistrationSetupRepository;
import org.ouracademy.ovejafiel.event.repository.EventRepository;
import org.ouracademy.ovejafiel.event.repository.TicketTypeRepository;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.ouracademy.ovejafiel.user.query.UserResult;

class GetSharedEventQueryHandlerImplTests {

  EventRepository events = mock(EventRepository.class);
  EventRegistrationSetupRepository setups = mock(EventRegistrationSetupRepository.class);
  TicketTypeRepository tickets = mock(TicketTypeRepository.class);
  EventRegistrationRepository registrations = mock(EventRegistrationRepository.class);
  EventAccess access = mock(EventAccess.class);
  Seats seats = mock(Seats.class);
  org.ouracademy.ovejafiel.event.repository.EventNoticeRepository notices =
      mock(org.ouracademy.ovejafiel.event.repository.EventNoticeRepository.class);
  GetSharedEventQueryHandlerImpl handler =
      new GetSharedEventQueryHandlerImpl(
          events,
          setups,
          tickets,
          registrations,
          access,
          seats,
          new EffectiveRegistration(),
          notices);

  Organization group = organization(PartyId.generate(), "Jóvenes", Organization.Type.GROUP);
  Event event = singleEvent(EventId.generate(), "Retiro", group, List.of());

  @BeforeEach
  void setUp() {
    when(events.findByShareSlug("slug")).thenReturn(Optional.of(event));
    when(access.canOpen(any(), any()))
        .thenAnswer(
            call -> {
              Event opened = call.getArgument(1);
              return opened.getGeneralAccess() == GeneralAccess.ANYONE_WITH_LINK
                  || access.levelOn(call.getArgument(0), opened).atLeast(AccessLevel.VIEWER);
            });
    when(access.levelOn(any(), any())).thenReturn(AccessLevel.NONE);
    when(setups.findByEventId(any())).thenReturn(Optional.empty());
    when(seats.confirmedByTicket(any())).thenReturn(new HashMap<>());
    when(registrations.findFirstByEventIdAndUserIdAndStatusNot(any(), any(), any()))
        .thenReturn(Optional.empty());
    when(registrations.findFirstByEventIdAndEmailIgnoreCaseAndStatusNot(any(), any(), any()))
        .thenReturn(Optional.empty());
  }

  @Nested
  @Story(value = "Eventos › Inscripción", issue = 124)
  class AcceptanceCriteria {

    @Test
    @DisplayName("un evento restringido no se abre para quien no tiene acceso")
    void aRestrictedEventDoesNotOpenForAVisitorWithoutAccess() {
      assertThat(handler.handle(new GetSharedEventQuery("slug", null))).isEmpty();
      assertThat(handler.handle(new GetSharedEventQuery("slug", "me"))).isEmpty();
    }

    @Test
    @DisplayName("un enlace abierto muestra el evento a cualquiera")
    void anOpenLinkShowsTheEventToAnyone() {
      event.shareVia(GeneralAccess.ANYONE_WITH_LINK);

      var page = handler.handle(new GetSharedEventQuery("slug", null)).orElseThrow();

      assertThat(page.title()).isEqualTo("Retiro");
      assertThat(page.organizationName()).isEqualTo("Jóvenes");
      assertThat(page.address()).isEqualTo("Av. Siempre Viva 123");
      assertThat(page.isACourse()).isFalse();
      assertThat(page.recurrence()).isNull();
      assertThat(page.registration()).isNull();
      assertThat(page.canRegister()).isFalse();
      assertThat(page.registrationStatus()).isNull();
    }

    @Test
    @DisplayName("quien puede ver el evento lo abre aunque sea restringido")
    void whoCanViewTheEventOpensItEvenIfItIsRestricted() {
      when(access.levelOn("me", event)).thenReturn(AccessLevel.VIEWER);

      assertThat(handler.handle(new GetSharedEventQuery("slug", "me"))).isPresent();
      assertThat(handler.handle(new GetSharedEventQuery("slug", null))).isEmpty();
    }

    @Test
    @DisplayName("una inscripción abierta muestra sus tickets y deja inscribirse")
    void anOpenRegistrationShowsItsTicketsAndLetsTheVisitorSignUp() {
      courseWithRegistration(true, false);

      var page = handler.handle(new GetSharedEventQuery("course", null)).orElseThrow();

      assertThat(page.canRegister()).isTrue();
      assertThat(page.registration().soldOut()).isFalse();
      assertThat(page.registration().tickets())
          .extracting(GetSharedEventResult.Ticket::name, GetSharedEventResult.Ticket::remaining)
          .containsExactly(tuple("General", 2));
    }

    @Test
    @DisplayName("en una inscripción cerrada no se puede inscribir")
    void aClosedRegistrationCannotBeSignedUpFor() {
      courseWithRegistration(false, false);

      var page = handler.handle(new GetSharedEventQuery("course", null)).orElseThrow();

      assertThat(page.registration().open()).isFalse();
      assertThat(page.canRegister()).isFalse();
    }

    @Test
    @DisplayName("una inscripción que pide cuenta la pide")
    void aRegistrationThatNeedsAnAccountAsksForOne() {
      courseWithRegistration(true, true);

      assertThat(
              handler.handle(new GetSharedEventQuery("course", null)).orElseThrow().canRegister())
          .isFalse();

      when(access.verifiedUser("me"))
          .thenReturn(new UserResult(UserId.generate(), "me", "lu@x.org", true));
      assertThat(
              handler.handle(new GetSharedEventQuery("course", "me")).orElseThrow().canRegister())
          .isTrue();
    }

    @Test
    @DisplayName("si ningún ticket tiene lugares, el evento está agotado")
    void whenNoTicketHasSeatsLeftTheEventIsSoldOut() {
      courseWithRegistration(true, false);
      when(seats.remaining(any(), any(), any())).thenReturn(0);

      var page = handler.handle(new GetSharedEventQuery("course", null)).orElseThrow();

      assertThat(page.registration().soldOut()).isTrue();
    }

    @Test
    @DisplayName("quien ya tiene lugar lo ve")
    void theVisitorSeesTheirPlaceIfTheyAlreadyHaveOne() {
      var course = courseWithRegistration(true, false);
      var user = new UserResult(UserId.generate(), "me", "lu@x.org", true);
      when(access.verifiedUser("me")).thenReturn(user);
      var mine =
          new EventRegistration(
              course,
              new TicketType(course, 0),
              null,
              "Lu",
              "Mora",
              "lu@x.org",
              null,
              RegistrationStatus.CONFIRMED);
      when(registrations.findFirstByEventIdAndEmailIgnoreCaseAndStatusNot(
              course.getId(), "lu@x.org", RegistrationStatus.CANCELLED))
          .thenReturn(Optional.of(mine));

      var page = handler.handle(new GetSharedEventQuery("course", "me")).orElseThrow();

      assertThat(page.registrationStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
      assertThat(page.canRegister()).isFalse();
    }
  }

  @Nested
  @Story(value = "Eventos › Eventos compuestos", issue = 125)
  class SubEvents {

    @Test
    @DisplayName("un evento compuesto lista los sub-eventos que quien lo abre puede ver")
    void aMegaEventListsTheSubEventsTheVisitorCanOpen() {
      event.shareVia(GeneralAccess.ANYONE_WITH_LINK);
      var included = child("Taller", RegistrationMode.INHERIT, GeneralAccess.ANYONE_WITH_LINK);
      var special = child("Cena", RegistrationMode.OWN, GeneralAccess.ANYONE_WITH_LINK);
      var hidden = child("Interno", RegistrationMode.OPEN, GeneralAccess.RESTRICTED);
      when(events.findByParentOrderByStart(event)).thenReturn(List.of(included, special, hidden));

      var page = handler.handle(new GetSharedEventQuery("slug", null)).orElseThrow();

      assertThat(page.program())
          .extracting(
              GetSharedEventResult.ProgramItem::title,
              GetSharedEventResult.ProgramItem::includedInTicket)
          .containsExactly(tuple("Taller", true), tuple("Cena", false));
      assertThat(page.container()).isNull();
    }

    @Test
    @DisplayName("un sub-evento que hereda muestra la inscripción del evento pero no inscribe ahí")
    void aSubEventThatInheritsShowsTheContainersRegistrationButCannotSignUpThere() {
      event.shareVia(GeneralAccess.ANYONE_WITH_LINK);
      var workshop = child("Taller", RegistrationMode.INHERIT, GeneralAccess.ANYONE_WITH_LINK);
      when(events.findByShareSlug("taller")).thenReturn(Optional.of(workshop));
      var setup = registrationSetup(event);
      var general = ticket(event, "General", 10);
      when(setups.findByEventId(event.getId())).thenReturn(Optional.of(setup));
      when(tickets.findByEventIdOrderByPosition(event.getId())).thenReturn(List.of(general));
      when(seats.remaining(any(), any(), any())).thenReturn(10);

      var page = handler.handle(new GetSharedEventQuery("taller", null)).orElseThrow();

      assertThat(page.registration()).isNotNull();
      assertThat(page.registration().tickets()).hasSize(1);
      assertThat(page.canRegister()).isFalse();
      assertThat(page.container().title()).isEqualTo("Retiro");
      assertThat(page.container().slug()).isEqualTo(event.getShareSlug());
      assertThat(page.program()).isEmpty();
    }

    @Test
    @DisplayName("un sub-evento con inscripción propia inscribe ahí")
    void aSubEventWithItsOwnRegistrationSignsUpThere() {
      event.shareVia(GeneralAccess.ANYONE_WITH_LINK);
      var dinner = child("Cena", RegistrationMode.OWN, GeneralAccess.ANYONE_WITH_LINK);
      when(events.findByShareSlug("cena")).thenReturn(Optional.of(dinner));
      var setup = registrationSetup(dinner);
      var seat = ticket(dinner, "Cena", 10);
      when(setups.findByEventId(dinner.getId())).thenReturn(Optional.of(setup));
      when(tickets.findByEventIdOrderByPosition(dinner.getId())).thenReturn(List.of(seat));
      when(seats.remaining(any(), any(), any())).thenReturn(10);

      var page = handler.handle(new GetSharedEventQuery("cena", null)).orElseThrow();

      assertThat(page.canRegister()).isTrue();
    }

    @Test
    @DisplayName("un sub-evento abierto no muestra inscripción")
    void anOpenSubEventShowsNoRegistration() {
      event.shareVia(GeneralAccess.ANYONE_WITH_LINK);
      var open = child("Culto", RegistrationMode.OPEN, GeneralAccess.ANYONE_WITH_LINK);
      when(events.findByShareSlug("culto")).thenReturn(Optional.of(open));
      when(setups.findByEventId(event.getId())).thenReturn(Optional.of(registrationSetup(event)));

      var page = handler.handle(new GetSharedEventQuery("culto", null)).orElseThrow();

      assertThat(page.registration()).isNull();
      assertThat(page.canRegister()).isFalse();
    }

    @Test
    @DisplayName("el evento que lo contiene no se muestra a quien no puede abrirlo")
    void theContainerIsNotRevealedToWhoCannotOpenIt() {
      var workshop = child("Taller", RegistrationMode.INHERIT, GeneralAccess.ANYONE_WITH_LINK);
      when(events.findByShareSlug("taller")).thenReturn(Optional.of(workshop));

      var page = handler.handle(new GetSharedEventQuery("taller", null)).orElseThrow();

      assertThat(page.container()).isNull();
    }
  }

  @Nested
  @Story(value = "Eventos › Recurrencia", issue = 123)
  class Series {

    @Test
    @DisplayName("un evento que se repite muestra cómo se repite")
    void aRepeatingEventShowsHowItRepeats() {
      var series = occurrenceOf(eventSeries(group), EventId.generate());
      series.shareVia(GeneralAccess.ANYONE_WITH_LINK);
      when(events.findByShareSlug("series")).thenReturn(Optional.of(series));

      var page = handler.handle(new GetSharedEventQuery("series", null)).orElseThrow();

      assertThat(page.recurrence().daysOfWeek()).containsExactly(1, 3);
      assertThat(page.recurrence().until()).hasToString("2026-01-14");
    }
  }

  @Test
  @DisplayName("un enlace que no existe no devuelve nada")
  void anUnknownLinkIsEmpty() {
    when(events.findByShareSlug("nope")).thenReturn(Optional.empty());

    assertThat(handler.handle(new GetSharedEventQuery("nope", "me"))).isEmpty();
  }

  Event courseWithRegistration(boolean open, boolean requiresAccount) {
    var course = singleEvent(EventId.generate(), "Curso", group, List.of());
    course.setIsACourse(true);
    course.shareVia(GeneralAccess.ANYONE_WITH_LINK);
    when(events.findByShareSlug("course")).thenReturn(Optional.of(course));
    var setup = new EventRegistrationSetup(course);
    setup.configure(requiresAccount);
    setup.setOpen(open);
    when(setups.findByEventId(course.getId())).thenReturn(Optional.of(setup));
    var ticket = new TicketType(course, 0);
    ticket.describe("General", 0, "PEN", 2, null, null);
    when(tickets.findByEventIdOrderByPosition(course.getId())).thenReturn(List.of(ticket));
    when(seats.remaining(any(), any(), any())).thenReturn(2);
    return course;
  }

  private Event child(String title, RegistrationMode mode, GeneralAccess accessLevel) {
    var child = childOf(event, EventId.generate(), title, event.getStart(), event.getEnd());
    child.setRegistrationMode(mode);
    child.shareVia(accessLevel);
    return child;
  }
}
