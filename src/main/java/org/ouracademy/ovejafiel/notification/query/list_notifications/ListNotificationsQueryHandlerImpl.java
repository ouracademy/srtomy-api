package org.ouracademy.ovejafiel.notification.query.list_notifications;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.notification.domain.Notification;
import org.ouracademy.ovejafiel.notification.query.list_notifications.NotificationResult.Screen;
import org.ouracademy.ovejafiel.notification.query.list_notifications.NotificationResult.Target;
import org.ouracademy.ovejafiel.notification.repository.NotificationRepository;
import org.ouracademy.ovejafiel.organization.query.FindOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.query.FindPersonResult;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_ids.FindPeopleByIdsQueryHandler;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQuery;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ListNotificationsQueryHandlerImpl implements ListNotificationsQueryHandler {

  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

  private final NotificationRepository notificationRepository;
  private final FindUserBySubjectQueryHandler findUserBySubjectQueryHandler;
  private final FindPeopleByIdsQueryHandler findPeopleByIdsQueryHandler;
  private final FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public ListNotificationsResult handle(ListNotificationsQuery query) {
    var pageable =
        PageRequest.of(
            query.pageable().getPageNumber(), query.pageable().getPageSize(), NEWEST_FIRST);
    var user = findUserBySubjectQueryHandler.handle(new FindUserBySubjectQuery(query.subject()));
    if (user.isEmpty()) {
      return new ListNotificationsResult(Page.empty(pageable));
    }
    var page =
        notificationRepository.findByRecipientIdAndCreatedAtGreaterThanEqual(
            user.get().id(), Notification.oldestKept(clock.instant()), pageable);
    var people = peopleNames(page.getContent());
    var nodes = nodeNames(page.getContent());
    return new ListNotificationsResult(
        page.map(notification -> toResult(notification, people, nodes)));
  }

  /** A person removed from the church is not named any more. */
  private Map<PartyId, String> peopleNames(List<Notification> notifications) {
    var ids =
        notifications.stream()
            .map(Notification::getAboutPersonId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    return findPeopleByIdsQueryHandler.handle(new FindPeopleByIdsQuery(ids)).stream()
        .filter(person -> !person.deleted())
        .collect(Collectors.toMap(FindPersonResult::id, FindPersonResult::name));
  }

  private Map<PartyId, String> nodeNames(List<Notification> notifications) {
    return notifications.stream()
        .map(Notification::getOrganizationId)
        .distinct()
        .map(id -> findOrganizationByIdQueryHandler.handle(new FindOrganizationByIdQuery(id)))
        .flatMap(Optional::stream)
        .collect(Collectors.toMap(FindOrganizationResult::id, FindOrganizationResult::name));
  }

  private static NotificationResult toResult(
      Notification notification, Map<PartyId, String> people, Map<PartyId, String> nodes) {
    var nodeId = notification.getOrganizationId();
    var personName = people.get(notification.getAboutPersonId());
    var target =
        personName == null
            ? new Target(Screen.ORGANIZATION, nodeId, null)
            : new Target(Screen.PERSON, nodeId, notification.getAboutPersonId());
    return new NotificationResult(
        notification.getId(),
        notification.getType(),
        notification.getType().title(),
        notification.getType().text(personName, nodes.get(nodeId)),
        notification.getCreatedAt(),
        notification.getReadAt() != null,
        target);
  }
}
