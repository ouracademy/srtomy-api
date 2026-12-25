package org.ouracademy.ovejafiel.billing.command.start_trial;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The trial is stored whether or not plans are on (the flag), and its days run from that day either
 * way: with the flag off nobody sees them, and a church created more than 15 days before the flag
 * is turned on has no trial left.
 */
@Service
@RequiredArgsConstructor
class StartTrialCommandHandlerImpl implements StartTrialCommandHandler {

  private final SubscriptionRepository subscriptions;
  private final BillingProperties properties;
  private final Clock clock;

  @Override
  @Transactional
  public StartTrialResult handle(StartTrialCommand command) {
    // The audit dates of a native insert, in the zone JPA auditing writes them.
    var now = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    var started =
        subscriptions.startTrial(command.churchId().value(), properties.today(clock), now) > 0;
    return new StartTrialResult(started);
  }
}
