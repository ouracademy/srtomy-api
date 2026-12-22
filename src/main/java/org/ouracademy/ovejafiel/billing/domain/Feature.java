package org.ouracademy.ovejafiel.billing.domain;

import java.util.Locale;

/**
 * What only some plans include. Which plan includes each is written in its {@link PlanTemplate}
 * (ADR 0013); {@code OWN_NUMBER} is in none, because it is bought apart.
 */
public enum Feature {
  CUSTOM_ROLES("Niveles de acceso propios", "los"),
  EXCEL_EXPORT("Exportar a Excel", "lo"),
  CHURCH_FEATURES("Correos a grupos, ofrendas, turnos y voluntarios", "los"),
  OWN_NUMBER("Número de WhatsApp propio", "lo");

  private final String label;
  private final String pronoun;

  Feature(String label, String pronoun) {
    this.label = label;
    this.pronoun = pronoun;
  }

  /** How the end user calls the feature, in Spanish. */
  public String label() {
    return label;
  }

  /** The Spanish pronoun that stands for the label in a sentence. */
  public String pronoun() {
    return pronoun;
  }

  /** The stable code of the 402 answer, such as {@code feature.custom_roles}. */
  public String code() {
    return "feature." + name().toLowerCase(Locale.ROOT);
  }
}
