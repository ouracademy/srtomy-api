package org.ouracademy.ovejafiel.billing.query.get_billing;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/** The plan of the church of {@code organizationId}, which may be any node of its tree. */
public record GetBillingQuery(PartyId organizationId) {}
