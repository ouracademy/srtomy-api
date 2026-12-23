package org.ouracademy.ovejafiel.iam.query.find_nearest_permission_holders;

import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.iam.repository.RoleBindingRepository;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FindNearestPermissionHoldersQueryHandlerImpl
    implements FindNearestPermissionHoldersQueryHandler {

  private final RoleBindingRepository roleBindingRepository;

  @Override
  @Transactional(readOnly = true)
  public PermissionHoldersResult handle(FindNearestPermissionHoldersQuery query) {
    var excluded = query.excludedPersonId() == null ? null : query.excludedPersonId().value();
    return new PermissionHoldersResult(
        roleBindingRepository
            .findNearestHolders(query.nodeId().value(), query.permission().value(), excluded)
            .stream()
            .map(UserId::new)
            .toList());
  }
}
