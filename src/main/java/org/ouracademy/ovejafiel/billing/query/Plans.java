package org.ouracademy.ovejafiel.billing.query;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToIntFunction;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;

/**
 * The plan templates as one operation read them ({@link PlanCatalog#read()}), from the cheapest:
 * every question it asks about plans is answered from this one read.
 */
public record Plans(List<PlanTemplate> all) {

  /**
   * @throws NoSuchElementException when the plan has no template (a migration is missing)
   */
  public PlanTemplate of(Plan plan) {
    return all.stream()
        .filter(template -> template.getCode() == plan)
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("No template for the plan " + plan));
  }

  /** The cheapest plan that includes {@code feature}; none if no plan does. */
  public Optional<PlanTemplate> cheapestWith(Feature feature) {
    return all.stream()
        .filter(template -> template.getIncludedFeatures().contains(feature))
        .findFirst();
  }

  /** The first plan after {@code plan} that holds more people; none if no plan does. */
  public Optional<PlanTemplate> nextWithMorePeople(Plan plan) {
    return nextWithMore(plan, template -> unlimitedIfNull(template.getMaxPeople()));
  }

  /** The first plan after {@code plan} that holds more locations; none if no plan does. */
  public Optional<PlanTemplate> nextWithMoreLocations(Plan plan) {
    return nextWithMore(plan, template -> unlimitedIfNull(template.getMaxLocations()));
  }

  private static int unlimitedIfNull(Integer maximum) {
    return Objects.requireNonNullElse(maximum, Integer.MAX_VALUE);
  }

  private Optional<PlanTemplate> nextWithMore(Plan plan, ToIntFunction<PlanTemplate> maximum) {
    var from = of(plan);
    return all.stream()
        .filter(template -> template.getPosition() > from.getPosition())
        .filter(template -> maximum.applyAsInt(template) > maximum.applyAsInt(from))
        .findFirst();
  }
}
