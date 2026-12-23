package org.ouracademy.ovejafiel.iam.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Catalog of everything an access role can allow, GCP-style {@code resource.action}. The wire value
 * is what roles store; the label is what the screens show.
 */
public enum Permission {
  ORG_READ("org.read", "Ver los datos de la iglesia, sede, grupo o ministerio"),
  ORG_UPDATE(
      "org.update",
      "Editar nombre, dirección, teléfono y redes de la iglesia, sede, grupo o ministerio"),
  ORG_CREATE_CHILD("org.create_child", "Crear sedes, grupos y ministerios"),
  ORG_DELETE("org.delete", "Eliminar grupos y ministerios"),
  MEMBERS_READ("members.read", "Ver personas"),
  MEMBERS_WRITE("members.write", "Crear y editar personas"),
  MEMBERS_DELETE("members.delete", "Eliminar personas"),
  MEMBERS_FOLLOW_UP("members.follow_up", "Recibir alertas de seguimiento"),
  EVENTS_READ("events.read", "Ver eventos y cursos"),
  EVENTS_WRITE("events.write", "Crear y editar eventos y cursos"),
  ATTENDANCE_WRITE("attendance.write", "Tomar asistencia"),
  REGISTRATIONS_READ("registrations.read", "Ver la inscripción y a quienes se inscribieron"),
  REGISTRATIONS_CONFIGURE("registrations.configure", "Activar, cambiar o quitar la inscripción"),
  REGISTRATIONS_CLOSE("registrations.close", "Cerrar y reabrir las inscripciones"),
  REGISTRATIONS_REMOVE("registrations.remove", "Quitar a una persona inscrita"),
  POSITIONS_MANAGE("positions.manage", "Administrar cargos"),
  IAM_READ("iam.read", "Ver quién tiene acceso"),
  IAM_MANAGE("iam.manage", "Dar y quitar acceso a otras personas"),
  INVITATIONS_SEND("invitations.send", "Invitar a usar la aplicación"),
  BILLING_MANAGE("billing.manage", "Administrar el plan y los pagos");

  private final String value;
  private final String label;

  Permission(String value, String label) {
    this.value = value;
    this.label = label;
  }

  public String value() {
    return value;
  }

  /** The name the end user reads. */
  public String label() {
    return label;
  }

  public static Optional<Permission> fromValue(String value) {
    return Arrays.stream(values()).filter(p -> p.value.equals(value)).findFirst();
  }
}
