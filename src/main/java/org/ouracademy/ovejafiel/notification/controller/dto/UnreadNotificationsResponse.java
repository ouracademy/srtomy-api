package org.ouracademy.ovejafiel.notification.controller.dto;

/**
 * The number on the bell.
 *
 * @param count How many notices of the last 90 days the user has not read.
 */
public record UnreadNotificationsResponse(long count) {}
