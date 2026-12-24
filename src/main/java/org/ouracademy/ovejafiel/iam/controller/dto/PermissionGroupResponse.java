package org.ouracademy.ovejafiel.iam.controller.dto;

import java.util.List;
import java.util.Map;

/**
 * The permissions about one thing.
 *
 * @param resource What they are about, such as {@code members}.
 * @param permissions The permission values, such as {@code members.read}.
 * @param names The Spanish name of each permission value.
 */
public record PermissionGroupResponse(
    String resource, List<String> permissions, Map<String, String> names) {}
