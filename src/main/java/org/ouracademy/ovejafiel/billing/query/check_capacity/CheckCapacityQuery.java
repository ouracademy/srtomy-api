package org.ouracademy.ovejafiel.billing.query.check_capacity;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * Asks whether the church of {@code organizationId} (any of its nodes) may add one more of {@code
 * resource}.
 */
public record CheckCapacityQuery(PartyId organizationId, Resource resource) {

  public enum Resource {
    PEOPLE,
    LOCATIONS
  }
}
