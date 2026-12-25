package org.ouracademy.ovejafiel.event.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import org.ouracademy.ovejafiel.event.domain.EventSeries;
import org.ouracademy.ovejafiel.event.domain.EventSeriesId;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EventSeriesRepository extends JpaRepository<EventSeries, EventSeriesId> {

  /**
   * The regular meetings of the nodes that still have a date that has not ended: one already
   * created, or one the job will create.
   */
  @Query(
      """
      select s from EventSeries s
      where s.regularMeeting = true and s.organization.id in :organizationIds
      and (s.fullyMaterialized = false
           or exists (select 1 from Event e where e.series = s and e.end > :now))""")
  List<EventSeries> findRegularMeetingsInForce(List<PartyId> organizationIds, ZonedDateTime now);

  /**
   * Series that still have occurrences to create before {@code threshold}, locked so that two
   * instances running the job do not create them twice.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  List<EventSeries> findByFullyMaterializedFalseAndMaterializedUntilBefore(LocalDate threshold);
}
