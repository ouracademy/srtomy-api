package org.ouracademy.ovejafiel.whatsapp.command.queue_event_reminders;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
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
    var outcomes = new EnumMap<Outcome, Integer>(Outcome.class);
    for (var item :
        findRegistrations
            .handle(new FindRegistrationsToRemindQuery(command.from(), command.to()))
            .registrations()) {
      outcomes.merge(queue(item), 1, Integer::sum);
    }
    return new QueueEventRemindersResult(
        outcomes.getOrDefault(Outcome.QUEUED, 0),
        outcomes.getOrDefault(Outcome.SKIPPED, 0),
        outcomes.getOrDefault(Outcome.OUT_OF_QUOTA, 0));
  }

  private Outcome queue(Item item) {
    var churchId =
        findChurch
            .handle(new FindChurchOfOrganizationQuery(item.organizationId()))
            .map(c -> c.churchId())
            .orElse(null);
    // A phone without its country code cannot be delivered to: leave it out instead of letting
    // Meta refuse it.
    if (!PhoneNumbers.isInternational(item.phone())) {
      return Outcome.SKIPPED;
    }
    if (churchId == null || !hasWhatsApp(churchId) || askedToStop(item.phone(), churchId)) {
      return Outcome.SKIPPED;
    }
    // Marked before reserving, so running the job again never spends quota on a reminder that was
    // already sent.
    if (!reminders.markQueued(item.registrationId(), LocalDateTime.now(ZoneOffset.UTC))) {
      return Outcome.SKIPPED;
    }
    if (!reserveReminder.handle(new ReserveWhatsappReminderCommand(churchId)).reserved()) {
      reminders.unmark(item.registrationId());
      return Outcome.OUT_OF_QUOTA;
    }
    enqueueMessage.handle(
        new EnqueueMessageCommand(
            OutboxChannel.WHATSAPP, "EVENT_REMINDER", item.phone(), payload(churchId, item)));
    return Outcome.QUEUED;
  }

  private enum Outcome {
    QUEUED,
    SKIPPED,
    OUT_OF_QUOTA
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
