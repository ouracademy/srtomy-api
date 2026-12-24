package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

/**
 * @param reserved false when the plan has no more reminders this month: the caller does not send it
 */
public record ReserveWhatsappReminderResult(boolean reserved) {}
