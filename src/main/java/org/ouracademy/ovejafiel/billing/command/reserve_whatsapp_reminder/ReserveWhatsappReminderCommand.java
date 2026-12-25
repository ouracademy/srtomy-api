package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * WhatsApp reminders (Meta templates) are about to be queued for the church of {@code
 * organizationId} (any node of its tree): as many of the month are counted as the plan still has,
 * up to {@code wanted}.
 */
public record ReserveWhatsappReminderCommand(PartyId organizationId, int wanted) {}
