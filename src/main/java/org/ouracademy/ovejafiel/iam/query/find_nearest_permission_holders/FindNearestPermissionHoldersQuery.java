package org.ouracademy.ovejafiel.iam.query.find_nearest_permission_holders;

import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/**
 * Who to tell about something on {@code nodeId}. {@code excludedPersonId} is the person it is
 * about, whose user is never returned; null when it is about nobody.
 */
public record FindNearestPermissionHoldersQuery(
    PartyId nodeId, Permission permission, PartyId excludedPersonId) {}
