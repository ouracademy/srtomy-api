package org.ouracademy.ovejafiel.attendance.command.change_attendance;

public interface ChangeAttendanceCommandHandler {
  /**
   * Creates the event's attendance if it does not exist yet, then marks and unmarks the people of
   * the command. Marking someone already present, or unmarking someone who is not, changes nothing.
   *
   * @throws org.ouracademy.ovejafiel.shared.domain.DomainValidationException if both lists are
   *     empty or a person is in both
   * @throws java.util.NoSuchElementException if the event or any of the people does not exist
   */
  ChangeAttendanceResult handle(ChangeAttendanceCommand command);
}
