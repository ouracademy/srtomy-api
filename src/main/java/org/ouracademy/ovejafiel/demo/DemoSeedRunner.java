package org.ouracademy.ovejafiel.demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ouracademy.ovejafiel.demo.command.seed_demo_church.SeedDemoChurchCommand;
import org.ouracademy.ovejafiel.demo.command.seed_demo_church.SeedDemoChurchCommandHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Runs the demo seed once at start and then stops the app, so a person runs it from a terminal. It
 * only exists when {@code demo.seed.run=true}: a normal start, and so Cloud Run, never has it. See
 * the README, «Demo church».
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "demo.seed.run", havingValue = "true")
class DemoSeedRunner implements ApplicationRunner {

  private final SeedDemoChurchCommandHandler handler;
  private final ApplicationContext context;

  @Value("${demo.seed.environment:}")
  private String environment;

  @Override
  public void run(ApplicationArguments args) {
    int exitCode =
        SpringApplication.exit(
            context,
            () -> {
              try {
                log.info(
                    "Demo seed done: {}", handler.handle(new SeedDemoChurchCommand(environment)));
                return 0;
              } catch (RuntimeException e) {
                log.error("Demo seed failed, nothing was written: {}", e.getMessage());
                return 1;
              }
            });
    System.exit(exitCode);
  }
}
