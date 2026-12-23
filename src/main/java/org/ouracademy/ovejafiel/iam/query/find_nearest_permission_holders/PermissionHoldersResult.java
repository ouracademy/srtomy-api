package org.ouracademy.ovejafiel.iam.query.find_nearest_permission_holders;

import java.util.List;
import org.ouracademy.ovejafiel.user.domain.UserId;

/** The users to tell, empty when nobody holds the permission up to the church. */
public record PermissionHoldersResult(List<UserId> userIds) {}
