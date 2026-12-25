package org.ouracademy.ovejafiel.event.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.event.command.create_event.CreateEventCommand;
import org.ouracademy.ovejafiel.event.command.create_event.CreateEventCommandHandler;
import org.ouracademy.ovejafiel.event.command.delete_event.DeleteEventCommand;
import org.ouracademy.ovejafiel.event.command.delete_event.DeleteEventCommandHandler;
import org.ouracademy.ovejafiel.event.command.edit_event.EditEventCommand;
import org.ouracademy.ovejafiel.event.command.edit_event.EditEventCommandHandler;
import org.ouracademy.ovejafiel.event.command.post_event_notice.PostEventNoticeCommand;
import org.ouracademy.ovejafiel.event.command.post_event_notice.PostEventNoticeCommandHandler;
import org.ouracademy.ovejafiel.event.controller.dto.EditEventRequest;
import org.ouracademy.ovejafiel.event.controller.dto.EditEventResponse;
import org.ouracademy.ovejafiel.event.controller.dto.EventDeleteRequest;
import org.ouracademy.ovejafiel.event.controller.dto.EventNoticeRequest;
import org.ouracademy.ovejafiel.event.controller.dto.EventNoticeResponse;
import org.ouracademy.ovejafiel.event.controller.dto.EventRequest;
import org.ouracademy.ovejafiel.event.controller.dto.EventResponse;
import org.ouracademy.ovejafiel.event.domain.AccessLevel;
import org.ouracademy.ovejafiel.event.domain.EventChangeOption;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.query.FindEventResult;
import org.ouracademy.ovejafiel.event.query.authorize_event.AuthorizeEventQuery;
import org.ouracademy.ovejafiel.event.query.authorize_event.AuthorizeEventQueryHandler;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQuery;
import org.ouracademy.ovejafiel.event.query.find_event_by_id.FindEventByIdQueryHandler;
import org.ouracademy.ovejafiel.event.query.list_event_notices.ListEventNoticesQuery;
import org.ouracademy.ovejafiel.event.query.list_event_notices.ListEventNoticesQueryHandler;
import org.ouracademy.ovejafiel.event.query.search_events.SearchEventsQuery;
import org.ouracademy.ovejafiel.event.query.search_events.SearchEventsQueryHandler;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Event endpoints. The {@code events/{id}/attendance} endpoints live in the attendance module's own
 * controller.
 */
@RestController
@RequestMapping("events")
@AllArgsConstructor
@Tag(name = "events")
public class EventController {

  SearchEventsQueryHandler searchEventsQueryHandler;
  FindEventByIdQueryHandler findEventByIdQueryHandler;
  CreateEventCommandHandler createEventCommandHandler;
  DeleteEventCommandHandler deleteEventCommandHandler;
  EditEventCommandHandler editEventCommandHandler;
  PostEventNoticeCommandHandler postEventNoticeCommandHandler;
  ListEventNoticesQueryHandler listEventNoticesQueryHandler;
  AuthorizeEventQueryHandler authorizeEventQueryHandler;
  AuthorizeQueryHandler authorizeQueryHandler;
  FeatureFlags featureFlags;

