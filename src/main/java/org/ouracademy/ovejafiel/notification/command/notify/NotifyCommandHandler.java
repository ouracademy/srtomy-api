package org.ouracademy.ovejafiel.notification.command.notify;

public interface NotifyCommandHandler {
  /**
   * The only way other modules create notices. Call it inside the transaction of what the notice
   * tells, so both are saved or neither is.
   */
  NotifyResult handle(NotifyCommand command);
}
