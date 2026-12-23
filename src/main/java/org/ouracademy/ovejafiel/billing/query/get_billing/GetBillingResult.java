package org.ouracademy.ovejafiel.billing.query.get_billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * The plan of the church: what it has, what it uses, and every plan with its price.
 *
 * @param maxPeople null when the plan has no maximum (and so for {@code maxLocations})
 * @param endsOn the last day of the trial; null when the church is not on it
 * @param daysLeft days of trial left counting today; null when the church is not on it
 * @param aiMessages messages the AI assistant answered this month (Lima)
 * @param maxAiMessages messages the plan allows each month
 * @param whatsappReminders WhatsApp reminders queued this month (Lima)
 * @param maxWhatsappReminders reminders the plan allows each month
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
    LocalDate endsOn,
    Integer daysLeft,
    int aiMessages,
    int maxAiMessages,
    int whatsappReminders,
    int maxWhatsappReminders,
    List<PlanResult> plans,
    List<FeatureResult> features) {

  /** A paid feature and whether the church may use it today. */
  public record FeatureResult(Feature feature, String name, boolean included) {}

  /**
   * @param monthlyPrice what a month costs, with taxes; 0 for the free plan
   * @param yearlyPrice what a year costs; null when the plan cannot be paid by the year
   */
  public record PlanResult(
      Plan plan,
      String name,
      Integer maxPeople,
      Integer maxLocations,
      BigDecimal monthlyPrice,
      BigDecimal yearlyPrice,
      int whatsappReminders,
      List<Feature> features) {}
}
