package org.ouracademy.ovejafiel.event.repository;

import java.util.List;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.EventNotice;
import org.ouracademy.ovejafiel.event.domain.EventNoticeId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventNoticeRepository extends JpaRepository<EventNotice, EventNoticeId> {

  /** The newest first. */
  List<EventNotice> findTop20ByEventIdOrderByCreatedAtDesc(EventId eventId);
}
