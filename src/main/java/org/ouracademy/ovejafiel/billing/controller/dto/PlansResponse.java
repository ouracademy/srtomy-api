package org.ouracademy.ovejafiel.billing.controller.dto;

import java.math.BigDecimal;
import java.util.List;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansResult;

/**
 * The plans anyone can compare, as the plan templates write them.
 *
 * @param trialDays days of the trial every new church starts with, such as 15
 * @param trialPlan the plan whose limits the trial gives: COMPLETE
 * @param plans every plan, from the cheapest
 */
public record PlansResponse(int trialDays, Plan trialPlan, List<CatalogPlanResponse> plans) {

  /**
   * @param plan FREE, BASIC or COMPLETE
   * @param name how the plan is called for the end user, in Spanish
   * @param tagline who the plan is for, in one sentence
   * @param currency the currency of its prices, such as PEN
   * @param monthlyPrice what a month costs, taxes included; 0 for the free plan
   * @param yearlyPrice what a year costs; null when the plan cannot be paid by the year
   * @param maxPeople people the plan allows; null when it has no maximum
   * @param maxLocations locations (sedes) the plan allows; null when it has no maximum
   * @param aiMessages messages the AI assistant may answer each month
   * @param whatsappReminders WhatsApp reminders a month; null when the plan has none
   * @param ownNumberMonthlyPrice what the church's own WhatsApp number costs a month on top; null
   *     when the plan cannot add it
   * @param highlighted whether this is the plan to recommend
   * @param features what else the plan includes, one line each, after its limits
   */
  public record CatalogPlanResponse(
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

  public static PlansResponse from(ListPlansResult result) {
    return new PlansResponse(
        result.trialDays(),
        result.trialPlan(),
        result.plans().stream()
            .map(
                p ->
                    new CatalogPlanResponse(
                        p.plan(),
                        p.name(),
                        p.tagline(),
                        p.currency(),
                        p.monthlyPrice(),
                        p.yearlyPrice(),
                        p.maxPeople(),
                        p.maxLocations(),
                        p.aiMessages(),
                        p.whatsappReminders(),
                        p.ownNumberMonthlyPrice(),
                        p.highlighted(),
                        p.features()))
            .toList());
  }
}
