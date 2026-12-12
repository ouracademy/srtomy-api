package org.ouracademy.ovejafiel.attendance.controller.dto;

import java.util.List;
import java.util.UUID;

/**
 * Who to mark and who to take off, leaving everybody else as they are. At least one person in
 * total, and nobody in both lists. A missing list counts as empty.
 *
 * @param present Ids of the people to mark present; someone already present stays as they were.
 * @param absent Ids of the people to take off the list; someone not on it is ignored.
 */
public record AttendanceChangeRequest(List<UUID> present, List<UUID> absent) {

  public AttendanceChangeRequest {
    present = present == null ? List.of() : present;
    absent = absent == null ? List.of() : absent;
  }
}
