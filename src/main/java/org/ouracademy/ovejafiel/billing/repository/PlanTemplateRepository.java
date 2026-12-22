package org.ouracademy.ovejafiel.billing.repository;

import java.util.List;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplateId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanTemplateRepository extends JpaRepository<PlanTemplate, PlanTemplateId> {

  /** Every plan, from the cheapest. */
  List<PlanTemplate> findAllByOrderByPositionAsc();
}
