package org.ouracademy.ovejafiel.iam.query.get_permission_catalog;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.springframework.stereotype.Service;

@Service
class GetPermissionCatalogQueryHandlerImpl implements GetPermissionCatalogQueryHandler {

  @Override
  public PermissionCatalogResult handle(GetPermissionCatalogQuery query) {
    var byResource =
        Arrays.stream(Permission.values())
            .collect(
                Collectors.groupingBy(
                    p -> p.value().substring(0, p.value().indexOf('.')),
                    LinkedHashMap::new,
                    Collectors.toList()));
    return new PermissionCatalogResult(
        byResource.entrySet().stream()
            .map(entry -> group(entry.getKey(), entry.getValue()))
            .toList());
  }

  private static PermissionCatalogResult.Group group(
      String resource, List<Permission> permissions) {
    return new PermissionCatalogResult.Group(
        resource,
        permissions.stream().map(Permission::value).toList(),
        permissions.stream().collect(Collectors.toMap(Permission::value, Permission::label)));
  }
}
