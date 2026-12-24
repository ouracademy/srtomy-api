package org.ouracademy.ovejafiel.invitation.command.accept_invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.accountability.domain.SystemAccountabilityTypes.IS_PART_OF;
import static org.ouracademy.ovejafiel.accountability.domain.SystemAccountabilityTypes.VISITOR;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.ouracademy.ovejafiel.accountability.AccountabilityFixtures;
import org.ouracademy.ovejafiel.accountability.command.create_accountability.CreateAccountabilityCommand;
import org.ouracademy.ovejafiel.accountability.command.create_accountability.CreateAccountabilityCommandHandler;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.accountability.query.PositionResult;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.FindOrganizationsOfMemberQueryHandler;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.OrganizationsOfMemberResult;
import org.ouracademy.ovejafiel.accountability.query.get_person_accountabilities.GetPersonAccountabilitiesQueryHandler;
import org.ouracademy.ovejafiel.accountability.query.get_positions_of_person.GetPositionsOfPersonQueryHandler;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQuery;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQueryHandler;
import org.ouracademy.ovejafiel.invitation.InvitationFixtures;
import org.ouracademy.ovejafiel.invitation.command.InvitationRules;
import org.ouracademy.ovejafiel.invitation.domain.Invitation;
import org.ouracademy.ovejafiel.invitation.domain.InvitationId;
import org.ouracademy.ovejafiel.invitation.domain.InvitationStatus;
import org.ouracademy.ovejafiel.invitation.repository.InvitationRepository;
import org.ouracademy.ovejafiel.notification.command.notify.NotifyCommandHandler;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommand;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommandHandler;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonResult;
import org.ouracademy.ovejafiel.person.domain.Person;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;
import org.ouracademy.ovejafiel.user.command.link_user_to_person.LinkUserToPersonCommand;
import org.ouracademy.ovejafiel.user.command.link_user_to_person.LinkUserToPersonCommandHandler;
import org.ouracademy.ovejafiel.user.domain.AppUser;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.ouracademy.ovejafiel.user.query.UserResult;
import org.ouracademy.ovejafiel.user.query.find_linked_person.FindLinkedPersonQueryHandler;
import org.ouracademy.ovejafiel.user.query.find_linked_person.FindLinkedPersonResult;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.security.access.AccessDeniedException;

class AcceptInvitationCommandHandlerImplTests {

  InvitationRepository invitationRepository = mock(InvitationRepository.class);
  FindUserBySubjectQueryHandler findUser = mock(FindUserBySubjectQueryHandler.class);
  FindChurchOfOrganizationQueryHandler findChurch =
      mock(FindChurchOfOrganizationQueryHandler.class);
  FindLinkedPersonQueryHandler findLinkedPerson = mock(FindLinkedPersonQueryHandler.class);
  LinkUserToPersonCommandHandler linkUser = mock(LinkUserToPersonCommandHandler.class);
  CreatePersonCommandHandler createPerson = mock(CreatePersonCommandHandler.class);
  CreateAccountabilityCommandHandler createAccountability =
      mock(CreateAccountabilityCommandHandler.class);
  FindOrganizationsOfMemberQueryHandler findNodesOfMember =
      mock(FindOrganizationsOfMemberQueryHandler.class);
  GetPositionsOfPersonQueryHandler getPositions = mock(GetPositionsOfPersonQueryHandler.class);
  AuthorizeQueryHandler authorize = mock(AuthorizeQueryHandler.class);
  GetPersonAccountabilitiesQueryHandler getPersonAccountabilities =
      mock(GetPersonAccountabilitiesQueryHandler.class);
  AuthorizeAccessGrantQueryHandler authorizeAccessGrant =
      mock(AuthorizeAccessGrantQueryHandler.class);
  NotifyCommandHandler notify = mock(NotifyCommandHandler.class);
  EntityManager entityManager = mock(EntityManager.class);
  AcceptInvitationCommandHandlerImpl handler =
      new AcceptInvitationCommandHandlerImpl(
          invitationRepository,
          findUser,
          findChurch,
          findLinkedPerson,
          linkUser,
          createPerson,
          createAccountability,
          findNodesOfMember,
          getPositions,
          authorize,
          new InvitationRules(authorizeAccessGrant, getPersonAccountabilities),
          notify,
          entityManager);

