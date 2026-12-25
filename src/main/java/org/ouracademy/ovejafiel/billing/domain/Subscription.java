package org.ouracademy.ovejafiel.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import lombok.Getter;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.domain.DomainObject;

/**
 * What a church has with its plan: the template it is linked to (ADR 0013) and the day its trial
 * began. Whether the trial is still going is computed from that day and today, never stored; the
 * trial gives the limits of {@code COMPLETE} without changing the link.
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

  /** The plan the church is on, outside the trial. */
  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "plan_template_id")
  PlanTemplate plan;

  protected Subscription() {
    // jpa only
  }

  Subscription(PartyId organizationId, LocalDate trialStartedOn, PlanTemplate plan) {
    this.organizationId = organizationId;
    this.trialStartedOn = trialStartedOn;
    this.plan = plan;
  }

  /** The last day of the trial (day 15); null when the church never had one. */
  public LocalDate trialEndsOn() {
    return trialStartedOn == null ? null : trialStartedOn.plusDays(TRIAL_DAYS - 1L);
  }

  /** Whether {@code today} is a day of the trial: through its last day, with no grace. */
  public boolean onTrial(LocalDate today) {
    return trialEndsOn() != null && !today.isAfter(trialEndsOn());
  }

  /**
   * {@code TRIAL} through the last day of the trial; from the next day {@code FREE} on the free
   * plan and {@code ACTIVE} on a paid one.
   */
  public PlanStatus status(LocalDate today) {
    if (onTrial(today)) {
      return PlanStatus.TRIAL;
    }
    return plan.getCode() == Plan.FREE ? PlanStatus.FREE : PlanStatus.ACTIVE;
  }

  /** Days of trial left counting {@code today}: 15 on the first day, 1 on the last, 0 after. */
  public int trialDaysLeft(LocalDate today) {
    return onTrial(today) ? (int) ChronoUnit.DAYS.between(today, trialEndsOn()) + 1 : 0;
  }

  /** The trial going on {@code today}; none after its last day or when there never was one. */
  public Optional<TrialPeriod> trial(LocalDate today) {
    return onTrial(today)
        ? Optional.of(new TrialPeriod(trialEndsOn(), trialDaysLeft(today)))
        : Optional.empty();
  }
}
