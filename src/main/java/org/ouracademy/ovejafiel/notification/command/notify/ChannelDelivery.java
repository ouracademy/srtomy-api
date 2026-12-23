package org.ouracademy.ovejafiel.notification.command.notify;

import org.ouracademy.ovejafiel.notification.domain.NotificationChannel;

/** How one channel delivers a notice. Only the available channels are ever asked to. */
interface ChannelDelivery {
  NotificationChannel channel();

  void deliver(NotifyCommand command);
}
