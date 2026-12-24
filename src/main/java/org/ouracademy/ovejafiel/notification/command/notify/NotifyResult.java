package org.ouracademy.ovejafiel.notification.command.notify;

import java.util.List;
import org.ouracademy.ovejafiel.notification.domain.NotificationChannel;

/** The channels the notice went out through; none while notices are not available. */
public record NotifyResult(List<NotificationChannel> delivered) {}
