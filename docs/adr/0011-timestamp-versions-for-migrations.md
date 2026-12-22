# 0011. Versiones por fecha para las migraciones nuevas

- **Estado**: Aceptada (2026-12-21). Origen: dos migraciones `V1.32.0` llegaron a `main` con minutos de diferencia y la API dejó de arrancar (ouracademy/srtomy-api#240).

## Contexto

Las migraciones eran secuenciales (`V1.31.0`, `V1.32.0`…): cada rama toma «el siguiente número». Si dos ramas se abren a la vez, las dos toman el mismo, cada CI pasa por separado, y el choque aparece en `main`, donde Flyway se niega a arrancar. Pasa con varios agentes trabajando en paralelo y pasaría igual con varias personas.

## Opciones

- **Seguir secuencial** y renumerar a mano antes de mergear: depende de la disciplina de cada quien y ya falló.
- **Versión por fecha** (año, mes, día, hora, minuto y segundo en UTC, por ejemplo `V20261221103000`): lo que Flyway recomienda para equipos en paralelo. Dos ramas casi nunca eligen el mismo segundo.
- **Solo un check de CI** que pruebe la rama unida a `main`: atrapa el choque, pero no lo evita, y obliga a renumerar cada vez.

## Decisión

Las migraciones nuevas se llaman `V<yyyyMMddHHmmss>__descripcion.sql` (`tools/migration-lint/new.sh` la crea). Las que ya están en `main` no se renombran (son inmutables, ADR 0007 y `immutable.sh`) y como 20261221… es mayor que 1.x.0, el orden se mantiene. Además:

- `tools/migration-lint/versions.sh` rechaza una migración nueva con otro nombre y dos migraciones con la misma versión, en pre-commit y en el job `migration versions unique` de CI, que corre sobre la unión del PR con su base.
- `spring.flyway.out-of-order` queda en `true`: una rama que tardó en mergearse puede traer una versión menor que una ya aplicada, y sin esto Flyway no arrancaría.

## Motivo

El choque se evita en vez de detectarse tarde, y sirve igual para agentes y personas.

## Consecuencias

- Con `out-of-order`, una migración puede aplicarse después de otra con versión mayor. Si dos migraciones nuevas dependen una de la otra, la segunda debe crearse después de que la primera esté en `main`.
- El check de CI solo ve la unión con la base en el momento en que corre. Para cubrir dos PR que se mergean con minutos de diferencia, conviene activar en GitHub «Require branches to be up to date» o la cola de merge en `main` (hoy sin protección de rama); es un ajuste de GitHub, no del repo.
