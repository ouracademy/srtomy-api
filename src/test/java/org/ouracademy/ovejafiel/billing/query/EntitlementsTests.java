package org.ouracademy.ovejafiel.billing.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.billing.domain.SubscriptionFixtures.subscription;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.domain.TrialPeriod;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;

@ExtendWith(MockitoExtension.class)
@Story(value = "Iglesia › Plan y pagos", issue = 213)
class EntitlementsTests {

  static final LocalDate DAY_ONE = LocalDate.of(2026, 3, 10);

  @Mock FindChurchOfOrganizationQueryHandler findChurch;
  @Mock SubscriptionRepository subscriptions;

  BillingProperties properties = new BillingProperties();
  PartyId node = PartyId.generate();
  PartyId church = PartyId.generate();

  @BeforeEach
  void setUp() {
    when(findChurch.handle(any()))
        .thenReturn(Optional.of(new FindChurchOfOrganizationResult(church)));
  }

  /** The clock says {@code day} at noon in Lima (UTC-5). */
  Entitlements on(LocalDate day) {
    var clock = Clock.fixed(day.atTime(17, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    return new Entitlements(findChurch, properties, subscriptions, PlanTemplates.catalog(), clock);
  }

  @Test
  @DisplayName("en la prueba la iglesia es Completo con sus topes, sin número propio")
  void onTrialTheChurchIsCompleteWithItsLimitsAndNoOwnNumber() {
    when(subscriptions.findById(church))
        .thenReturn(Optional.of(subscription(church, DAY_ONE, PlanTemplates.FREE)));

    var state = on(DAY_ONE.plusDays(4)).of(node);

    assertThat(state.status()).isEqualTo(PlanStatus.TRIAL);
    assertThat(state.plan()).isEqualTo(Plan.COMPLETE);
    assertThat(state.limits()).isSameAs(PlanTemplates.COMPLETE);
    assertThat(state.ownNumber()).isFalse();
    assertThat(state.trial()).isEqualTo(new TrialPeriod(DAY_ONE.plusDays(14), 11));
  }

  @Test
  @DisplayName("el día 16 la iglesia vuelve a Gratis, con sus topes y sin fecha de fin")
  void onDaySixteenTheChurchIsFree() {
    when(subscriptions.findById(church))
        .thenReturn(Optional.of(subscription(church, DAY_ONE, PlanTemplates.FREE)));

    var state = on(DAY_ONE.plusDays(15)).of(node);

    assertThat(state.status()).isEqualTo(PlanStatus.FREE);
    assertThat(state.plan()).isEqualTo(Plan.FREE);
    assertThat(state.limits()).isSameAs(PlanTemplates.FREE);
    assertThat(state.trial()).isNull();
  }

  @Test
  @DisplayName("una iglesia sin fila (creada antes de la prueba) está en Gratis")
  void aChurchWithoutARowIsFree() {
    when(subscriptions.findById(church)).thenReturn(Optional.empty());

    var state = on(DAY_ONE).of(node);

    assertThat(state.status()).isEqualTo(PlanStatus.FREE);
    assertThat(state.ownNumber()).isFalse();
  }

  @Test
  @DisplayName("tras la prueba la iglesia tiene el plan al que está enlazada, con sus topes")
  void afterTheTrialTheChurchHasThePlanItIsLinkedTo() {
    when(subscriptions.findById(church))
        .thenReturn(Optional.of(subscription(church, DAY_ONE, PlanTemplates.BASIC)));

    var state = on(DAY_ONE.plusDays(15)).of(node);

    assertThat(state.plan()).isEqualTo(Plan.BASIC);
    assertThat(state.status()).isEqualTo(PlanStatus.ACTIVE);
    assertThat(state.limits()).isSameAs(PlanTemplates.BASIC);
  }
}
