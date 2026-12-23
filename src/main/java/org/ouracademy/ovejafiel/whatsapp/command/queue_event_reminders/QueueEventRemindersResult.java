package org.ouracademy.ovejafiel.whatsapp.command.queue_event_reminders;

/**
 * @param queued reminders put in the outbox
 * @param skipped sign-ups left out: church without WhatsApp, the person asked to stop, or already
 *     reminded
 * @param outOfQuota sign-ups left unmarked because the plan of their church has no more reminders
 *     this month
 */
public record QueueEventRemindersResult(int queued, int skipped, int outOfQuota) {}
