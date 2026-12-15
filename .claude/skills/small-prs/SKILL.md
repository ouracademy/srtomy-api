---
name: small-prs
description: Usar siempre antes de abrir un pull request o de empujar una rama para revisión, y al planear o partir un cambio. Cada PR entrega una función usable de punta a punta (una rebanada vertical, aunque vaya detrás de un flag apagado), nunca una capa técnica suelta; unas 300 líneas son una referencia que se puede pasar explicando por qué.
---

# PRs pequeños, una función usable cada uno

<!-- check-docs ignore: openapi/*.json (only some repos keep a copy) -->

Un PR lo revisa una persona. Si no lo puede leer de una sentada, no lo revisa de verdad. Esta regla es la misma en srtomy-api, srtomy-ui y srtomy-agent.

## La regla

- **Una función usable por PR.** Cada PR entrega algo que un usuario puede usar o que quien revisa puede probar de punta a punta: la pantalla, el botón, la lógica, el acceso a datos y sus pruebas, juntos. Puede ir detrás de un flag apagado; sigue siendo usable con el flag encendido. Nunca un PR por capa técnica (solo el escritor del archivo, solo el botón, solo la pantalla): ninguna de esas partes se puede probar, mostrar en capturas ni unir sola.
- **Un tema por PR.** El PR se explica en una frase: «exporta las personas de un nodo a Excel», «parte el CI en etapas». Si la descripción necesita «y además», son dos PRs.
- **Unas 300 líneas cambiadas son una referencia, no un límite** (agregadas + borradas), sin contar lo que nadie revisa línea por línea: lockfiles, código generado, la especificación OpenAPI copiada (`openapi/*.json`), snapshots. Míralo con el script de este skill:

  ```sh
  bash .claude/skills/small-prs/pr-size.sh            # contra origin/main
  bash .claude/skills/small-prs/pr-size.sh origin/mi-rama-anterior   # en un PR apilado
  ```

  Avisa cuando pasa la referencia (`PR_SIZE_LIMIT`, por defecto 300), pero no falla. Si el PR pasa de 300 líneas, su descripción lleva una sección `## Por qué pasa de 300 líneas`: qué función entrega y por qué no se puede partir en partes que se usen solas.

- **Cada PR deja `main` funcionando**: compila, pasa sus checks y no depende del PR siguiente para tener sentido.
- **Sin mezclar**: un renombre, un refactor o un movimiento mecánico de archivos va en su propio PR, aunque sea grande; dilo en la descripción («solo mueve archivos, sin cambios de contenido»). Lo mismo para un cambio de formato.

## Cómo partir un cambio grande

Parte solo si cada parte sigue siendo usable sola. Si no lo es, deja un solo PR y explica su tamaño.

- **Por función**, de punta a punta: cada PR es una rebanada vertical que atraviesa todas las capas que necesita. Ejemplo: «exportar personas» y «exportar asistencia» son dos PRs, cada uno con su parte del escritor, su botón, su pantalla y sus pruebas.
- **Primero lo que prepara**, si hace falta: un refactor o un movimiento sin cambio de comportamiento, en su propio PR, antes de la función.
- **Al final lo que limpia** lo viejo, si el dueño del producto lo aprobó (ver «Pending work and cleanup» en `AGENTS.md`).

Lo que no se hace: partir por capa técnica para quedar bajo 300 líneas. En ouracademy/srtomy-ui#244 (exportar a Excel) salieron tres PRs, el escritor `.xlsx`, el botón y la pantalla de personas: tres QA, un orden obligatorio para unirlos, y nadie pudo ver ni probar la función, ni sacar su evidencia visual, hasta el tercero.

## PRs apilados

Cuando un cambio necesita varios PRs, cada uno va encima del anterior:

```
main ◀── rama        (PR 1, base: main)
           ◀── rama-2 (PR 2, base: rama)
                 ◀── rama-3 (PR 3, base: rama-2)
```

- Crea `rama-2` desde `rama`, y abre su PR **con base `rama`**, no `main`: así el diff muestra solo lo nuevo.
- En la descripción de cada PR va la pila completa: «Parte 2 de 3. Encima de #12. Sigue #14.»
- Se fusionan en orden, de abajo hacia arriba. Al fusionar el PR 1, GitHub cambia la base del PR 2 a `main` si la rama 1 se borra; si no, cámbiala a mano.
- Si corriges algo en un PR de abajo, lleva el cambio hacia arriba con `git merge` en cada rama de encima (no reescribas historia de una rama que ya tiene PR).
- Si un PR de abajo se fusionó con _squash_, rebasa la rama de encima: `git rebase --onto origin/main <rama-de-abajo> <rama>`.

## La descripción del PR

- **Qué y por qué**, en dos o tres frases: qué función entrega.
- **Cómo revisarlo**: por dónde empezar, qué archivos son mecánicos.
- **Por qué pasa de 300 líneas**, si pasa.
- **La pila**, si es apilado.
- **Qué queda fuera** y dónde quedó anotado (la lista de deuda técnica).

El título sigue Conventional Commits, como los commits.
