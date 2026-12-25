package org.ouracademy.ovejafiel.organization.query.find_sole_location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.repository.OrganizationRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;

@ExtendWith(MockitoExtension.class)
class FindSoleLocationQueryHandlerImplTests {

  @Mock OrganizationRepository organizationRepository;

  FindSoleLocationQueryHandlerImpl handler;

  PartyId churchId = PartyId.generate();

  @BeforeEach
  void setUp() {
    handler = new FindSoleLocationQueryHandlerImpl(organizationRepository);
  }

  @Test
  void handleOfAChurchWithOneLocationGivesIt() {
    var id = PartyId.generate();
    locationsAre(organization(id, "Sede", Organization.Type.LOCATION));

    assertThat(handler.handle(new FindSoleLocationQuery(churchId)))
        .contains(new FindSoleLocationResult(id));
  }

  @Test
  void handleOfAChurchWithTwoLocationsIsEmpty() {
    locationsAre(
        organization(PartyId.generate(), "Sede", Organization.Type.LOCATION),
        organization(PartyId.generate(), "Norte", Organization.Type.LOCATION));

    assertThat(handler.handle(new FindSoleLocationQuery(churchId))).isEmpty();
  }

  private void locationsAre(Organization... locations) {
    when(organizationRepository.findTop2ByParentIdAndType(churchId, Organization.Type.LOCATION))
        .thenReturn(List.of(locations));
  }
}
