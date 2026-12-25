package org.ouracademy.ovejafiel.whatsapp.repository;

import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The event reminders already queued, one per registration. */
@Repository
public class WhatsAppReminderRepository {

  private final JdbcClient jdbc;

  WhatsAppReminderRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * @return true the first time a registration is marked, false if it already was
   */
  public boolean markQueued(UUID registrationId, LocalDateTime now) {
    return jdbc.sql(
                "insert into whatsapp_reminder(registration_id, queued_at) values (:id, :now)"
                    + " on conflict do nothing")
            .param("id", registrationId)
            .param("now", now)
            .update()
        == 1;
  }

  /**
   * Forgets the mark of a reminder that was not queued after all. The daily windows do not overlap,
   * so the sign-up is taken again only if the job is re-run or the event moves into a later window.
   */
  public void unmark(UUID registrationId) {
    jdbc.sql("delete from whatsapp_reminder where registration_id = :id")
        .param("id", registrationId)
        .update();
  }
}
