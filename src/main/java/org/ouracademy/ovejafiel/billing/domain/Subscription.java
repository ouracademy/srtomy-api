package org.ouracademy.ovejafiel.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import lombok.Getter;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.domain.DomainObject;

/**
 * What a church has with its plan. A church with no row is on the free plan. Only the day the trial
 * began is stored: whether it is still going is computed from it and today, never stored.
 */
@Entity
@Table(name = "billing_subscription")
@Getter
public class Subscription extends DomainObject {

  /** The trial lasts this many days, counting the day it began (day 1) and the last (day 15). */
  public static final int TRIAL_DAYS = 15;

  @Id PartyId organizationId;

  /** Day 1 of the trial, in the zone of the church; null when the church never had one. */
  LocalDate trialStartedOn;

  protected Subscription() {
    // jpa only
  }

  public Subscription(PartyId organizationId, LocalDate trialStartedOn) {
    this.organizationId = organizationId;
    this.trialStartedOn = trialStartedOn;
  }

  /** The last day of the trial (day 15); null when the church never had one. */
  public LocalDate trialEndsOn() {
    return trialStartedOn == null ? null : trialStartedOn.plusDays(TRIAL_DAYS - 1L);
  }

  /** {@code TRIAL} through the last day of the trial, {@code FREE} from the next day: no grace. */
  public PlanStatus status(LocalDate today) {
    return trialEndsOn() != null && !today.isAfter(trialEndsOn())
        ? PlanStatus.TRIAL
        : PlanStatus.FREE;
  }

  /** Days of trial left counting {@code today}: 15 on the first day, 1 on the last, 0 after. */
  public int trialDaysLeft(LocalDate today) {
    return status(today) == PlanStatus.TRIAL
        ? (int) ChronoUnit.DAYS.between(today, trialEndsOn()) + 1
        : 0;
  }
}
