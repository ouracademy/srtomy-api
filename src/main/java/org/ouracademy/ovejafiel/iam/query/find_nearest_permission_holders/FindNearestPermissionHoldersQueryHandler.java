package org.ouracademy.ovejafiel.iam.query.find_nearest_permission_holders;

public interface FindNearestPermissionHoldersQueryHandler {
  PermissionHoldersResult handle(FindNearestPermissionHoldersQuery query);
}
