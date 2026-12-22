package org.ouracademy.ovejafiel.billing.query;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.repository.PlanTemplateRepository;
import org.springframework.stereotype.Component;

/**
 * The plan templates (ADR 0013): what each plan includes and costs, read from {@code
 * billing_plan_template}. Every part of the module that needs a price or a limit asks here.
 */
@Component
@RequiredArgsConstructor
public class PlanCatalog {

  private final PlanTemplateRepository templates;

  /** Every plan, from the cheapest. */
  public List<PlanTemplate> all() {
    return templates.findAllByOrderByPositionAsc();
  }

  /**
   * @throws NoSuchElementException when the plan has no template (a migration is missing)
   */
  public PlanTemplate of(Plan plan) {
    return all().stream()
        .filter(template -> template.getCode() == plan)
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("No template for the plan " + plan));
  }

  /** The cheapest plan that includes {@code feature}; none if no plan does. */
  public Optional<PlanTemplate> cheapestWith(Feature feature) {
    return all().stream()
        .filter(template -> template.getIncludedFeatures().contains(feature))
        .findFirst();
  }

  /** The first plan after {@code plan} that holds more people; none if no plan does. */
  public Optional<PlanTemplate> nextWithMorePeople(Plan plan) {
    return nextWithMore(plan, PlanTemplate::getMaxPeople);
  }

  /** The first plan after {@code plan} that holds more locations; none if no plan does. */
  public Optional<PlanTemplate> nextWithMoreLocations(Plan plan) {
    return nextWithMore(plan, PlanTemplate::getMaxLocations);
  }

  private Optional<PlanTemplate> nextWithMore(Plan plan, Function<PlanTemplate, Integer> maximum) {
    var plans = all();
    var from =
        plans.stream()
            .filter(template -> template.getCode() == plan)
            .findFirst()
            .orElseThrow(() -> new NoSuchElementException("No template for the plan " + plan));
    var current = maximum.apply(from);
    if (current == null) {
      return Optional.empty();
    }
    return plans.stream()
        .filter(template -> template.getPosition() > from.getPosition())
        .filter(
            template -> {
              var max = maximum.apply(template);
              return max == null || max > current;
            })
        .findFirst();
  }
}
