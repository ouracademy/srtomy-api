package org.ouracademy.ovejafiel.billing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import lombok.Getter;
import org.ouracademy.ovejafiel.shared.domain.DomainObject;

/**
 * What a plan includes and costs: the one place where these values live (ADR 0013). The plan of a
 * church, its limits, the landing and the portal all read them from here. Read only: a value
 * changes with a migration that updates the row, never from the app.
 */
@Entity
@Table(name = "billing_plan_template")
@Getter
public class PlanTemplate extends DomainObject {

  @Id PlanTemplateId id = PlanTemplateId.generate();

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  Plan code;

  /** Order of the plans, from the cheapest; it also says which plan comes next. */
  int position;

  /** How the end user calls the plan, in Spanish. */
  @Column(nullable = false)
  String name;

  /** Who the plan is for, in one sentence in Spanish. */
  @Column(nullable = false)
  String tagline;

  /** ISO 4217 code, such as PEN. */
  @Column(nullable = false)
  String currency;

  /** What a month costs, taxes included; 0 for the free plan. */
  @Column(nullable = false)
  BigDecimal monthlyPrice;

  /** What a year costs; null when the plan cannot be paid by the year. */
  BigDecimal yearlyPrice;

  /** Null means no maximum. */
  Integer maxPeople;

  /** Null means no maximum. */
  Integer maxLocations;

  /** Messages the AI assistant may answer for the church each month. */
  int aiMessages;

  /** Estimated dollars the AI assistant may cost the church in a month, inclusive. */
  @Column(nullable = false)
  BigDecimal aiMaxCostUsd;

  /** WhatsApp reminders a month; null when the plan has none. */
  Integer whatsappReminders;

  /** What the church's own WhatsApp number costs a month on top; null when the plan has none. */
  BigDecimal ownNumberMonthlyPrice;

  /** Whether the landing recommends this plan. */
  boolean highlighted;

  /** What else the plan includes, one line each, in Spanish, after its limits. */
  List<String> features;

  /** The paid features the plan includes: what billing lets the church use. */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  List<Feature> includedFeatures;

  /** WhatsApp reminders the plan allows each month; 0 when it has none. */
  public int maxWhatsappReminders() {
    return whatsappReminders == null ? 0 : whatsappReminders;
  }

  protected PlanTemplate() {
    // jpa only
  }

  /** A template as a migration would write it; the app itself only reads them. */
  @SuppressWarnings("java:S107") // one argument per column, as the migration writes the row
  public PlanTemplate(
      Plan code,
      int position,
      String name,
      String tagline,
      String currency,
      BigDecimal monthlyPrice,
      BigDecimal yearlyPrice,
      Integer maxPeople,
      Integer maxLocations,
      int aiMessages,
      BigDecimal aiMaxCostUsd,
      Integer whatsappReminders,
      BigDecimal ownNumberMonthlyPrice,
      boolean highlighted,
      List<String> features,
      List<Feature> includedFeatures) {
    this.code = code;
    this.position = position;
    this.name = name;
    this.tagline = tagline;
    this.currency = currency;
    this.monthlyPrice = monthlyPrice;
    this.yearlyPrice = yearlyPrice;
    this.maxPeople = maxPeople;
    this.maxLocations = maxLocations;
    this.aiMessages = aiMessages;
    this.aiMaxCostUsd = aiMaxCostUsd;
    this.whatsappReminders = whatsappReminders;
    this.ownNumberMonthlyPrice = ownNumberMonthlyPrice;
    this.highlighted = highlighted;
    this.features = List.copyOf(features);
    this.includedFeatures = List.copyOf(includedFeatures);
  }
}
