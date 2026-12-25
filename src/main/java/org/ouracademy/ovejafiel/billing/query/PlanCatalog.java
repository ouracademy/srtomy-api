package org.ouracademy.ovejafiel.billing.query;

import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.repository.PlanTemplateRepository;
import org.springframework.stereotype.Component;

/**
 * The plan templates (ADR 0013): what each plan includes and costs, read from {@code
 * billing_plan_template}. Every part of the module that needs a price or a limit asks here, once
 * per operation; nothing is kept between requests.
 */
@Component
@RequiredArgsConstructor
public class PlanCatalog {

  private final PlanTemplateRepository templates;

  /** Every plan, from the cheapest, read now. */
  public Plans read() {
    return new Plans(templates.findAllByOrderByPositionAsc());
  }
}
