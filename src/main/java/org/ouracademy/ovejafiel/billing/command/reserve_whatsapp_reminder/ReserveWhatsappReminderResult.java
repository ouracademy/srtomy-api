package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

/**
 * @param reserved how many of the wanted reminders may be sent; the caller does not send the rest
 */
public record ReserveWhatsappReminderResult(int reserved) {}
