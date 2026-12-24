package org.ouracademy.ovejafiel.notification.query.list_notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.domain.NotificationType;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.query.FindPersonResult;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQueryHandler;
import org.ouracademy.ovejafiel.user.domain.UserId;
import org.ouracademy.ovejafiel.user.query.UserResult;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class ListNotificationsQueryHandlerImplTests {

  static final Instant NOW = Instant.parse("2026-06-01T00:00:00Z");

  NotificationRepository repository = mock(NotificationRepository.class);
  FindUserBySubjectQueryHandler findUser = mock(FindUserBySubjectQueryHandler.class);
  FindPeopleByIdsQueryHandler findPeople = mock(FindPeopleByIdsQueryHandler.class);
  FindOrganizationByIdQueryHandler findOrganization = mock(FindOrganizationByIdQueryHandler.class);
  ListNotificationsQueryHandlerImpl handler =
      new ListNotificationsQueryHandlerImpl(
          repository, findUser, findPeople, findOrganization, Clock.fixed(NOW, ZoneOffset.UTC));

  UserId userId = UserId.generate();
  PartyId node = PartyId.generate();
  PartyId personId = PartyId.generate();

  @BeforeEach
  void setUp() {
    when(findUser.handle(any()))
        .thenReturn(Optional.of(new UserResult(userId, "auth0|ana", "ana@example.org", true)));
    when(findOrganization.handle(any())).thenReturn(Optional.empty());
  }

  @Test
  void asksForTheLast90DaysNewestFirstWhateverTheSortAsked() {
    var pageable = ArgumentCaptor.forClass(Pageable.class);
    when(repository.findByRecipientIdAndCreatedAtGreaterThanEqual(
            eq(userId), eq(Instant.parse("2026-03-03T00:00:00Z")), pageable.capture()))
        .thenReturn(new PageImpl<>(List.of()));

    handler.handle(
        new ListNotificationsQuery(
            "auth0|ana", PageRequest.of(1, 5, org.springframework.data.domain.Sort.by("x"))));

    assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
    assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
    assertThat(pageable.getValue().getSort().toString()).isEqualTo("createdAt: DESC,id: DESC");
  }

  @Test
  void aPersonRemovedFromTheChurchIsNotNamed() {
    when(repository.findByRecipientIdAndCreatedAtGreaterThanEqual(any(), any(), any()))
        .thenReturn(
            new PageImpl<>(
                List.of(
                    new Notification(
                        NotificationType.INVITATION_ACCEPTED,
                        userId,
                        node,
                        personId,
                        Map.of(),
                        NOW))));
    when(findPeople.handle(any())).thenReturn(List.of(person(true)));

    var notice =
        handler
            .handle(new ListNotificationsQuery("auth0|ana", PageRequest.of(0, 20)))
            .notifications()
            .getContent()
            .getFirst();

    assertThat(notice.text()).isEqualTo("Alguien aceptó tu invitación");
    assertThat(notice.target().personId()).isNull();
  }

  FindPersonResult person(boolean deleted) {
    return new FindPersonResult(
        personId,
        "Beto Pérez",
        "Beto",
        "Pérez",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        true,
        null,
        null,
        deleted);
  }
}
