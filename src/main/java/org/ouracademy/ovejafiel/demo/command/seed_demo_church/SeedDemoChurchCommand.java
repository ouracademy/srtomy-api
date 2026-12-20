package org.ouracademy.ovejafiel.demo.command.seed_demo_church;

/**
 * {@code environment} names where the seed is being run (the {@code demo.seed.environment}
 * setting); only {@code local} and {@code dev} are accepted.
 */
public record SeedDemoChurchCommand(String environment) {}
