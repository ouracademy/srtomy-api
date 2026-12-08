package org.ouracademy.ovejafiel.shared.flags;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The rules of the registry; returns what is wrong, empty when it is valid. */
final class FeatureFlagRegistryCheck {

  private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9]*(_[a-z0-9]+)+");

  private FeatureFlagRegistryCheck() {}

  static List<String> problems(List<FeatureFlag> flags, LocalDate today) {
    List<String> problems = new ArrayList<>();
    for (FeatureFlag flag : flags) {
      String name = String.valueOf(flag.key());
      if (flag.key() == null || !KEY.matcher(flag.key()).matches()) {
        problems.add(name + ": key must be <type>_<function>, lowercase with underscores");
      }
      if (flag.type() == null) {
        problems.add(name + ": missing type");
      } else if (flag.key() != null
          && !flag.key().startsWith(flag.type().name().toLowerCase() + "_")) {
        problems.add(
            name + ": key must start with its type (" + flag.type().name().toLowerCase() + "_)");
      }
      if (flag.defaultValue() == null) {
        problems.add(name + ": missing default");
      } else if (flag.defaultValue()) {
        problems.add(name + ": default must be off (false)");
      }
      if (isBlank(flag.ticket())) {
        problems.add(name + ": missing ticket");
      }
      if (flag.type() == FlagType.RELEASE) {
        if (flag.expiresOn() == null) {
          problems.add(name + ": release flag is missing its expiration date");
        } else if (flag.expiresOn().isBefore(today)) {
          problems.add(name + ": release flag expired on " + flag.expiresOn());
        }
        if (isBlank(flag.cleanupTicket())) {
          problems.add(name + ": release flag is missing its cleanup ticket");
        }
      }
    }
    return problems;
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
