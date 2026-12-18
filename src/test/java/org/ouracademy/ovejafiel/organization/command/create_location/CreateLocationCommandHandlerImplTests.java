package org.ouracademy.ovejafiel.organization.command.create_location;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery.Resource;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQueryHandler;
import org.ouracademy.ovejafiel.organization.OrganizationFixtures;
import org.ouracademy.ovejafiel.organization.command.OrganizationInfo;
import org.ouracademy.ovejafiel.organization.command.OrganizationWriter;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;

@ExtendWith(MockitoExtension.class)
class CreateLocationCommandHandlerImplTests {

  @Mock OrganizationWriter organizationWriter;
  @Mock CheckCapacityQueryHandler checkCapacityQueryHandler;

  CreateLocationCommandHandlerImpl handler;

  PartyId churchId = PartyId.generate();
  OrganizationInfo info = new OrganizationInfo("Sede Norte", null, null, null);

  @BeforeEach
  void setUp() {
    handler = new CreateLocationCommandHandlerImpl(organizationWriter, checkCapacityQueryHandler);
  }

  @Test
  void theChurchPlanIsAskedForRoomForOneMoreLocationBeforeCreatingIt() {
    when(organizationWriter.create(any(), any(), any()))
        .thenReturn(
            OrganizationFixtures.organization(
                PartyId.generate(), "Sede Norte", Organization.Type.LOCATION));

    handler.handle(new CreateLocationCommand(info, churchId));

    verify(checkCapacityQueryHandler).handle(new CheckCapacityQuery(churchId, Resource.LOCATIONS));
    verify(organizationWriter).create(info, Organization.Type.LOCATION, churchId);
  }

  @Test
  void aChurchWithoutRoomForOneMoreLocationCreatesNothing() {
    when(checkCapacityQueryHandler.handle(any()))
        .thenThrow(new PlanLimitException("limit.locations", "El plan Gratis incluye 1 sede"));

    assertThatThrownBy(() -> handler.handle(new CreateLocationCommand(info, churchId)))
        .isInstanceOf(PlanLimitException.class);
    verifyNoInteractions(organizationWriter);
  }
}
