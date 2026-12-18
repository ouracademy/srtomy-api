package org.ouracademy.ovejafiel.billing.query.get_billing;

import java.math.BigDecimal;
import java.util.List;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * The plan of the church: what it has, what it uses, and every plan with its price.
 *
 * @param maxPeople null when the plan has no maximum (and so for {@code maxLocations})
 * @param plans every plan, in the order of their prices
 */
public record GetBillingResult(
    PartyId churchId,
    Plan plan,
    PlanStatus status,
    long people,
    long locations,
    Integer maxPeople,
    Integer maxLocations,
    String currency,
    List<PlanResult> plans) {

  /**
   * @param monthlyPrice what a month costs, with taxes; 0 for the free plan
   * @param yearlyPrice what a year costs; 0 for the free plan
   */
  public record PlanResult(
      Plan plan,
      String name,
      Integer maxPeople,
      Integer maxLocations,
      BigDecimal monthlyPrice,
      BigDecimal yearlyPrice) {}
}
