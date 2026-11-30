package org.ouracademy.ovejafiel.shared;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.Tag;

/**
 * Marks a test class that checks the acceptance criteria of a story (the {@code testing} skill):
 * what the API does is read from these classes. Each test method carries a {@code @DisplayName}
 * with the scenario, in Spanish. The level is still the suffix of the class ({@code *Tests}, {@code
 * *IntegrationTests}); {@code ArchitectureTests} checks the rest. In a class that mixes features,
 * or acceptance criteria with technical tests, each story is a {@code @Nested} class with its own
 * {@code @Story}, and the technical tests stay outside, with no story.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("story")
public @interface Story {

  /** The module and the feature, as {@code "Eventos › Inscripción"}. */
  String value();

  /**
   * The numbers of the GitHub issues of this repository that keep the story: one, as {@code issue =
   * 124}, or several when the class covers scenarios of more than one, as {@code issue = {118,
   * 119}}.
   */
  int[] issue();
}
