package org.ouracademy.ovejafiel.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.command.ensure_calendar_feed.EnsureCalendarFeedCommand;
import org.ouracademy.ovejafiel.event.command.ensure_calendar_feed.EnsureCalendarFeedCommandHandler;
import org.ouracademy.ovejafiel.event.command.ensure_calendar_feed.EnsureCalendarFeedResult;
import org.ouracademy.ovejafiel.event.command.renew_calendar_feed.RenewCalendarFeedCommand;
import org.ouracademy.ovejafiel.event.command.renew_calendar_feed.RenewCalendarFeedCommandHandler;
import org.ouracademy.ovejafiel.event.command.renew_calendar_feed.RenewCalendarFeedResult;
import org.ouracademy.ovejafiel.event.query.get_calendar_feed.GetCalendarFeedQueryHandler;
import org.ouracademy.ovejafiel.event.query.get_calendar_feed.GetCalendarFeedResult;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(CalendarFeedController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class})
class CalendarFeedControllerTests {

  @Autowired MockMvcTester mvc;
  @Autowired JwtEncoder jwtEncoder;

  @MockitoBean EnsureCalendarFeedCommandHandler ensureCalendarFeedCommandHandler;
  @MockitoBean RenewCalendarFeedCommandHandler renewCalendarFeedCommandHandler;
  @MockitoBean GetCalendarFeedQueryHandler getCalendarFeedQueryHandler;

  private String bearer() {
    return "Bearer " + TestSecurityConfig.validToken(jwtEncoder, "auth0|ana");
  }

  @Test
  @DisplayName("mi calendario devuelve la dirección del usuario con sesión")
  void myFeedReturnsTheAddressOfTheSignedInUser() {
    given(ensureCalendarFeedCommandHandler.handle(any()))
        .willReturn(new EnsureCalendarFeedResult("tok123"));

    assertThat(mvc.get().uri("/v1/me/calendar-feed").header("Authorization", bearer()))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.path")
        .isEqualTo("/v1/public/calendar/tok123.ics");
    verify(ensureCalendarFeedCommandHandler).handle(new EnsureCalendarFeedCommand("auth0|ana"));
  }

  @Test
  @DisplayName("renovar devuelve la dirección nueva")
  void renewReturnsTheNewAddress() {
    given(renewCalendarFeedCommandHandler.handle(any()))
        .willReturn(new RenewCalendarFeedResult("new456"));

    assertThat(mvc.post().uri("/v1/me/calendar-feed/renew").header("Authorization", bearer()))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.path")
        .isEqualTo("/v1/public/calendar/new456.ics");
    verify(renewCalendarFeedCommandHandler).handle(new RenewCalendarFeedCommand("auth0|ana"));
  }

  @Test
  @DisplayName("mi calendario pide sesión")
  void myFeedNeedsASession() {
    assertThat(mvc.get().uri("/v1/me/calendar-feed")).hasStatus(401);
  }

  @Nested
  @Story(value = "Eventos › Recurrencia", issue = 123)
  class AcceptanceCriteria {

    @Test
    @DisplayName("el calendario se sirve sin sesión, en formato de calendario")
    void theCalendarIsServedWithoutASessionAsTextCalendar() {
      given(getCalendarFeedQueryHandler.handle(any()))
          .willReturn(
              Optional.of(new GetCalendarFeedResult("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n")));

      var response = mvc.get().uri("/v1/public/calendar/tok123.ics");

      assertThat(response).hasStatusOk();
      assertThat(response).headers().hasValue("Content-Type", "text/calendar;charset=UTF-8");
      assertThat(response).bodyText().startsWith("BEGIN:VCALENDAR");
    }
  }

  @Test
  @DisplayName("una dirección que no existe no se encuentra")
  void anUnknownTokenIsNotFound() {
    given(getCalendarFeedQueryHandler.handle(any())).willReturn(Optional.empty());

    assertThat(mvc.get().uri("/v1/public/calendar/nope.ics")).hasStatus(404);
  }
}
