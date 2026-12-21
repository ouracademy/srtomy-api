package org.ouracademy.ovejafiel.billing.command.start_trial;

/**
 * @param started false when the church already had its trial, which stays as it was
 */
public record StartTrialResult(boolean started) {}
