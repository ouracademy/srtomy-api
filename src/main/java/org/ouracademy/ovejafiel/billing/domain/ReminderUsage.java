package org.ouracademy.ovejafiel.billing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.domain.DomainObject;

/**
 * The WhatsApp reminders queued for a church in a month. Read only: the count changes with the
 * atomic statement of {@code ReminderUsageRepository}, never by saving this entity.
 */
@Entity
@Table(name = "billing_reminder_usage")
@Getter
public class ReminderUsage extends DomainObject {

  @Id ReminderUsageId id;

  @Column(nullable = false)
  PartyId organizationId;

  /** First day of the month. */
  @Column(nullable = false)
  LocalDate month;

  int reminders;

  protected ReminderUsage() {
    // jpa only
  }
}