  PartyId church = PartyId.generate();
  PartyId node = PartyId.generate();
  UserId userId = UserId.generate();
  InvitationId invitationId = InvitationId.generate();
  AppUser inviter = InvitationFixtures.user("auth0|pastor", "pastor@example.org");
  Organization nodeEntity = InvitationFixtures.organization(node, "Sede");

  @BeforeEach
  void setUp() {
    when(findUser.handle(any()))
        .thenReturn(Optional.of(new UserResult(userId, "auth0|bob", "bob@example.org", true)));
    when(findChurch.handle(any()))
        .thenReturn(Optional.of(new FindChurchOfOrganizationResult(church)));
    when(findLinkedPerson.handle(any())).thenReturn(Optional.empty());
    when(findNodesOfMember.handle(any()))
        .thenReturn(new OrganizationsOfMemberResult(List.of(node)));
    when(getPositions.handle(any())).thenReturn(List.of());
    when(entityManager.getReference(org.mockito.ArgumentMatchers.eq(AppUser.class), any()))
        .thenReturn(InvitationFixtures.user("auth0|bob", "bob@example.org"));
  }

  Invitation invitation(
      String email, AccountabilityType position, Person person, LocalDateTime expires) {
    var invitation =
        InvitationFixtures.invitation(email, nodeEntity, position, person, inviter, expires);
    when(invitationRepository.findById(invitationId)).thenReturn(Optional.of(invitation));
    return invitation;
  }

  Invitation pending() {
    return invitation("bob@example.org", null, null, LocalDateTime.now().plusDays(3));
  }

  AccountabilityType position(PartyId id, boolean withAccess) {
    var type = mock(AccountabilityType.class);
    when(type.getId()).thenReturn(AccountabilityTypeId.generate());
    when(type.getName()).thenReturn("Ujier");
    when(type.getParty()).thenReturn(AccountabilityFixtures.party(id, "Iglesia"));
    when(type.hasAccess()).thenReturn(withAccess);
    when(type.getRoleIds())
        .thenReturn(withAccess ? Set.of(PredefinedRoles.COLLABORATOR) : Set.of());
    when(type.getPermissions()).thenReturn(Set.of());
    return type;
  }

  AcceptInvitationCommand command() {
    return new AcceptInvitationCommand("auth0|bob", invitationId);
  }

  @Nested
  @Story(value = "Accesos › Invitaciones", issue = 120)
  class AcceptanceCriteria {

    @Test
    @DisplayName("al aceptar se crea la persona, se vincula a la cuenta y recibe el cargo")
    void aNewPersonIsCreatedLinkedAndGivenThePosition() {
      var type = position(church, true);
      var invitation = invitation("Bob@Example.org", type, null, LocalDateTime.now().plusDays(3));
      var personId = PartyId.generate();
      when(createPerson.handle(any())).thenReturn(new CreatePersonResult(personId));

      var result = handler.handle(command());

      assertThat(result).isEqualTo(new AcceptInvitationResult(node, church, personId));
      var created = ArgumentCaptor.forClass(CreatePersonCommand.class);
      verify(createPerson).handle(created.capture());
      assertThat(created.getValue().info().firstName()).isEqualTo("Beto");
      assertThat(created.getValue().info().email()).isEqualTo("Bob@Example.org");
      assertThat(created.getValue().positionIds()).isEmpty();
      assertThat(created.getValue().organizationId()).isEqualTo(node);
      verify(linkUser).handle(new LinkUserToPersonCommand(userId, personId, church));
      verify(createAccountability)
          .handle(new CreateAccountabilityCommand(personId, node, type.getId()));
      assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    }

    @Test
    @DisplayName("si invitó a un cargo con acceso, se revisa de nuevo el acceso de quien invitó")
    void theInvitersAccessIsCheckedAgainWhenTheyInvitedToAPositionWithAccess() {
      var type = position(church, true);
      invitation("bob@example.org", type, null, LocalDateTime.now().plusDays(3));
      when(createPerson.handle(any())).thenReturn(new CreatePersonResult(PartyId.generate()));

      handler.handle(command());

      verify(authorizeAccessGrant)
          .handle(
              new AuthorizeAccessGrantQuery(
                  "auth0|pastor",
                  Set.of(PredefinedRoles.COLLABORATOR),
                  Set.of(),
                  node,
                  Permission.INVITATIONS_SEND));
    }

