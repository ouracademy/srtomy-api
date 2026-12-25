package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

import org.ouracademy.ovejafiel.party.domain.PartyId;

/** What this run wrote: all zeros when everything was already there. */
public record SeedDemoChurchResult(
    PartyId churchId,
    PartyId locationId,
    int peopleCreated,
    int eventsCreated,
    int attendanceMarked) {}
