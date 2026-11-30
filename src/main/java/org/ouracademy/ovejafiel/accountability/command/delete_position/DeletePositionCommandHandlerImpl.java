package org.ouracademy.ovejafiel.accountability.command.delete_position;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityType;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityRepository;
import org.ouracademy.ovejafiel.accountability.repository.AccountabilityTypeRepository;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQuery;
import org.ouracademy.ovejafiel.iam.query.authorize_access_grant.AuthorizeAccessGrantQueryHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DeletePositionCommandHandlerImpl implements DeletePositionCommandHandler {

  private final AccountabilityTypeRepository accountabilityTypeRepository;
  private final AccountabilityRepository accountabilityRepository;
  private final AuthorizeAccessGrantQueryHandler authorizeAccessGrantQueryHandler;

  @Override
  @Transactional
  public DeletePositionResult handle(DeletePositionCommand command) {
    var position =
        accountabilityTypeRepository
            .findById(command.positionId())
            .filter(AccountabilityType::isPosition);
    position
        .filter(AccountabilityType::hasAccess)
        .ifPresent(
            type ->
                authorizeAccessGrantQueryHandler.handle(
                    new AuthorizeAccessGrantQuery(
                        command.subject(),
                        type.getRoleIds(),
                        type.getPermissions(),
                        type.getParty().getId())));
    position.ifPresent(
        type -> {
          // Who held it stays as history; the position itself is soft deleted (@SQLDelete).
          accountabilityRepository.endAllByType(type, LocalDateTime.now());
          accountabilityTypeRepository.delete(type);
        });
    return new DeletePositionResult(position.isPresent());
  }
}
