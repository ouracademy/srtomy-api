package org.ouracademy.ovejafiel.billing.query;

import java.time.Clock;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.billing.domain.TrialPeriod;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.stereotype.Component;

/**
 * Reads what the plan of a church allows right now. The plan belongs to the church, so any node of
 * its tree gives the same answer: the template the church is linked to (ADR 0013), or {@code
 * COMPLETE} during the 15-day trial. A church with no row is on {@code FREE}. Nothing can be paid
 * yet (ouracademy/srtomy-api#214).
 */
@Component
@RequiredArgsConstructor
public class Entitlements {

  /** The plan whose limits a church has during its trial. */
  public static final Plan TRIAL_PLAN = Plan.COMPLETE;

  private final FindChurchOfOrganizationQueryHandler findChurch;
  private final BillingProperties properties;
  private final SubscriptionRepository subscriptions;
  private final PlanCatalog catalog;
  private final Clock clock;

  /**
   * @param limits the template of the plan in force: what it includes
   * @param plans every plan, as read for this state
   * @param ownNumber whether the church may connect a WhatsApp number of its own: an extra that
   *     only a purchase gives, never a plan or the trial
   * @param trial the trial going on; null when the church is not on it
   */
  public record State(
      PartyId churchId,
      Plan plan,
      PlanStatus status,
      PlanTemplate limits,
      boolean ownNumber,
      TrialPeriod trial,
      Plans plans) {

    /** Whether the church may use {@code feature} today. */
    public boolean includes(Feature feature) {
      return feature == Feature.OWN_NUMBER
          ? ownNumber
          : limits.getIncludedFeatures().contains(feature);
    }
  }

  /**
   * @throws NoSuchElementException when {@code organizationId} is not a node
   */
  public State of(PartyId organizationId) {
    var churchId =
        findChurch
            .handle(new FindChurchOfOrganizationQuery(organizationId))
            .orElseThrow(
                () ->
                    new NoSuchElementException("Organization not found: " + organizationId.value()))
            .churchId();
    var today = properties.today(clock);
    // Read before the subscription: its lazy plan is then already loaded, so an operation reads the
    // templates once. Every caller is in a transaction.
    var plans = catalog.read();
    return subscriptions
        .findById(churchId)
        .map(subscription -> of(churchId, subscription, today, plans))
        .orElseGet(
            () ->
                new State(
                    churchId, Plan.FREE, PlanStatus.FREE, plans.of(Plan.FREE), false, null, plans));
  }

  private State of(PartyId churchId, Subscription subscription, LocalDate today, Plans plans) {
    var trial = subscription.trial(today).orElse(null);
    if (trial != null) {
      // During the trial the church is Complete, minus what is bought apart (the own number).
      return new State(
          churchId, TRIAL_PLAN, PlanStatus.TRIAL, plans.of(TRIAL_PLAN), false, trial, plans);
    }
    var plan = subscription.getPlan().getCode();
    return new State(
        churchId, plan, subscription.status(today), plans.of(plan), false, null, plans);
  }
}
