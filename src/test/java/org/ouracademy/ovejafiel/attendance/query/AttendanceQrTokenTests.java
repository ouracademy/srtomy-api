package org.ouracademy.ovejafiel.attendance.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.shared.Story;

class AttendanceQrTokenTests {

  AttendanceQrToken token = new AttendanceQrToken("a-long-enough-test-secret");
  EventId event = EventId.generate();
  Instant now = Instant.parse("2026-03-01T10:02:00Z");

  @Test
  @DisplayName("un código dice de qué evento es y vale desde el momento")
  void aCodeTellsWhichEventItIsForAndIsFreshRightAway() {
    var code = token.issue(event, now);

    var verified = token.verify(code, now).orElseThrow();

    assertThat(verified.eventId()).isEqualTo(event);
    assertThat(verified.fresh()).isTrue();
  }

  @Test
  @DisplayName("un código se puede poner en un enlace")
  void aCodeIsUrlSafe() {
    assertThat(token.issue(event, now)).matches("[A-Za-z0-9_.-]+");
  }

  @Nested
  @Story(value = "Eventos › Asistencia", issue = 124)
  class AcceptanceCriteria {

    @Test
    @DisplayName("sigue valiendo en el siguiente turno pero no después")
    void itKeepsWorkingInTheNextSlotButNotAfter() {
      var code = token.issue(event, now);

      assertThat(token.verify(code, now.plus(AttendanceQrToken.SLOT)).orElseThrow().fresh())
          .isTrue();
      assertThat(
              token
                  .verify(code, now.plus(AttendanceQrToken.SLOT.multipliedBy(2)))
                  .orElseThrow()
                  .fresh())
          .isFalse();
    }
  }

  @Test
  @DisplayName("un código del futuro no vale")
  void aCodeFromTheFutureIsNotFresh() {
    var code = token.issue(event, now.plus(AttendanceQrToken.SLOT.multipliedBy(3)));

    assertThat(token.verify(code, now).orElseThrow().fresh()).isFalse();
  }

  @Test
  @DisplayName("se renueva al empezar el siguiente turno")
  void theRefreshTimeIsTheStartOfTheNextSlot() {
    assertThat(token.refreshAt(now)).isEqualTo(Instant.parse("2026-03-01T10:05:00Z"));
    assertThat(token.refreshAt(Instant.parse("2026-03-01T10:05:00Z")))
        .isEqualTo(Instant.parse("2026-03-01T10:10:00Z"));
  }

  @Test
  @DisplayName("cambiando un código no se hace uno de otro evento")
  void aCodeForAnotherEventCannotBeMadeByChangingIt() {
    var code = token.issue(event, now);
    var other = token.issue(EventId.generate(), now);
    var forged = other.split("\\.")[0] + "." + code.split("\\.")[1] + "." + code.split("\\.")[2];

    assertThat(token.verify(forged, now)).isEmpty();
  }

  @Test
  @DisplayName("un turno o una firma cambiados se rechazan")
  void aChangedSlotOrSignatureIsRejected() {
    var parts = token.issue(event, now).split("\\.");

    assertThat(token.verify(parts[0] + "." + (Long.parseLong(parts[1]) + 1) + "." + parts[2], now))
        .isEmpty();
    assertThat(token.verify(parts[0] + "." + parts[1] + ".AAAAAAAAAAAAAAAAAAAAAA", now)).isEmpty();
  }

  @Test
  @DisplayName("un código hecho con otro secreto se rechaza")
  void aCodeMadeWithAnotherSecretIsRejected() {
    var code = new AttendanceQrToken("some-other-secret-value").issue(event, now);

    assertThat(token.verify(code, now)).isEmpty();
  }

  @Test
  @DisplayName("basura se rechaza sin errores")
  void garbageIsRejectedWithoutErrors() {
    for (var garbage :
        new String[] {null, "", "x", "a.b", "a.b.c", "!!.1.!!", "....", "AAAA.x.AAAA"}) {
      assertThat(token.verify(garbage, now)).isEmpty();
    }
  }

  @Test
  @DisplayName("sin secreto no se hace ni se revisa ningún código")
  void withoutASecretNothingCanBeMadeOrChecked() {
    var unsigned = new AttendanceQrToken("");

    assertThatThrownBy(() -> unsigned.issue(event, now)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> unsigned.verify(token.issue(event, now), now))
        .isInstanceOf(IllegalStateException.class);
  }
}
