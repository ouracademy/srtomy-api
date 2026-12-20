package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

/**
 * Creates the demo church with only made-up people, events and attendance, or completes what is
 * missing of it; running it again changes nothing. Rows that already exist are left as they are,
 * even if someone edited them. Refuses, writing nothing, with {@code IllegalStateException} when
 * the environment is not {@code local} or {@code dev}.
 */
public interface SeedDemoChurchCommandHandler {
  SeedDemoChurchResult handle(SeedDemoChurchCommand command);
}
