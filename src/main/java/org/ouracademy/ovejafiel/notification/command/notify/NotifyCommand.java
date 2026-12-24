package org.ouracademy.ovejafiel.notification.command.notify;

import java.util.Map;
import org.ouracademy.ovejafiel.notification.domain.NotificationType;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.domain.UserId;

/**
 * Something to tell one user.
 *
 * @param organizationId The node it happened in.
 * @param aboutPersonId The person it is about, or null.
 * @param data The little more the type needs to build its text; never names, emails or phones.
 */
public record NotifyCommand(
    NotificationType type,
    UserId recipientId,
    PartyId organizationId,
    PartyId aboutPersonId,
    Map<String, String> data) {}
