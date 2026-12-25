package org.ouracademy.ovejafiel.billing.query.check_capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery.Resource;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQueryHandler;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsResult;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQueryHandler;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleResult;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;

@ExtendWith(MockitoExtension.class)
class CheckCapacityQueryHandlerImplTests {

  @Mock FindChurchOfOrganizationQueryHandler findChurch;
  @Mock CountPeopleQueryHandler countPeople;
  @Mock CountLocationsQueryHandler countLocations;
  @Mock SubscriptionRepository subscriptions;

  InMemoryFeatureFlags flags = new InMemoryFeatureFlags();
  CheckCapacityQueryHandlerImpl handler;
  PartyId node = PartyId.generate();
  PartyId church = PartyId.generate();

  @BeforeEach
  void setUp() {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), true);
    var catalog = PlanTemplates.catalog();
    handler =
        new CheckCapacityQueryHandlerImpl(
            new Entitlements(
                findChurch, new BillingProperties(), subscriptions, catalog, Clock.systemUTC()),
            countPeople,
            countLocations,
            flags);
    org.mockito.Mockito.lenient()
        .when(findChurch.handle(any()))
        .thenReturn(Optional.of(new FindChurchOfOrganizationResult(church)));
  }

  @Test
  void aFreeChurchWithRoomIsTold() {
    when(countPeople.handle(any())).thenReturn(new CountPeopleResult(49));

    var result = handler.handle(new CheckCapacityQuery(node, Resource.PEOPLE));

    assertThat(result.used()).isEqualTo(49);
    assertThat(result.max()).isEqualTo(50);
  }

  @Test
  void theFiftyFirstPersonIsRefusedNamingTheBasicPlan() {
    when(countPeople.handle(any())).thenReturn(new CountPeopleResult(50));

    assertThatThrownBy(() -> handler.handle(new CheckCapacityQuery(node, Resource.PEOPLE)))
        .isInstanceOfSatisfying(
            PlanLimitException.class,
            e -> {
              assertThat(e.getCode()).isEqualTo("limit.people");
              assertThat(e.getMessage())
                  .contains("plan Gratis incluye hasta 50 personas")
                  .contains("plan Básico");
            });
  }

  @Test
  void theSecondLocationIsRefusedNamingTheCompletePlan() {
    when(countLocations.handle(any())).thenReturn(new CountLocationsResult(1));

    assertThatThrownBy(() -> handler.handle(new CheckCapacityQuery(node, Resource.LOCATIONS)))
        .isInstanceOfSatisfying(
            PlanLimitException.class,
            e -> {
              assertThat(e.getCode()).isEqualTo("limit.locations");
              assertThat(e.getMessage())
                  .contains("plan Gratis incluye 1 sede")
                  .contains("plan Completo");
            });
  }

  @Test
  void anyNodeAnswersForItsChurch() {
    when(countPeople.handle(
            new org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQuery(church)))
        .thenReturn(new CountPeopleResult(50));

    var query = new CheckCapacityQuery(node, Resource.PEOPLE);

    assertThatThrownBy(() -> handler.handle(query)).isInstanceOf(PlanLimitException.class);
  }

  @Test
  void withTheFlagOffNothingIsCountedAndNothingIsRefused() {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), false);

    handler.handle(new CheckCapacityQuery(node, Resource.PEOPLE));
    handler.handle(new CheckCapacityQuery(node, Resource.LOCATIONS));

    verifyNoInteractions(countPeople, countLocations, findChurch);
  }

  @Test
  void aNodeThatDoesNotExistIsNotFound() {
    when(findChurch.handle(any())).thenReturn(Optional.empty());

    var query = new CheckCapacityQuery(node, Resource.PEOPLE);

    assertThatThrownBy(() -> handler.handle(query)).isInstanceOf(NoSuchElementException.class);
  }
}
