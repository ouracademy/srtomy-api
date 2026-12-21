package org.ouracademy.ovejafiel.billing.command.start_trial;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The trial is stored whether or not plans are on (the flag), so a church created now has its days
 * when the flag is turned on; storing it changes nothing anyone can see.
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
    var started = subscriptions.startTrial(command.churchId().value(), properties.today(clock)) > 0;
    return new StartTrialResult(started);
  }
}