    @Test
    @DisplayName("si quien invitó perdió su acceso, la invitación ya no vale")
    void anInviterWhoLostTheirAccessInvalidatesTheInvitation() {
      var type = position(church, true);
      var invitation = invitation("bob@example.org", type, null, LocalDateTime.now().plusDays(3));
      when(authorizeAccessGrant.handle(any())).thenThrow(new AccessDeniedException("no"));

      assertThatThrownBy(() -> handler.handle(command()))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("ya no puede");
      verify(linkUser, never()).handle(any());
      assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.PENDING);
    }

    @Test
    @DisplayName("sin cargo, basta que quien invitó todavía pueda invitar")
    void withoutAPositionTheInviterOnlyNeedsToStillBeAbleToInvite() {
      pending();
      when(createPerson.handle(any())).thenReturn(new CreatePersonResult(PartyId.generate()));

      handler.handle(command());

      verify(authorize)
          .handle(new AuthorizeQuery("auth0|pastor", node, Permission.INVITATIONS_SEND));
      verify(createAccountability, never()).handle(any());
    }

    @Test
    @DisplayName("una persona que ya existe se vincula sin crear otra")
    void anExistingPersonIsLinkedWithoutCreatingAnother() {
      var person = new Person();
      var personId = PartyId.generate();
      org.springframework.test.util.ReflectionTestUtils.setField(person, "id", personId);
      invitation("bob@example.org", null, person, LocalDateTime.now().plusDays(3));

      var result = handler.handle(command());

      assertThat(result.personId()).isEqualTo(personId);
      verify(createPerson, never()).handle(any());
      verify(linkUser).handle(new LinkUserToPersonCommand(userId, personId, church));
    }

    @Test
    @DisplayName("un usuario que ya tiene su persona la conserva y entra al nodo")
    void aUserWhoAlreadyHasAPersonKeepsItAndJoinsTheNode() {
      var existing = PartyId.generate();
      when(findLinkedPerson.handle(any()))
          .thenReturn(Optional.of(new FindLinkedPersonResult(existing)));
      when(findNodesOfMember.handle(any()))
          .thenReturn(new OrganizationsOfMemberResult(List.of(PartyId.generate())));
      pending();

      var result = handler.handle(command());

      assertThat(result.personId()).isEqualTo(existing);
      verify(createPerson, never()).handle(any());
      verify(linkUser, never()).handle(any());
      verify(createAccountability).handle(new CreateAccountabilityCommand(existing, node, VISITOR));
      verify(createAccountability)
          .handle(new CreateAccountabilityCommand(existing, node, IS_PART_OF));
    }

    @Test
    @DisplayName(
        "un usuario vinculado a otra persona no acepta una invitación para alguien distinto")
    void aUserWithAnotherPersonCannotAcceptAnInvitationForADifferentOne() {
      var person = new Person();
      org.springframework.test.util.ReflectionTestUtils.setField(person, "id", PartyId.generate());
      invitation("bob@example.org", null, person, LocalDateTime.now().plusDays(3));
      when(findLinkedPerson.handle(any()))
          .thenReturn(Optional.of(new FindLinkedPersonResult(PartyId.generate())));

      assertThatThrownBy(() -> handler.handle(command()))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("otra ficha");
    }

    @Test
    @DisplayName("un cargo que ya tiene no se le da dos veces")
    void aPositionAlreadyHeldIsNotGivenTwice() {
      var type = position(church, false);
      invitation("bob@example.org", type, null, LocalDateTime.now().plusDays(3));
      var existing = PartyId.generate();
      when(findLinkedPerson.handle(any()))
          .thenReturn(Optional.of(new FindLinkedPersonResult(existing)));
      var held = new PositionResult(type.getId(), "Ujier", church, Set.of(), Set.of());
      when(getPositions.handle(any())).thenReturn(List.of(held));

      handler.handle(command());

      verify(createAccountability, never()).handle(any());
    }

