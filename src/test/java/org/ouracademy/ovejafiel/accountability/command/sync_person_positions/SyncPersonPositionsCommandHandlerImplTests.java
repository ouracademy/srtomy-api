package org.ouracademy.ovejafiel.accountability.command.sync_person_positions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.accountability.AccountabilityFixtures.party;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.accountability.domain.Accountability;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType.Category;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityRepository;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityTypeRepository;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQuery;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQueryHandler;
import org.ouracademy.ovejafiel.party.domain.Party;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
@Story(value = "Accesos › Niveles de los cargos", issue = 119)
class SyncPersonPositionsCommandHandlerImplTests {

  @Mock AccountabilityTypeRepository accountabilityTypeRepository;
  @Mock AccountabilityRepository accountabilityRepository;
  @Mock AuthorizeAccessGrantQueryHandler authorizeAccessGrantQueryHandler;
  @Mock EntityManager entityManager;
  @InjectMocks SyncPersonPositionsCommandHandlerImpl handler;

  @Test
  @DisplayName("a la persona le quedan solo los cargos pedidos de la iglesia")
  @SuppressWarnings("unchecked")
  void keepsOnlyTheRequestedPositionsOfTheChurch() {
    var churchId = PartyId.generate();
    var church = party(churchId, "Iglesia");
    var person = party(PartyId.generate(), "Ana");
    var location = party(PartyId.generate(), "Sede");
    var pastor = new AccountabilityType("Pastor", church, Category.POSITION);
    var usher = new AccountabilityType("Ujier", church, Category.POSITION);
    var foreign = AccountabilityTypeId.generate();
    var heldUsher = new Accountability(person, location, usher);
    when(accountabilityRepository.findByParentIdAndChildId(location.getId(), person.getId()))
        .thenReturn(List.of(heldUsher));
    when(accountabilityTypeRepository.findByIdInAndPartyIdAndCategory(
            Set.of(pastor.getId(), foreign), churchId, Category.POSITION))
        .thenReturn(List.of(pastor));
    when(entityManager.getReference(Party.class, person.getId())).thenReturn(person);
    when(entityManager.getReference(Party.class, location.getId())).thenReturn(location);

    var result =
        handler.handle(
            new SyncPersonPositionsCommand(
                "me", person.getId(), location.getId(), churchId, Set.of(pastor.getId(), foreign)));

    assertThat(result).isEqualTo(new SyncPersonPositionsResult(1, 1));
    verify(accountabilityRepository).deleteAll(List.of(heldUsher));
    ArgumentCaptor<List<Accountability>> added = ArgumentCaptor.forClass(List.class);
    verify(accountabilityRepository).saveAll(added.capture());
    assertThat(added.getValue()).extracting(Accountability::getType).containsExactly(pastor);
  }

  @Test
  @DisplayName("una lista vacía le quita todos los cargos")
  void anEmptySetRemovesEveryPosition() {
    when(accountabilityRepository.findByParentIdAndChildId(any(), any())).thenReturn(List.of());

    var result =
        handler.handle(
            new SyncPersonPositionsCommand(
                "me", PartyId.generate(), PartyId.generate(), PartyId.generate(), Set.of()));

    assertThat(result).isEqualTo(new SyncPersonPositionsResult(0, 0));
    verify(accountabilityRepository).saveAll(anyList());
  }

  @Test
  @DisplayName("dar un cargo con acceso se autoriza en el nodo")
  void addingAPositionWithAccessIsAuthorizedOnTheNode() {
    var churchId = PartyId.generate();
    var church = party(churchId, "Iglesia");
    var person = party(PartyId.generate(), "Ana");
    var location = party(PartyId.generate(), "Sede");
    var pastor =
        new AccountabilityType(
            "Pastor", church, Category.POSITION, Set.of(PredefinedRoles.ADMIN), Set.of());
    when(accountabilityRepository.findByParentIdAndChildId(location.getId(), person.getId()))
        .thenReturn(List.of());
    when(accountabilityTypeRepository.findByIdInAndPartyIdAndCategory(
            Set.of(pastor.getId()), churchId, Category.POSITION))
        .thenReturn(List.of(pastor));
    when(entityManager.getReference(Party.class, person.getId())).thenReturn(person);
    when(entityManager.getReference(Party.class, location.getId())).thenReturn(location);

    handler.handle(
        new SyncPersonPositionsCommand(
            "me", person.getId(), location.getId(), churchId, Set.of(pastor.getId())));

    verify(authorizeAccessGrantQueryHandler)
        .handle(
            new AuthorizeAccessGrantQuery(
                "me", Set.of(PredefinedRoles.ADMIN), Set.of(), location.getId()));
  }

