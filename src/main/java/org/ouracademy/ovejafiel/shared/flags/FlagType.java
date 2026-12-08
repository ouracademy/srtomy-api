package org.ouracademy.ovejafiel.shared.flags;

/** Why a flag exists; it decides which extra fields the registry asks for. */
public enum FlagType {
  /** Hides a new behaviour until it is ready. Temporary: it expires and has a cleanup ticket. */
  RELEASE,
  /** An A/B experiment. */
  EXPERIMENT,
  /** A kill switch, named by its emergency state (ops_disable_x) so false is the normal one. */
  OPS
}