    @Test
    @DisplayName("una invitación sin nombre toma el nombre de quien acepta")
    void aNamelessInvitationTakesTheNameOfWhoAccepts() {
      var invitation =
          InvitationFixtures.invitation(
              "bob@example.org", nodeEntity, null, null, inviter, LocalDateTime.now().plusDays(3));
      org.springframework.test.util.ReflectionTestUtils.setField(invitation, "firstName", null);
      org.springframework.test.util.ReflectionTestUtils.setField(invitation, "lastName", null);
      when(invitationRepository.findById(invitationId)).thenReturn(Optional.of(invitation));
      when(createPerson.handle(any())).thenReturn(new CreatePersonResult(PartyId.generate()));

      handler.handle(new AcceptInvitationCommand("auth0|bob", invitationId, " Beto ", "Pérez"));

      var created = ArgumentCaptor.forClass(CreatePersonCommand.class);
      verify(createPerson).handle(created.capture());
      assertThat(created.getValue().info().firstName()).isEqualTo("Beto");
      assertThat(created.getValue().info().lastName()).isEqualTo("Pérez");
    }

    @Test
    @DisplayName("una invitación sin nombre pide el nombre para aceptarla")
    void aNamelessInvitationNeedsTheNameToBeAccepted() {
      var invitation =
          InvitationFixtures.invitation(
              "bob@example.org", nodeEntity, null, null, inviter, LocalDateTime.now().plusDays(3));
      org.springframework.test.util.ReflectionTestUtils.setField(invitation, "firstName", null);
      org.springframework.test.util.ReflectionTestUtils.setField(invitation, "lastName", null);
      when(invitationRepository.findById(invitationId)).thenReturn(Optional.of(invitation));

      assertThatThrownBy(() -> handler.handle(command()))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("nombre");
      verify(linkUser, never()).handle(any());
    }

    @Test
    @DisplayName("el nombre de la invitación gana sobre el que se escribe")
    void theNameOfTheInvitationWinsOverTheOneTyped() {
      pending();
      when(createPerson.handle(any())).thenReturn(new CreatePersonResult(PartyId.generate()));

      handler.handle(new AcceptInvitationCommand("auth0|bob", invitationId, "Otro", "Nombre"));

      var created = ArgumentCaptor.forClass(CreatePersonCommand.class);
      verify(createPerson).handle(created.capture());
      assertThat(created.getValue().info().firstName()).isEqualTo("Beto");
    }

    @Test
    @DisplayName("otro correo recibe un rechazo")
    void anotherEmailIsDenied() {
      pending();
      when(findUser.handle(any()))
          .thenReturn(Optional.of(new UserResult(userId, "auth0|eve", "eve@example.org", true)));

      assertThatThrownBy(() -> handler.handle(command()))
          .isInstanceOf(AccessDeniedException.class)
          .hasMessageContaining("bob@example.org");
      verify(linkUser, never()).handle(any());
    }

    @Test
    @DisplayName("un correo sin verificar recibe un rechazo")
    void anUnverifiedEmailIsDenied() {
      pending();
      when(findUser.handle(any()))
          .thenReturn(Optional.of(new UserResult(userId, "auth0|bob", "bob@example.org", false)));

      assertThatThrownBy(() -> handler.handle(command())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("una invitación vencida se rechaza")
    void anExpiredInvitationIsRejected() {
      invitation("bob@example.org", null, null, LocalDateTime.now().minusMinutes(1));

      assertThatThrownBy(() -> handler.handle(command()))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("venció");
    }
  }

  @Test
  @DisplayName("una invitación que no existe no se encuentra")
  void anUnknownInvitationIsNotFound() {
    when(invitationRepository.findById(invitationId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> handler.handle(command())).isInstanceOf(NoSuchElementException.class);
  }

  @Test
  @DisplayName("un usuario desconocido debe iniciar sesión de nuevo")
  void anUnknownUserMustSignInAgain() {
    pending();
    when(findUser.handle(any())).thenReturn(Optional.empty());

    assertThatThrownBy(() -> handler.handle(command())).isInstanceOf(AccessDeniedException.class);
  }
}
