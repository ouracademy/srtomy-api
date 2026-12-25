package org.ouracademy.ovejafiel.organization.query.find_sole_location;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/** The only location of the church {@code churchId}; empty when it has two or more. */
public record FindSoleLocationQuery(PartyId churchId) {}
