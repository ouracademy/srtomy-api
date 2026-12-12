package org.ouracademy.ovejafiel.event.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.event.EventFixtures;

class EventNoticeTests {

  @Test
  void aNewNoticeGetsATypedUuidV7Id() {
    var event = new Event("Culto", EventFixtures.START, EventFixtures.END);

    var notice = new EventNotice(event, NoticeKind.ANNOUNCEMENT, "Traigan su Biblia");

    assertThat(notice.getId().value().version()).isEqualTo(7);
  }
}
