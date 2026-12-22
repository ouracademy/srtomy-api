package org.ouracademy.ovejafiel.billing.query.check_feature;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CheckFeatureQueryHandlerImpl implements CheckFeatureQueryHandler {

  private final Entitlements entitlements;
  private final PlanCatalog catalog;
  private final FeatureFlags featureFlags;

  @Override
  @Transactional(readOnly = true)
  public CheckFeatureResult handle(CheckFeatureQuery query) {
    var feature = query.feature();
    if (featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      var state = entitlements.of(query.organizationId());
      if (!state.includes(feature)) {
        throw new PlanLimitException(feature.code(), message(state.limits().getName(), feature));
      }
    }
    return new CheckFeatureResult(feature);
  }

  /** What the plan lacks and which plan has it, in Spanish. */
  private String message(String plan, Feature feature) {
    var label = feature.label();
    var move =
        catalog
            .cheapestWith(feature)
            .map(
                next -> " Pasa al plan " + next.getName() + " para tener" + feature.pronoun() + ".")
            .orElse("");
    return "El plan "
        + plan
        + " no incluye "
        + label.substring(0, 1).toLowerCase(Locale.ROOT)
        + label.substring(1)
        + "."
        + move;
  }
}
