package org.ouracademy.ovejafiel.whatsapp.command.queue_event_reminders;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder.ReserveWhatsappReminderCommand;
import org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder.ReserveWhatsappReminderCommandHandler;
import org.ouracademy.ovejafiel.event.query.find_registrations_to_remind.FindRegistrationsToRemindQuery;
import org.ouracademy.ovejafiel.event.query.find_registrations_to_remind.FindRegistrationsToRemindQueryHandler;
import org.ouracademy.ovejafiel.event.query.find_registrations_to_remind.FindRegistrationsToRemindResult.Item;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.outbox.command.enqueue_message.EnqueueMessageCommand;
import org.ouracademy.ovejafiel.outbox.command.enqueue_message.EnqueueMessageCommandHandler;
import org.ouracademy.ovejafiel.outbox.domain.OutboxChannel;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.query.find_people_by_phone.FindPeopleByPhoneQuery;
import org.ouracademy.ovejafiel.person.query.find_people_by_phone.FindPeopleByPhoneQueryHandler;
import org.ouracademy.ovejafiel.whatsapp.domain.PhoneNumbers;
import org.ouracademy.ovejafiel.whatsapp.domain.WhatsAppTemplate;
import org.ouracademy.ovejafiel.whatsapp.gateway.WhatsAppPayload;
import org.ouracademy.ovejafiel.whatsapp.repository.WhatsAppConnectionRepository;
import org.ouracademy.ovejafiel.whatsapp.repository.WhatsAppReminderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class QueueEventRemindersCommandHandlerImpl implements QueueEventRemindersCommandHandler {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, HH:mm", Locale.forLanguageTag("es"));
  private static final String NO_PLACE = "por confirmar";

  private final FindRegistrationsToRemindQueryHandler findRegistrations;
  private final FindChurchOfOrganizationQueryHandler findChurch;
  private final FindPeopleByPhoneQueryHandler findPeopleByPhone;
  private final WhatsAppConnectionRepository connections;
  private final WhatsAppReminderRepository reminders;
  private final ReserveWhatsappReminderCommandHandler reserveReminder;
  private final EnqueueMessageCommandHandler enqueueMessage;

  @Override
  @Transactional
  public QueueEventRemindersResult handle(QueueEventRemindersCommand command) {
    var skipped = 0;
    var markedByChurch = new LinkedHashMap<PartyId, List<Item>>();
    for (var item :
        findRegistrations
            .handle(new FindRegistrationsToRemindQuery(command.from(), command.to()))
            .registrations()) {
      var churchId = mark(item);
      if (churchId.isPresent()) {
        markedByChurch.computeIfAbsent(churchId.get(), id -> new ArrayList<>()).add(item);
      } else {
        skipped++;
      }
    }

    var queued = 0;
    var outOfQuota = 0;
    for (var church : markedByChurch.entrySet()) {
      var items = church.getValue();
      var reserved =
          reserveReminder
              .handle(new ReserveWhatsappReminderCommand(church.getKey(), items.size()))
              .reserved();
      items.subList(0, reserved).forEach(item -> enqueue(church.getKey(), item));
      items.subList(reserved, items.size()).forEach(i -> reminders.unmark(i.registrationId()));
      queued += reserved;
      outOfQuota += items.size() - reserved;
    }
    return new QueueEventRemindersResult(queued, skipped, outOfQuota);
  }

  /** The church to remind from, once the sign-up is marked; empty when it is left out. */
  private Optional<PartyId> mark(Item item) {
    // A phone without its country code cannot be delivered to: leave it out instead of letting
    // Meta refuse it.
    if (!PhoneNumbers.isInternational(item.phone())) {
      return Optional.empty();
    }
    // Marked before reserving, so running the job again never spends quota on a reminder that was
    // already sent.
    return findChurch
        .handle(new FindChurchOfOrganizationQuery(item.organizationId()))
        .map(c -> c.churchId())
        .filter(churchId -> hasWhatsApp(churchId) && !askedToStop(item.phone(), churchId))
        .filter(
            churchId ->
                reminders.markQueued(item.registrationId(), LocalDateTime.now(ZoneOffset.UTC)));
  }

  private void enqueue(PartyId churchId, Item item) {
    enqueueMessage.handle(
        new EnqueueMessageCommand(
            OutboxChannel.WHATSAPP, "EVENT_REMINDER", item.phone(), payload(churchId, item)));
  }

  private boolean hasWhatsApp(PartyId churchId) {
    return connections.findById(churchId).filter(c -> c.isConnected()).isPresent();
  }

  /** Someone of the church with that phone answered STOP: they signed up, but asked not to hear. */
  private boolean askedToStop(String phone, PartyId churchId) {
    return findPeopleByPhone.handle(new FindPeopleByPhoneQuery(phone, churchId)).people().stream()
        .anyMatch(person -> !person.whatsappConsent());
  }

  private static String payload(PartyId churchId, Item item) {
    var place = item.address() == null || item.address().isBlank() ? NO_PLACE : item.address();
    var variables = List.of(item.firstName(), item.eventTitle(), item.start().format(WHEN), place);
    try {
      return JSON.writeValueAsString(
          new WhatsAppPayload(churchId.value(), WhatsAppTemplate.EVENT_REMINDER, variables));
    } catch (JacksonException e) {
      throw new IllegalStateException(e);
    }
  }
}
