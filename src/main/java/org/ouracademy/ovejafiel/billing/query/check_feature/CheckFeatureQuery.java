package org.ouracademy.ovejafiel.billing.query.check_feature;

import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/** Asks whether the church of {@code organizationId} (any of its nodes) may use {@code feature}. */
public record CheckFeatureQuery(PartyId organizationId, Feature feature) {}
