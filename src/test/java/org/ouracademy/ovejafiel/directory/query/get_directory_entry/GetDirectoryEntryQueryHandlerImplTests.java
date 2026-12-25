package org.ouracademy.ovejafiel.directory.query.get_directory_entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.ouracademy.ovejafiel.organization.OrganizationFixtures.organization;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.directory.query.ChurchAccess;
import org.ouracademy.ovejafiel.directory.query.DirectoryReader;
import org.ouracademy.ovejafiel.directory.query.DirectoryReader.Audience;
import org.ouracademy.ovejafiel.directory.query.NodeSchedules;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;
import org.springframework.security.access.AccessDeniedException;

class GetDirectoryEntryQueryHandlerImplTests {

  ChurchAccess churchAccess = mock(ChurchAccess.class);
  DirectoryReader reader = mock(DirectoryReader.class);
  NodeSchedules nodeSchedules = mock(NodeSchedules.class);
  FindChurchOfOrganizationQueryHandler findChurch =
      mock(FindChurchOfOrganizationQueryHandler.class);
  GetDirectoryEntryQueryHandlerImpl handler =
      new GetDirectoryEntryQueryHandlerImpl(churchAccess, reader, nodeSchedules, findChurch);

  PartyId church = PartyId.generate();
  PartyId groupId = PartyId.generate();
  Organization group = organization(groupId, "Jóvenes", Organization.Type.GROUP);
  Organization child = organization(PartyId.generate(), "Sub", Organization.Type.GROUP, group);

  @BeforeEach
  void setUp() {
    group.setSchedule("Sábados");
    when(findChurch.handle(any()))
        .thenReturn(Optional.of(new FindChurchOfOrganizationResult(church)));
    when(reader.nodes(List.of(groupId))).thenReturn(List.of(group));
    when(reader.childrenOf(groupId)).thenReturn(List.of(child));
    when(reader.teamByNode(any(), any(Audience.class)))
        .thenReturn(Map.of(groupId, List.of("Ana Ruiz")));
    when(reader.membersOf(groupId, Audience.CHURCH)).thenReturn(List.of("Beto Paz"));
  }

  GetDirectoryEntryResult entry(MemberVisibility visibility) {
    group.setMemberVisibility(visibility);
    return handler.handle(new GetDirectoryEntryQuery("me", groupId));
  }

  @Nested
  @Story(value = "Iglesia › Visibilidad", issue = 114)
  class AcceptanceCriteria {

    @Test
    @DisplayName("la información básica y los nodos hijos siempre se ven")
    void theBasicInformationAndTheChildrenAreAlwaysThere() {
      var result = entry(MemberVisibility.LEADERS);

      assertThat(result.node().name()).isEqualTo("Jóvenes");
      assertThat(result.node().schedule()).isEqualTo("Sábados");
      assertThat(result.node().team()).containsExactly("Ana Ruiz");
      assertThat(result.children()).extracting(c -> c.name()).containsExactly("Sub");
      verify(churchAccess).requireMember("me", church);
    }

    @Test
    @DisplayName(
        "un nodo público o de toda la iglesia muestra sus personas a cualquiera de la iglesia")
    void publicAndChurchNodesShowTheirPeopleToAnyoneInTheChurch() {
      for (var visibility : List.of(MemberVisibility.PUBLIC, MemberVisibility.CHURCH)) {
        var result = entry(visibility);

        assertThat(result.membersVisible()).isTrue();
        assertThat(result.members()).containsExactly("Beto Paz");
      }
    }

    @Test
    @DisplayName("solo miembros las muestra a sus miembros y a quien puede leer personas")
    void membersOnlyShowsThemToTheMembersAndToWhoCanReadPeople() {
      when(churchAccess.can("me", groupId, Permission.MEMBERS_READ)).thenReturn(false);
      when(churchAccess.isMemberOf("me", church, groupId)).thenReturn(false);
      assertThat(entry(MemberVisibility.MEMBERS).membersVisible()).isFalse();
      assertThat(entry(MemberVisibility.MEMBERS).members()).isEmpty();

      when(churchAccess.isMemberOf("me", church, groupId)).thenReturn(true);
      assertThat(entry(MemberVisibility.MEMBERS).membersVisible()).isTrue();

      when(churchAccess.isMemberOf("me", church, groupId)).thenReturn(false);
      when(churchAccess.can("me", groupId, Permission.MEMBERS_READ)).thenReturn(true);
      assertThat(entry(MemberVisibility.MEMBERS).membersVisible()).isTrue();
    }

    @Test
    @DisplayName(
        "solo líderes las muestra solo a quien puede leer personas, aunque otros sean miembros")
    void leadersOnlyShowsThemToWhoCanReadPeopleEvenIfTheyAreMembers() {
      when(churchAccess.isMemberOf("me", church, groupId)).thenReturn(true);
      when(churchAccess.can("me", groupId, Permission.MEMBERS_READ)).thenReturn(false);
      assertThat(entry(MemberVisibility.LEADERS).membersVisible()).isFalse();

      when(churchAccess.can("me", groupId, Permission.MEMBERS_READ)).thenReturn(true);
      var result = entry(MemberVisibility.LEADERS);
      assertThat(result.membersVisible()).isTrue();
      assertThat(result.members()).containsExactly("Beto Paz");
    }

    @Test
    @DisplayName("alguien de fuera de la iglesia recibe un rechazo")
    void someoneOutsideTheChurchIsDenied() {
      doThrow(new AccessDeniedException("no")).when(churchAccess).requireMember("me", church);

      assertThatThrownBy(() -> entry(MemberVisibility.PUBLIC))
          .isInstanceOf(AccessDeniedException.class);
      verify(reader, never()).nodes(any());
    }
  }

  @Test
  @DisplayName("las personas ocultas ni siquiera se leen")
  void hiddenPeopleAreNotEvenRead() {
    entry(MemberVisibility.LEADERS);

    verify(reader, never()).membersOf(any(), any());
  }

  @Test
  @DisplayName("un nodo que no existe no se encuentra")
  void anUnknownNodeIsNotFound() {
    when(findChurch.handle(any())).thenReturn(Optional.empty());

    assertThatThrownBy(() -> handler.handle(new GetDirectoryEntryQuery("me", groupId)))
        .isInstanceOf(NoSuchElementException.class);
  }
}
