package org.ouracademy.ovejafiel.billing.query.list_plans;

import java.math.BigDecimal;
import java.util.List;
import org.ouracademy.ovejafiel.billing.domain.Plan;

/**
 * The public catalog of plans.
 *
 * @param trialDays days of the trial a new church starts with
 * @param trialPlan the plan whose limits the trial gives
 * @param plans every plan, from the cheapest
 */
public record ListPlansResult(int trialDays, Plan trialPlan, List<PlanResult> plans) {

  /** One plan as its template writes it, without the internal cost cap of the assistant. */
  public record PlanResult(
      Plan plan,
      String name,
      String tagline,
      String currency,
      BigDecimal monthlyPrice,
      BigDecimal yearlyPrice,
      Integer maxPeople,
      Integer maxLocations,
      int aiMessages,
      Integer whatsappReminders,
      BigDecimal ownNumberMonthlyPrice,
      boolean highlighted,
      List<String> features) {}
}