  /**
   * Lists the events and courses of a node between two moments. Every occurrence of a recurring
   * event comes as its own event. Needs {@code events.read} on the node.
   *
   * @param organizationId Id of the node (church, location, group or ministry) whose events are
   *     listed.
   * @param start Start of the range: date and time in UTC, without offset (2026-03-01T00:00:00).
   *     Required.
   * @param end End of the range: date and time in UTC, without offset (2026-03-31T23:59:59).
   *     Required.
   */
  @GetMapping
  public List<EventResponse> findAll(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = true) UUID organizationId,
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
    authorizeQueryHandler.handle(
        new AuthorizeQuery(jwt.getSubject(), new PartyId(organizationId), Permission.EVENTS_READ));
    return searchEventsQueryHandler
        .handle(
            new SearchEventsQuery(
                new PartyId(organizationId),
                start.atZone(ZoneId.of("UTC")),
                end.atZone(ZoneId.of("UTC"))))
        .stream()
        .map(this::response)
        .toList();
  }

  /**
   * Gets one event or course. Returns its name, time, place, description, speakers, recurrence and
   * the node it belongs to; 404 when it does not exist, 403 when the caller cannot view it.
   *
   * @param id Id of the event or course.
   */
  @GetMapping("{id}")
  public ResponseEntity<EventResponse> findById(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    authorizeOnEvent(jwt, id, AccessLevel.VIEWER);
    return ResponseEntity.of(
        findEventByIdQueryHandler
            .handle(new FindEventByIdQuery(new EventId(id)))
            .map(this::response));
  }

  /**
   * Creates an event or course in a node and returns its id. Needs {@code events.write} on the
   * node; a sub-event also needs edit rights on its mega event.
   */
  @PostMapping
  @ResponseStatus(code = HttpStatus.CREATED)
  public UUID create(
      @AuthenticationPrincipal Jwt jwt, @RequestBody @Valid EventRequest eventRequest) {
    authorizeQueryHandler.handle(
        new AuthorizeQuery(
            jwt.getSubject(),
            new PartyId(eventRequest.getOrganizationId()),
            Permission.EVENTS_WRITE));
    if (eventRequest.getParentEventId() != null) {
      // Adding to someone's mega event takes edit rights on it, not only on the child's node.
      authorizeOnEvent(jwt, eventRequest.getParentEventId(), AccessLevel.EDITOR);
    }
    return createEventCommandHandler
        .handle(
            new CreateEventCommand(
                eventRequest.getName(),
                OffsetDateTime.parse(eventRequest.getStartTime()),
                OffsetDateTime.parse(eventRequest.getEndTime()),
                eventRequest.getAddress(),
                eventRequest.getDescription(),
                eventRequest.getIsACourse(),
                new PartyId(eventRequest.getOrganizationId()),
                eventRequest.getSpeakerIds().stream().map(PartyId::new).toList(),
                eventRequest.getRecurrence() == null
                    ? null
                    : eventRequest.getRecurrence().toRecurrence(),
                eventRequest.zone(),
                eventRequest.getParentEventId() == null
                    ? null
                    : new EventId(eventRequest.getParentEventId()),
                eventRequest.getRegistrationMode(),
                eventRequest.getTrack(),
                eventRequest.getRequiresContainerRegistration(),
                regularMeeting(eventRequest)))
        .id()
        .value();
  }

  /**
   * Lists the announcements of an event, the newest first. They are what the organizers and the
   * system have told whoever follows the event.
   *
   * @param id Id of the event or course.
   */
  @GetMapping("{id}/notices")
  public List<EventNoticeResponse> notices(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    authorizeOnEvent(jwt, id, AccessLevel.VIEWER);
    return listEventNoticesQueryHandler.handle(new ListEventNoticesQuery(new EventId(id))).stream()
        .map(EventNoticeResponse::from)
        .toList();
  }

  /**
   * Posts an announcement on the page of an event. Whoever follows the event sees it, with or
   * without an account. Needs edit rights on the event.
   *
   * @param id Id of the event or course.
   */
  @PostMapping("{id}/notices")
  @ResponseStatus(code = HttpStatus.CREATED)
  public void postNotice(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody @Valid EventNoticeRequest request) {
    authorizeOnEvent(jwt, id, AccessLevel.EDITOR);
    postEventNoticeCommandHandler.handle(
        new PostEventNoticeCommand(new EventId(id), request.message()));
  }

  /**
   * Deletes an event or course; it cannot be undone. For a recurring event the body says whether
   * only this occurrence, this and the following ones or all of them go. Needs manager rights on
   * the event.
   *
   * @param id Id of the event or course.
   */
  @DeleteMapping("{id}")
  public void delete(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody @Valid EventDeleteRequest request) {
    authorizeOnEvent(jwt, id, AccessLevel.MANAGER);
    deleteEventCommandHandler.handle(new DeleteEventCommand(new EventId(id), request.option()));
  }

  /**
   * Changes an event or course. Send the whole event, not only what changes: a field left out is
   * cleared. For a recurring event {@code option} says which occurrences change. Answers how many
   * occurrences were kept untouched and how many people were told by email. Needs edit rights on
   * the event; changing {@code regularMeeting} also needs {@code events.write} on its node.
   *
   * @param id Id of the event or course.
   */
  @PutMapping("{id}")
  public EditEventResponse edit(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody @Valid EditEventRequest request) {
    authorizeOnEvent(jwt, id, AccessLevel.EDITOR);
    var option = request.getOption() == null ? EventChangeOption.THIS_EVENT : request.getOption();
    var regularMeeting = regularMeeting(request);
    if (regularMeeting != null) {
      authorizeMarkChange(jwt, new EventId(id), option, regularMeeting);
    }
    var result =
        editEventCommandHandler.handle(
            new EditEventCommand(
                new EventId(id),
                option,
                request.getName(),
                OffsetDateTime.parse(request.getStartTime()),
                OffsetDateTime.parse(request.getEndTime()),
                request.getAddress(),
                request.getDescription(),
                request.getIsACourse(),
                new PartyId(request.getOrganizationId()),
                request.getSpeakerIds().stream().map(PartyId::new).toList(),
                request.getRecurrence() == null ? null : request.getRecurrence().toRecurrence(),
                request.getTimeZone() == null ? null : request.zone(),
                request.getParentEventId() == null ? null : new EventId(request.getParentEventId()),
                request.getRegistrationMode(),
                Instant.now(),
                request.getTrack(),
                request.getRequiresContainerRegistration(),
                regularMeeting));
    return new EditEventResponse(result.id().value(), result.keptEvents(), result.notifiedPeople());
  }

  /**
   * 404 when the event does not exist, 403 when the user cannot do at least {@code required} with
   * it: the church tree, a share or the general access of the event can give it.
   */
  private void authorizeOnEvent(Jwt jwt, UUID eventId, AccessLevel required) {
    authorizeEventQueryHandler.handle(
        new AuthorizeEventQuery(jwt.getSubject(), new EventId(eventId), required));
  }

  /**
   * Putting a meeting on the schedule of its node, or taking it off, publishes on the node: it
   * takes {@code events.write} there (ADR 0017). One date of a series carries no mark of its own.
   */
  private void authorizeMarkChange(Jwt jwt, EventId id, EventChangeOption option, boolean mark) {
    var event =
        findEventByIdQueryHandler
            .handle(new FindEventByIdQuery(id))
            .orElseThrow(() -> new NoSuchElementException("Event not found"));
    var series = event.recurrence();
    var ignored = series != null && option == EventChangeOption.THIS_EVENT;
    var current = series != null && series.regularMeeting();
    if (!ignored && mark != current) {
      authorizeQueryHandler.handle(
          new AuthorizeQuery(jwt.getSubject(), event.organization().id(), Permission.EVENTS_WRITE));
    }
  }

  private EventResponse response(FindEventResult result) {
    var response = EventResponse.from(result);
    return featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)
        ? response.withRegularMeeting(result)
        : response;
  }

  /** With the flag off the field is not there: nothing is stored or rejected for it. */
  private Boolean regularMeeting(EventRequest request) {
    return featureFlags.isEnabled(FeatureFlagRegistry.MEETING_SCHEDULE)
        ? request.getRegularMeeting()
        : null;
  }
}
