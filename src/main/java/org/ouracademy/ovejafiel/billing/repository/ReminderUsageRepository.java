package org.ouracademy.ovejafiel.billing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ouracademy.ovejafiel.billing.domain.ReminderUsage;
import org.ouracademy.ovejafiel.billing.domain.ReminderUsageId;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReminderUsageRepository extends JpaRepository<ReminderUsage, ReminderUsageId> {

  Optional<ReminderUsage> findByOrganizationIdAndMonth(PartyId organizationId, LocalDate month);

  /**
   * Adds one reminder to the month of the church only while it is under {@code max}; answers the
   * new count, or nothing when it was reached. {@code id} is only used if the month has no row yet,
   * and that first one always fits because the caller has already refused a maximum of 0.
   */
  @Query(
      nativeQuery = true,
      value =
          """
          insert into billing_reminder_usage
            (id, organization_id, month, reminders, create_date, last_modified_date)
          values (:id, :organizationId, :month, 1, now(), now())
          on conflict (organization_id, month) do update
            set reminders = billing_reminder_usage.reminders + 1, last_modified_date = now()
            where billing_reminder_usage.reminders < :max
          returning reminders
          """)
  List<Integer> reserve(UUID id, UUID organizationId, LocalDate month, int max);
}
