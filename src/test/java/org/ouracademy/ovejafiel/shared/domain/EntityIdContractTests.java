package org.ouracademy.ovejafiel.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityId;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.accountability.domain.MemberStateEventId;
import org.ouracademy.ovejafiel.complaint.domain.ComplaintId;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.EventNoticeId;
import org.ouracademy.ovejafiel.event.domain.SubEventCheckInId;
import org.ouracademy.ovejafiel.iam.domain.IamRoleId;
import org.ouracademy.ovejafiel.iam.domain.RoleBindingId;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.ouracademy.ovejafiel.user.domain.UserPersonLinkId;
import tools.jackson.databind.ObjectMapper;

/**
 * Every {@link EntityId} record (PartyId, EventId, ...) is expected to behave the same way; this
 * exercises that shared contract once instead of duplicating the same tests per record.
 */
class EntityIdContractTests {

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  static Stream<Arguments> idTypes() {
    return Stream.of(
        idType("PartyId", PartyId::generate, PartyId::new),
        idType("EventId", EventId::generate, EventId::new),
        idType("AccountabilityId", AccountabilityId::generate, AccountabilityId::new),
        idType("AccountabilityTypeId", AccountabilityTypeId::generate, AccountabilityTypeId::new),
        idType("ComplaintId", ComplaintId::generate, ComplaintId::new),
        idType("UserId", UserId::generate, UserId::new),
        idType("UserPersonLinkId", UserPersonLinkId::generate, UserPersonLinkId::new),
        idType("IamRoleId", IamRoleId::generate, IamRoleId::new),
        idType("RoleBindingId", RoleBindingId::generate, RoleBindingId::new),
        idType("MemberStateEventId", MemberStateEventId::generate, MemberStateEventId::new),
        idType("EventNoticeId", EventNoticeId::generate, EventNoticeId::new),
        idType("SubEventCheckInId", SubEventCheckInId::generate, SubEventCheckInId::new));
  }

  private static Arguments idType(
      String name, Supplier<? extends EntityId> generate, Function<UUID, ? extends EntityId> of) {
    return Arguments.of(name, generate, of);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  void generateProducesAUuidV7(
      String name, Supplier<? extends EntityId> generate, Function<UUID, ? extends EntityId> of) {
    assertThat(generate.get().value().version()).isEqualTo(7);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  void generateProducesDistinctValues(
      String name, Supplier<? extends EntityId> generate, Function<UUID, ? extends EntityId> of) {
    assertThat(generate.get()).isNotEqualTo(generate.get());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  void sameUuidMeansEqualIds(
      String name, Supplier<? extends EntityId> generate, Function<UUID, ? extends EntityId> of) {
    var uuid = UUID.randomUUID();

    assertThat(of.apply(uuid)).isEqualTo(of.apply(uuid));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  void serializesAsAPlainUuidString(
      String name, Supplier<? extends EntityId> generate, Function<UUID, ? extends EntityId> of)
      throws Exception {
    var id = generate.get();

    var json = OBJECT_MAPPER.writeValueAsString(id);

    assertThat(json).isEqualTo("\"" + id.value() + "\"");
  }
}
