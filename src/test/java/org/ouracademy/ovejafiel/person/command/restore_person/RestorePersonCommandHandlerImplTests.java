package org.ouracademy.ovejafiel.person.command.restore_person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.person.PersonFixtures.person;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.accountability.command.set_node_membership.SetNodeMembershipCommand;
import org.ouracademy.ovejafiel.accountability.command.set_node_membership.SetNodeMembershipCommandHandler;
import org.ouracademy.ovejafiel.accountability.domain.SystemAccountabilityTypes;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.FindOrganizationsOfMemberQueryHandler;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.OrganizationsOfMemberResult;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery.Resource;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.find_organization_ancestors.FindOrganizationAncestorsQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_ancestors.FindOrganizationAncestorsResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.domain.MemberState;
import org.ouracademy.ovejafiel.person.repository.PersonRepository;
import org.ouracademy.ovejafiel.shared.domain.ConflictException;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;

@ExtendWith(MockitoExtension.class)
class RestorePersonCommandHandlerImplTests {

  @Mock PersonRepository personRepository;
  @Mock FindOrganizationsOfMemberQueryHandler findOrganizationsOfMemberQueryHandler;
  @Mock SetNodeMembershipCommandHandler setNodeMembershipCommandHandler;
  @Mock FindOrganizationAncestorsQueryHandler findOrganizationAncestorsQueryHandler;
  @Mock CheckCapacityQueryHandler checkCapacityQueryHandler;
  @Mock FindChurchOfOrganizationQueryHandler findChurchOfOrganizationQueryHandler;

  RestorePersonCommandHandlerImpl handler;

  PartyId personId = PartyId.generate();
  PartyId nodeId = PartyId.generate();
  PartyId churchId = PartyId.generate();

  @BeforeEach
  void setUp() {
    handler =
        new RestorePersonCommandHandlerImpl(
            personRepository,
            findOrganizationsOfMemberQueryHandler,
            setNodeMembershipCommandHandler,
            findOrganizationAncestorsQueryHandler,
            checkCapacityQueryHandler,
            findChurchOfOrganizationQueryHandler);
  }

  @Test
  void handleClearsTheRemovalAndGivesANewVisitorMembership() {
    var ana = person(personId, "Ana", "Diaz");
    ana.delete();
    when(personRepository.findById(personId)).thenReturn(Optional.of(ana));
    when(findOrganizationsOfMemberQueryHandler.handle(any()))
        .thenReturn(new OrganizationsOfMemberResult(List.of()));
    when(findOrganizationAncestorsQueryHandler.handle(any()))
        .thenReturn(new FindOrganizationAncestorsResult(List.of(churchId)));

    var result = handler.handle(new RestorePersonCommand(personId, nodeId));

    assertThat(result.id()).isEqualTo(personId);
    assertThat(ana.getDeletedTime()).isNull();
    verify(setNodeMembershipCommandHandler)
        .handle(
            new SetNodeMembershipCommand(
                personId, nodeId, List.of(churchId), MemberState.VISITOR.typeId()));
  }

  @Test
  void handleOfAPersonAlreadyInTheNodeIsAConflictAndChangesNothing() {
    var ana = person(personId, "Ana", "Diaz");
    when(personRepository.findById(personId)).thenReturn(Optional.of(ana));
    when(findOrganizationsOfMemberQueryHandler.handle(any()))
        .thenReturn(new OrganizationsOfMemberResult(List.of(nodeId)));

    assertThatThrownBy(() -> handler.handle(new RestorePersonCommand(personId, nodeId)))
        .isInstanceOf(ConflictException.class)
        .extracting("code")
        .isEqualTo("PERSON_ALREADY_ACTIVE");
    verifyNoInteractions(setNodeMembershipCommandHandler);
  }

  @Test
  void handleOfAMissingPersonThrowsNotFound() {
    when(personRepository.findById(personId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> handler.handle(new RestorePersonCommand(personId, nodeId)))
        .isInstanceOf(NoSuchElementException.class);
  }

  @Test
  void aChurchWithoutRoomForOneMorePersonDoesNotBringThemBack() {
    var ana = person(personId, "Ana", "Diaz");
    ana.delete();
    when(personRepository.findById(personId)).thenReturn(Optional.of(ana));
    when(findOrganizationsOfMemberQueryHandler.handle(any()))
        .thenReturn(new OrganizationsOfMemberResult(List.of()));
    when(checkCapacityQueryHandler.handle(new CheckCapacityQuery(nodeId, Resource.PEOPLE)))
        .thenThrow(new PlanLimitException("limit.people", "El plan Gratis incluye hasta 50"));

    assertThatThrownBy(() -> handler.handle(new RestorePersonCommand(personId, nodeId)))
        .isInstanceOf(PlanLimitException.class);

    assertThat(ana.getDeletedTime()).isNotNull();
    verifyNoInteractions(setNodeMembershipCommandHandler);
  }

  @Test
  void someoneTheChurchAlreadyCountsNeedsNoRoom() {
    var ana = person(personId, "Ana", "Diaz");
    when(personRepository.findById(personId)).thenReturn(Optional.of(ana));
    when(findOrganizationsOfMemberQueryHandler.handle(any()))
        .thenReturn(new OrganizationsOfMemberResult(List.of()));
    when(findChurchOfOrganizationQueryHandler.handle(any()))
        .thenReturn(Optional.of(new FindChurchOfOrganizationResult(churchId)));
    when(personRepository.isActiveInChurch(
            personId, churchId, List.of(SystemAccountabilityTypes.MEMBER_PROGRESS_STATES)))
        .thenReturn(true);
    when(findOrganizationAncestorsQueryHandler.handle(any()))
        .thenReturn(new FindOrganizationAncestorsResult(List.of(churchId)));

    handler.handle(new RestorePersonCommand(personId, nodeId));

    verifyNoInteractions(checkCapacityQueryHandler);
  }
}
