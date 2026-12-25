package org.ouracademy.ovejafiel.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Upgrades a database that already has the churches' own levels, in a schema of its own. Whoever
 * could assign the Leader level before must still be able to after the latest migration, so a later
 * migration that adds a permission to Leader without passing it on fails here.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestSecurityConfig.class)
@Story(value = "Notificaciones › Permiso de seguimiento", issue = 272)
class CustomLevelUpgradeIntegrationTests {

  /** The last migration before Leader got its first permission that custom levels did not. */
  static final String BEFORE_FOLLOW_UP = "20261222165625";

  static final String FOLLOW_UP = "members.follow_up";

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  final String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
  final UUID church = UUID.randomUUID();
  List<String> oldLeader;

  @BeforeEach
  void databaseBeforeTheFollowUpPermission() {
    migrateTo(BEFORE_FOLLOW_UP);
    oldLeader = permissionsOfRole(PredefinedRoles.LEADER.value());
    update("insert into %s.party (id, name) values (?, 'Iglesia')", church);
    update("insert into %s.organization (id, slug) values (?, ?)", church, schema.substring(0, 32));
  }

  @AfterEach
  void dropSchema() {
    jdbc.execute("drop schema if exists " + schema + " cascade");
  }

  @Test
  @DisplayName("un nivel propio que podía asignar Líder lo sigue pudiendo tras actualizar")
  void aCustomLevelThatCouldAssignLeaderStillCan() {
    var role = customRole(with(oldLeader, "positions.manage", "iam.manage"));

    migrateTo("latest");

    assertThat(permissionsOfRole(role))
        .containsAll(permissionsOfRole(PredefinedRoles.LEADER.value()))
        .containsOnlyOnce(FOLLOW_UP);
  }

  @Test
  @DisplayName("un nivel propio al que le faltaba un permiso del Líder no cambia")
  void aCustomLevelMissingALeaderPermissionDoesNotChange() {
    var missingOne = oldLeader.stream().filter(p -> !p.equals("iam.read")).toList();
    var role = customRole(missingOne);

    migrateTo("latest");

    assertThat(permissionsOfRole(role)).containsExactlyElementsOf(missingOne);
  }

  @Test
  @DisplayName("un nivel propio que ya tenía el permiso no lo recibe dos veces")
  void aCustomLevelThatAlreadyHadThePermissionGetsItOnce() {
    var permissions = with(oldLeader, FOLLOW_UP);
    var role = customRole(permissions);

    migrateTo("latest");

    assertThat(permissionsOfRole(role)).containsExactlyElementsOf(permissions);
  }

  @Test
  @DisplayName("los permisos propios de un cargo siguen la misma regla")
  void thePermissionsAPositionCarriesOnItsOwnFollowTheSameRule() {
    var all = position(oldLeader);
    var missingOne = oldLeader.stream().filter(p -> !p.equals("iam.read")).toList();
    var partial = position(missingOne);

    migrateTo("latest");

    assertThat(permissionsOfPosition(all))
        .containsExactlyInAnyOrderElementsOf(with(oldLeader, FOLLOW_UP));
    assertThat(permissionsOfPosition(partial)).containsExactlyInAnyOrderElementsOf(missingOne);
  }

  private void migrateTo(String target) {
    Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .target(target)
        .load()
        .migrate();
  }

  private void update(String sql, Object... args) {
    jdbc.update(sql.formatted(schema), args);
  }

  private UUID customRole(List<String> permissions) {
    var id = UUID.randomUUID();
    update(
        "insert into %s.iam_role (id, name, church_id, permissions)"
            + " values (?, ?, ?, string_to_array(?, ','))",
        id, "Nivel " + id, church, String.join(",", permissions));
    return id;
  }

  private UUID position(List<String> permissions) {
    var id = UUID.randomUUID();
    update(
        "insert into %s.accountability_type (id, name, party_id, category)"
            + " values (?, ?, ?, 'POSITION')",
        id, "Cargo " + id, church);
    permissions.forEach(
        permission ->
            update(
                "insert into %s.position_permission (position_id, permission) values (?, ?)",
                id, permission));
    return id;
  }

  private List<String> permissionsOfRole(UUID role) {
    return jdbc.queryForList(
        "select unnest(permissions) from %s.iam_role where id = ?".formatted(schema),
        String.class,
        role);
  }

  private List<String> permissionsOfPosition(UUID position) {
    return jdbc.queryForList(
        "select permission from %s.position_permission where position_id = ?".formatted(schema),
        String.class,
        position);
  }

  private static List<String> with(List<String> permissions, String... more) {
    var all = new ArrayList<>(permissions);
    all.addAll(List.of(more));
    return all;
  }
}