  @Test
  @DisplayName("dar un cargo sin nivel no pide autorización de accesos")
  void addingALabelNeedsNoAccessAuthorization() {
    var churchId = PartyId.generate();
    var church = party(churchId, "Iglesia");
    var person = party(PartyId.generate(), "Ana");
    var location = party(PartyId.generate(), "Sede");
    var usher = new AccountabilityType("Ujier", church, Category.POSITION);
    when(accountabilityRepository.findByParentIdAndChildId(location.getId(), person.getId()))
        .thenReturn(List.of());
    when(accountabilityTypeRepository.findByIdInAndPartyIdAndCategory(
            Set.of(usher.getId()), churchId, Category.POSITION))
        .thenReturn(List.of(usher));
    when(entityManager.getReference(Party.class, person.getId())).thenReturn(person);
    when(entityManager.getReference(Party.class, location.getId())).thenReturn(location);

    var result =
        handler.handle(
            new SyncPersonPositionsCommand(
                "me", person.getId(), location.getId(), churchId, Set.of(usher.getId())));

    // Only members.write, checked by the controller, is needed: iam.manage is never asked for.
    assertThat(result).isEqualTo(new SyncPersonPositionsResult(1, 0));
    verifyNoInteractions(authorizeAccessGrantQueryHandler);
  }

  @Test
  @DisplayName("quien no puede dar el nivel no cambia nada")
  void aCallerWhoCannotGrantTheLevelChangesNothing() {
    var churchId = PartyId.generate();
    var church = party(churchId, "Iglesia");
    var person = party(PartyId.generate(), "Ana");
    var location = party(PartyId.generate(), "Sede");
    var pastor =
        new AccountabilityType(
            "Pastor", church, Category.POSITION, Set.of(PredefinedRoles.ADMIN), Set.of());
    when(accountabilityRepository.findByParentIdAndChildId(location.getId(), person.getId()))
        .thenReturn(List.of());
    when(accountabilityTypeRepository.findByIdInAndPartyIdAndCategory(
            Set.of(pastor.getId()), churchId, Category.POSITION))
        .thenReturn(List.of(pastor));
    when(authorizeAccessGrantQueryHandler.handle(any())).thenThrow(new AccessDeniedException("no"));

    assertThatThrownBy(
            () ->
                handler.handle(
                    new SyncPersonPositionsCommand(
                        "me", person.getId(), location.getId(), churchId, Set.of(pastor.getId()))))
        .isInstanceOf(AccessDeniedException.class);
    verify(accountabilityRepository, never()).saveAll(anyList());
    verify(accountabilityRepository, never()).deleteAll(anyList());
  }

  @Test
  @DisplayName("quitar un cargo con acceso también se autoriza")
  void removingAPositionWithAccessIsAuthorizedToo() {
    var churchId = PartyId.generate();
    var church = party(churchId, "Iglesia");
    var person = party(PartyId.generate(), "Ana");
    var location = party(PartyId.generate(), "Sede");
    var pastor =
        new AccountabilityType(
            "Pastor", church, Category.POSITION, Set.of(PredefinedRoles.ADMIN), Set.of());
    when(accountabilityRepository.findByParentIdAndChildId(location.getId(), person.getId()))
        .thenReturn(List.of(new Accountability(person, location, pastor)));
    when(entityManager.getReference(Party.class, person.getId())).thenReturn(person);
    when(entityManager.getReference(Party.class, location.getId())).thenReturn(location);

    handler.handle(
        new SyncPersonPositionsCommand("me", person.getId(), location.getId(), churchId, Set.of()));

    verify(authorizeAccessGrantQueryHandler)
        .handle(
            new AuthorizeAccessGrantQuery(
                "me", Set.of(PredefinedRoles.ADMIN), Set.of(), location.getId()));
  }
}
