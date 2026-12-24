package org.ouracademy.ovejafiel.notification.domain;

/**
 * The ways a notice can reach its recipient. Turning a channel on is changing it to available and
 * giving it a {@code ChannelDelivery}; whoever creates notices does not change (ADR 0014).
 */
public enum NotificationChannel {
  /** The bell of the web app. */
  APP(true),
  EMAIL(false),
  WHATSAPP(false);

  private final boolean available;

  NotificationChannel(boolean available) {
    this.available = available;
  }

  /** False for a channel shown as coming soon: nothing is ever sent through it. */
  public boolean isAvailable() {
    return available;
  }
}
