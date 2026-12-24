package org.ouracademy.ovejafiel.notification.domain;

/** The catalog of notices: each one says how its title and its text read. */
public enum NotificationType {
  INVITATION_ACCEPTED("Invitación aceptada") {
    @Override
    public String text(String personName, String nodeName) {
      var who = personName == null ? "Alguien" : personName;
      return who + " aceptó tu invitación" + (nodeName == null ? "" : " a " + nodeName);
    }
  };

  private final String title;

  NotificationType(String title) {
    this.title = title;
  }

  public String title() {
    return title;
  }

  /**
   * The sentence the recipient reads. A name is null when what it names no longer exists.
   *
   * @param personName The person the notice is about.
   * @param nodeName The church, location, group or ministry of the notice.
   */
  public abstract String text(String personName, String nodeName);
}
