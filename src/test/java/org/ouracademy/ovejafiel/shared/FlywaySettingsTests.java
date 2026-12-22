package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.FileSystemResource;

/**
 * Flyway's safety settings are written down in the main application.yml, not left to the Spring
 * Boot defaults. The test config replaces that file on the test classpath, so it is read directly
 * here.
 */
class FlywaySettingsTests {

  private static Properties mainConfig() {
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new FileSystemResource("src/main/resources/application.yml"));
    return yaml.getObject();
  }

  @Test
  void cleanIsDisabledExplicitly() {
    assertThat(mainConfig().getProperty("spring.flyway.clean-disabled")).isEqualTo("true");
  }

  @Test
  void migrationNamesAreValidatedExplicitly() {
    assertThat(mainConfig().getProperty("spring.flyway.validate-migration-naming"))
        .isEqualTo("true");
  }

  @Test
  void outOfOrderMigrationsAreAllowedExplicitly() {
    assertThat(mainConfig().getProperty("spring.flyway.out-of-order")).isEqualTo("true");
  }
}
