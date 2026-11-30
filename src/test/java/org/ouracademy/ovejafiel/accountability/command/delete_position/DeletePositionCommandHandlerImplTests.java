package org.ouracademy.ovejafiel.accountability.command.delete_position;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.accountability.AccountabilityFixtures.party;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType.Category;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityRepository;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityTypeRepository;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQuery;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class DeletePositionCommandHandlerImplTests {

  @Mock AccountabilityTypeRepository accountabilityTypeRepository;
  @Mock AccountabilityRepository accountabilityRepository;
  @Mock AuthorizeAccessGrantQueryHandler authorizeAccessGrantQueryHandler;
  @InjectMocks DeletePositionCommandHandlerImpl handler;

  @Test
  void closesTheAssignmentsAndDeletesThePosition() {
    var position =
        new AccountabilityType("Ujier", party(PartyId.generate(), "Iglesia"), Category.POSITION);
    when(accountabilityTypeRepository.findById(position.getId())).thenReturn(Optional.of(position));

    assertThat(handler.handle(new DeletePositionCommand("me", position.getId())).deleted())
        .isTrue();
    verify(accountabilityRepository).endAllByType(eq(position), any(LocalDateTime.class));
    verify(accountabilityTypeRepository).delete(position);
  }

  @Test
  void anUnknownPositionIsNotDeleted() {
    var id = AccountabilityTypeId.generate();
    when(accountabilityTypeRepository.findById(id)).thenReturn(Optional.empty());

    assertThat(handler.handle(new DeletePositionCommand("me", id)).deleted()).isFalse();
    verifyNoInteractions(accountabilityRepository);
  }

  @Test
  void deletingAPositionWithAccessIsAuthorizedAgainstItsLevel() {
    var churchId = PartyId.generate();
    var position =
        new AccountabilityType(
            "Pastor",
            party(churchId, "Iglesia"),
            Category.POSITION,
            Set.of(PredefinedRoles.ADMIN),
            Set.of());
    when(accountabilityTypeRepository.findById(position.getId())).thenReturn(Optional.of(position));

    handler.handle(new DeletePositionCommand("me", position.getId()));

    verify(authorizeAccessGrantQueryHandler)
        .handle(
            new AuthorizeAccessGrantQuery("me", Set.of(PredefinedRoles.ADMIN), Set.of(), churchId));
    verify(accountabilityTypeRepository).delete(position);
  }

  @Test
  void aCallerWhoCannotGrantTheLevelDeletesNothing() {
    var position =
        new AccountabilityType(
            "Pastor",
            party(PartyId.generate(), "Iglesia"),
            Category.POSITION,
            Set.of(PredefinedRoles.ADMIN),
            Set.of());
    when(accountabilityTypeRepository.findById(position.getId())).thenReturn(Optional.of(position));
    when(authorizeAccessGrantQueryHandler.handle(any())).thenThrow(new AccessDeniedException("no"));

    assertThatThrownBy(() -> handler.handle(new DeletePositionCommand("me", position.getId())))
        .isInstanceOf(AccessDeniedException.class);
    verify(accountabilityTypeRepository, never()).delete(any());
    verifyNoInteractions(accountabilityRepository);
  }
}
