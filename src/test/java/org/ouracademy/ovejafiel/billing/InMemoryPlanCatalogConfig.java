package org.ouracademy.ovejafiel.billing;

import org.ouracademy.ovejafiel.billing.repository.PlanTemplateRepository;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Swaps the plan catalog for {@link InMemoryPlanCatalog}, and counts the reads of the templates
 * ({@link TemplateReads}). Like {@code InMemoryFlagsConfig}: tests that import it share one
 * context, so each test sets the limits it depends on and resets them after.
 */
@TestConfiguration
public class InMemoryPlanCatalogConfig {
  @Bean
  @Primary
  InMemoryPlanCatalog inMemoryPlanCatalog(PlanTemplateRepository templates) {
    return new InMemoryPlanCatalog(templates);
  }

  @Bean
  TemplateReads templateReads() {
    return new TemplateReads();
  }

  @Bean
  HibernatePropertiesCustomizer countTemplateReads(TemplateReads reads) {
    return properties -> properties.put("hibernate.session_factory.statement_inspector", reads);
  }
}
