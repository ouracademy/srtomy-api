# 0007. Lint de las migraciones nuevas con eslint-plugin-postgresql

- **Estado**: Aceptada (2026-12-08). Ticket: ouracademy/srtomy-api#170, parte de ouracademy/srtomy-studio#1 (fase 1a, guardrails). Investigación: comentario en ese issue. Hecho con los criterios del skill `choose-dependency` del estudio.

## Contexto

El estudio va a unir PRs por su cuenta, y una migración es lo más difícil de deshacer: un `DELETE` o un `UPDATE` sin `WHERE`, borrar una columna o cambiar su tipo pierde datos de clientes. Hace falta una regla determinista que mire las migraciones **nuevas** antes de que se unan. Las existentes nunca se tocan.

## Opciones

- **Sin dependencia nueva**: una regla propia con expresiones regulares sobre el SQL. Falla justo donde importa (`WHERE` en una subconsulta, `DELETE` dentro de un `DO`, mayúsculas, comentarios), y habría que mantenerla nosotros.
- **eslint-plugin-postgresql 0.31.0** (MIT, repositorio baseballyama/eslint-plugin-postgresql, peer `eslint` 8.57, 9 o 10): usa el parser real de PostgreSQL (`libpg-query`), con reglas para todo lo que pedimos.
- **sqlfluff** (Python, MIT): lint de estilo sobre todo; no tiene reglas para estos casos destructivos sin escribirlas.

## Decisión

`tools/migration-lint/`: ESLint 9.39.1 y eslint-plugin-postgresql 0.31.0, versiones exactas y con `package-lock.json`, configuración propia con solo ocho reglas como error (`require-where-in-delete`, `require-where-in-update`, `no-drop-column`, `no-truncate-cascade`, `no-alter-column-type`, `no-rename-column`, `no-rename-table`, `no-on-delete-cascade`), siempre con `--no-inline-config`, y solo sobre las migraciones que el cambio **agrega**.

## Motivo

- Mira el SQL como PostgreSQL lo entiende, no como texto.
- Licencia MIT y mantenido (publicación reciente, un solo mantenedor: es el riesgo); `npm audit` no reportó vulnerabilidades al instalarlo.
- Las dependencias viven aisladas en `tools/migration-lint/`: el servicio Java no depende de ellas.
- La regla que no se puede ver aquí (`TRUNCATE`, `DROP TABLE`, `DO`, `EXECUTE`, cambiar una migración ya existente) la cubre `check-escalation` del estudio.

## Consecuencias

- Hace falta Node 22 o superior para quien toque migraciones (ver `tools/migration-lint/package.json`).
- Un job de CI (`.github/workflows/migration-lint.yml`) corre solo cuando cambia una migración o el lint.
- Al subir de versión mayor `eslint` o el plugin, hay que volver a correr las pruebas de `tools/migration-lint/test/`: cada regla tiene un caso malo y uno bueno.
