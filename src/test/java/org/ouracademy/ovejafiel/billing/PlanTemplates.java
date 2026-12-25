package org.ouracademy.ovejafiel.billing;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.math.BigDecimal;
import java.util.List;
import org.mockito.quality.Strictness;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.billing.repository.PlanTemplateRepository;

/**
 * Plan templates for unit tests, with the limits the tests reason about. What the database really
 * holds is pinned by {@code PlanCatalogIntegrationTests}, against the migration.
 */
public final class PlanTemplates {

  public static final PlanTemplate FREE =
      template(Plan.FREE, 1, "Gratis", "0", null, 50, 1, 20, "1.00", null);
  public static final PlanTemplate BASIC =
      template(Plan.BASIC, 2, "Básico", "45", "450", 150, 1, 150, "4.86", "49");
  public static final PlanTemplate COMPLETE =
      template(Plan.COMPLETE, 3, "Completo", "99", "990", null, null, 800, "10.69", "49");

  public static final List<PlanTemplate> ALL = List.of(FREE, BASIC, COMPLETE);

  private PlanTemplates() {}

  /** A catalog that answers {@link #ALL} without a database. */
  public static PlanCatalog catalog() {
    var repository =
        mock(PlanTemplateRepository.class, withSettings().strictness(Strictness.LENIENT));
    when(repository.findAllByOrderByPositionAsc()).thenReturn(ALL);
    return new PlanCatalog(repository);
  }

  @SuppressWarnings("java:S107") // one argument per limit that differs between the plans
  private static PlanTemplate template(
      Plan code,
      int position,
      String name,
      String monthly,
      String yearly,
      Integer maxPeople,
      Integer maxLocations,
      int aiMessages,
      String aiMaxCostUsd,
      String ownNumber) {
    return new PlanTemplate(
        code,
        position,
        name,
        "Para probar.",
        "PEN",
        new BigDecimal(monthly),
        yearly == null ? null : new BigDecimal(yearly),
        maxPeople,
        maxLocations,
        aiMessages,
        new BigDecimal(aiMaxCostUsd),
        null,
        ownNumber == null ? null : new BigDecimal(ownNumber),
        code == Plan.COMPLETE,
        List.of(),
        switch (code) {
          case FREE -> List.of();
          case BASIC -> List.of(Feature.EXCEL_EXPORT);
          case COMPLETE -> List.of(Feature.EXCEL_EXPORT, Feature.CHURCH_FEATURES);
        });
  }
}
