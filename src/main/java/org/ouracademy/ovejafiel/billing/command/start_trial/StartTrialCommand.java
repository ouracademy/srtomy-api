package org.ouracademy.ovejafiel.billing.command.start_trial;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/** Starts the 15-day trial of the Complete plan of a church, today (in Lima), once. */
public record StartTrialCommand(PartyId churchId) {}
