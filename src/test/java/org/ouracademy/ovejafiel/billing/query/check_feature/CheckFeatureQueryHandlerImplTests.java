package org.ouracademy.ovejafiel.billing.query.check_feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;

@ExtendWith(MockitoExtension.class)
class CheckFeatureQueryHandlerImplTests {

  @Mock Entitlements entitlements;

  InMemoryFeatureFlags flags = new InMemoryFeatureFlags();
  CheckFeatureQueryHandlerImpl handler;
  PartyId church = PartyId.generate();

  @BeforeEach
  void setUp() {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), true);
    handler = new CheckFeatureQueryHandlerImpl(entitlements, PlanTemplates.catalog(), flags);
  }

  @ParameterizedTest
  @EnumSource(
      value = Plan.class,
      names = {"BASIC", "COMPLETE"})
  void thePaidPlansMayExportToExcel(Plan plan) {
    on(plan, false);

    var result = handler.handle(new CheckFeatureQuery(church, Feature.EXCEL_EXPORT));

    assertThat(result.feature()).isEqualTo(Feature.EXCEL_EXPORT);
  }

  @Test
  void theFreePlanIsRefusedAPaidFeatureNamingTheCheapestPlanWithIt() {
    on(Plan.FREE, false);

    refused(
        Feature.EXCEL_EXPORT,
        "feature.excel_export",
        "El plan Gratis no incluye exportar a Excel. Pasa al plan Básico para tenerlo.");
  }

  @Test
  void aFeatureOfAHigherPlanIsRefusedNamingIt() {
    on(Plan.BASIC, false);

    refused(
        Feature.CHURCH_FEATURES,
        "feature.church_features",
        "El plan Básico no incluye correos a grupos, ofrendas, turnos y voluntarios."
            + " Pasa al plan Completo para tenerlos.");
  }

  @Test
  void theOwnNumberIsInNoPlanSoNoPlanIsNamed() {
    on(Plan.COMPLETE, false);

    refused(
        Feature.OWN_NUMBER,
        "feature.own_number",
        "El plan Completo no incluye número de WhatsApp propio.");
  }

  @Test
  void aChurchThatBoughtItsOwnNumberMayConnectIt() {
    on(Plan.BASIC, true);

    assertThat(handler.handle(new CheckFeatureQuery(church, Feature.OWN_NUMBER)).feature())
        .isEqualTo(Feature.OWN_NUMBER);
  }

  @Test
  void withTheFlagOffNothingIsReadAndNothingIsRefused() {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), false);

    handler.handle(new CheckFeatureQuery(church, Feature.EXCEL_EXPORT));

    verifyNoInteractions(entitlements);
  }

  private void on(Plan plan, boolean ownNumber) {
    var template = PlanTemplates.catalog().of(plan);
    when(entitlements.of(any()))
        .thenReturn(
            new Entitlements.State(
                church, plan, PlanStatus.ACTIVE, template, ownNumber, null, null));
  }

  private void refused(Feature feature, String code, String message) {
    assertThatThrownBy(() -> handler.handle(new CheckFeatureQuery(church, feature)))
        .isInstanceOfSatisfying(
            PlanLimitException.class,
            e -> {
              assertThat(e.getCode()).isEqualTo(code);
              assertThat(e.getMessage()).isEqualTo(message);
            });
  }
}
