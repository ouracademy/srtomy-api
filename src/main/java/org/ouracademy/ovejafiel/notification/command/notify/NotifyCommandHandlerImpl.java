package org.ouracademy.ovejafiel.notification.command.notify;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class NotifyCommandHandlerImpl implements NotifyCommandHandler {

  private final List<ChannelDelivery> deliveries;
  private final FeatureFlags featureFlags;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public NotifyResult handle(NotifyCommand command) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.NOTIFICATIONS)) {
      return new NotifyResult(List.of());
    }
    var available =
        deliveries.stream().filter(delivery -> delivery.channel().isAvailable()).toList();
    available.forEach(delivery -> delivery.deliver(command));
    return new NotifyResult(available.stream().map(ChannelDelivery::channel).toList());
  }
}
