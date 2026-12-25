package org.ouracademy.ovejafiel.billing.controller.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingResult;

/**
 * The plan of a church.
 *
 * @param churchId the church the plan belongs to
 * @param plan the plan in force today: FREE, BASIC or COMPLETE
 * @param status where the church is with that plan: TRIAL during its first 15 days (it has the plan
 *     COMPLETE, minus its own WhatsApp number); otherwise FREE on the free plan and ACTIVE on a
 *     paid one
 * @param people people the church has, without the removed ones
 * @param locations locations (sedes) the church has
 * @param maxPeople people the plan allows; null when it has no maximum
 * @param maxLocations locations the plan allows; null when it has no maximum
 * @param currency the currency of every price, such as PEN
 * @param endsOn last day of the trial, as a date such as 2026-03-24; null unless the status is
 *     TRIAL
 * @param daysLeft days of trial left counting today (15 on the first day, 1 on the last); null
 *     unless the status is TRIAL
 * @param aiMessages messages the AI assistant answered for the church this month (the calendar of
 *     Lima)
 * @param maxAiMessages messages the AI assistant may answer each month on the plan
 * @param whatsappReminders WhatsApp reminders queued for the church this month (the calendar of
 *     Lima); higher than maxWhatsappReminders when the plan dropped during the month, such as at
 *     the end of the trial
 * @param maxWhatsappReminders WhatsApp reminders the plan allows each month; 0 when it has none
 * @param plans every plan with what it includes and what it costs, to compare them
 * @param features every paid feature and whether the church may use it today with its plan
 */
public record BillingResponse(
    UUID churchId,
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
    List<PlanResponse> plans,
    List<FeatureResponse> features) {

  /**
   * @param name how the plan is called for the end user
   * @param monthlyPrice what a month costs, taxes included; 0 for the free plan
   * @param yearlyPrice what a year costs; null when the plan cannot be paid by the year
   * @param whatsappReminders WhatsApp reminders a month; 0 when the plan has none
   * @param features the paid features the plan includes: EXCEL_EXPORT or CHURCH_FEATURES
   */
  public record PlanResponse(
      Plan plan,
      String name,
      Integer maxPeople,
      Integer maxLocations,
      BigDecimal monthlyPrice,
      BigDecimal yearlyPrice,
      int whatsappReminders,
      List<Feature> features) {}

  /**
   * @param feature EXCEL_EXPORT, CHURCH_FEATURES or OWN_NUMBER
   * @param name how the feature is called for the end user, in Spanish
   * @param included whether the church may use it today
   */
  public record FeatureResponse(Feature feature, String name, boolean included) {}

  public static BillingResponse from(GetBillingResult result) {
    var trial = result.trial();
    return new BillingResponse(
        result.churchId().value(),
        result.plan(),
        result.status(),
        result.people(),
        result.locations(),
        result.maxPeople(),
        result.maxLocations(),
        result.currency(),
        trial == null ? null : trial.endsOn(),
        trial == null ? null : trial.daysLeft(),
        result.aiMessages(),
        result.maxAiMessages(),
        result.whatsappReminders(),
        result.maxWhatsappReminders(),
        result.plans().stream()
            .map(
                p ->
                    new PlanResponse(
                        p.plan(),
                        p.name(),
                        p.maxPeople(),
                        p.maxLocations(),
                        p.monthlyPrice(),
                        p.yearlyPrice(),
                        p.whatsappReminders(),
                        p.features()))
            .toList(),
        result.features().stream()
            .map(f -> new FeatureResponse(f.feature(), f.name(), f.included()))
            .toList());
  }
}
