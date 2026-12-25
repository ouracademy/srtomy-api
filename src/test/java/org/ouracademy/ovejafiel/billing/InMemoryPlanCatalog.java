package org.ouracademy.ovejafiel.billing;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.billing.query.Plans;
import org.ouracademy.ovejafiel.billing.repository.PlanTemplateRepository;

/**
 * The real catalog with some limits lowered in memory, so a test reaches them quickly and the rows
 * of the database never change, however the run ends. The real values are pinned by {@code
 * PlanCatalogIntegrationTests}.
 */
public class InMemoryPlanCatalog extends PlanCatalog {

  private record Limits(
      Integer maxPeople, Integer aiMessages, BigDecimal aiMaxCostUsd, Integer whatsappReminders) {}

  private static final Limits NONE = new Limits(null, null, null, null);

  private final Map<Plan, Limits> overrides = new EnumMap<>(Plan.class);

  InMemoryPlanCatalog(PlanTemplateRepository templates) {
    super(templates);
  }

  public synchronized void maxPeople(Plan plan, int people) {
    var now = overrides.getOrDefault(plan, NONE);
    overrides.put(
        plan, new Limits(people, now.aiMessages(), now.aiMaxCostUsd(), now.whatsappReminders()));
  }

  public synchronized void aiCaps(Plan plan, int messages, BigDecimal maxCostUsd) {
    var now = overrides.getOrDefault(plan, NONE);
    overrides.put(plan, new Limits(now.maxPeople(), messages, maxCostUsd, now.whatsappReminders()));
  }

  public synchronized void whatsappReminders(Plan plan, int reminders) {
    var now = overrides.getOrDefault(plan, NONE);
    overrides.put(
        plan, new Limits(now.maxPeople(), now.aiMessages(), now.aiMaxCostUsd(), reminders));
  }

  public synchronized void reset() {
    overrides.clear();
  }

  @Override
  public synchronized Plans read() {
    return new Plans(super.read().all().stream().map(this::overridden).toList());
  }

  /** A copy: changing the entity Hibernate manages would write it to the database. */
  private PlanTemplate overridden(PlanTemplate template) {
    var limits = overrides.get(template.getCode());
    if (limits == null) {
      return template;
    }
    return new PlanTemplate(
        template.getCode(),
        template.getPosition(),
        template.getName(),
        template.getTagline(),
        template.getCurrency(),
        template.getMonthlyPrice(),
        template.getYearlyPrice(),
        limits.maxPeople() != null ? limits.maxPeople() : template.getMaxPeople(),
        template.getMaxLocations(),
        Objects.requireNonNullElse(limits.aiMessages(), template.getAiMessages()),
        Objects.requireNonNullElse(limits.aiMaxCostUsd(), template.getAiMaxCostUsd()),
        limits.whatsappReminders() != null
            ? limits.whatsappReminders()
            : template.getWhatsappReminders(),
        template.getOwnNumberMonthlyPrice(),
        template.isHighlighted(),
        template.getFeatures(),
        template.getIncludedFeatures());
  }
}
