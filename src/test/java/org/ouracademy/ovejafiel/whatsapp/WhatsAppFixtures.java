package org.ouracademy.ovejafiel.whatsapp;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test helpers for the whatsapp module's tests. */
public final class WhatsAppFixtures {

  private WhatsAppFixtures() {}

  /** Writes the connection of a church that already finished connecting its number. */
  public static void connect(
      JdbcTemplate jdbc, String churchId, String phoneNumberId, String displayNumber) {
    jdbc.update(
        "insert into whatsapp_connection(organization_id, kapso_customer_id, mode, status,"
            + " phone_number_id, display_number, connected_at, create_date, last_modified_date)"
            + " values (?::uuid, ?, 'DEDICATED', 'CONNECTED', ?, ?, now(), now(), now())",
        churchId,
        "cus-" + UUID.randomUUID(),
        phoneNumberId,
        displayNumber);
  }

  /** The same, for a test that does not care which number it is. */
  public static void connect(JdbcTemplate jdbc, String churchId) {
    connect(jdbc, churchId, "pn-" + UUID.randomUUID(), "+51 1");
  }
}
