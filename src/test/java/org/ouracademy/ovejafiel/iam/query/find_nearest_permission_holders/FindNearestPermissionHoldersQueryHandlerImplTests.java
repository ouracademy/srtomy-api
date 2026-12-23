package org.ouracademy.ovejafiel.iam.query.find_nearest_permission_holders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.repository.RoleBindingRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.domain.UserId;

@ExtendWith(MockitoExtension.class)
class FindNearestPermissionHoldersQueryHandlerImplTests {

  @Mock RoleBindingRepository roleBindingRepository;
  @InjectMocks FindNearestPermissionHoldersQueryHandlerImpl handler;

  @Test
  void looksForNobodyToExcludeWhenTheNoticeIsAboutNoPerson() {
    var node = PartyId.generate();
    var holder = UUID.randomUUID();
    when(roleBindingRepository.findNearestHolders(node.value(), "members.follow_up", null))
        .thenReturn(List.of(holder));

    var result =
        handler.handle(
            new FindNearestPermissionHoldersQuery(node, Permission.MEMBERS_FOLLOW_UP, null));

    assertThat(result.userIds()).containsExactly(new UserId(holder));
  }
}
