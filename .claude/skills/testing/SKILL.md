---
name: testing
description: El estándar de pruebas de la casa en srtomy-api (niveles y nombres, cómo escribir cada prueba y los dobles). Complementa a la skill `tdd` de Matt Pocock (el ciclo rojo→verde); si se contradicen, gana esta. Usar siempre que escribas, cambies, muevas o revises pruebas (JUnit, Mockito, @WebMvcTest, @SpringBootTest) o un doble de prueba, y al corregir un bug. Dice en qué nivel de la pirámide va cada prueba (unit, component, integration, smoke), cómo se llama la clase para que el CI la corra en su etapa y cuándo usar y verificar un doble de prueba.
---

# Estándar de pruebas de srtomy-api (Java, Spring Boot)

Este skill es **el** estándar de pruebas de la casa: la única fuente de los niveles, los nombres, los dobles y las herramientas. `AGENTS.md` y `docs/code-style.md` solo apuntan aquí.

## Común a los tres repos

> Este bloque es **idéntico** en srtomy-api, srtomy-ui y srtomy-agent. Si lo cambias, cámbialo en los tres en el mismo momento. Lo propio de cada repo va en «En este repo», más abajo.

### Con la skill `tdd`

`tdd` (de Matt Pocock) dice _cuándo_ escribir la prueba: el ciclo rojo→verde→refactor. Este skill dice _cuál_ escribir y _cómo_: en qué nivel, con qué etiqueta, con qué dobles. Se usan juntas; si se contradicen, gana este, porque es el específico de la casa.

### La regla y su porqué

Cada prueba va en el nivel más bajo de la pirámide que detecta la falla, y su nombre o su etiqueta dice ese nivel, para que el CI corra primero lo rápido y los checks lo comprueben. Un e2e es un criterio de aceptación de un issue (`@story`) o un recorrido por varias funciones (`@journey`); una validación, un mensaje de error o un estado de carga nunca es e2e. **La corrección de un bug trae una prueba que falla sin ella.**

Por qué: el producto guarda datos personales y la asistencia de los miembros de una iglesia, así que una regresión cuesta cara; una prueba más arriba de lo necesario es lenta y frágil, y fallar primero en las rápidas ahorra minutos y apunta a dónde está el error.

### Lo que la app hace lo dicen las pruebas

Cada `@story` cita su issue, se agrupa por «Módulo › Funcionalidad» (por ejemplo «Eventos › Inscripción») y cada caso es un escenario escrito en español, que se lee como el criterio de aceptación que prueba.

### Los niveles

De abajo hacia arriba: muchas pruebas abajo, pocas arriba. El CI los corre en este orden y se detiene en el primero que falla, así un error se ve en segundos y no después de los e2e.

| Nivel              | Qué prueba                                                                                                                                    | Cuántas    |
| ------------------ | --------------------------------------------------------------------------------------------------------------------------------------------- | ---------- |
| **unit**           | Lógica pura: una función, una regla de negocio, una validación. Sin framework, sin red, sin base de datos.                                    | La mayoría |
| **component**      | Un módulo con sus bordes reemplazados por dobles: un controlador, una pantalla, una ruta HTTP.                                                | Muchas     |
| **integration**    | Con infraestructura real: Postgres, el contexto completo, la cadena de seguridad, las migraciones.                                            | Pocas      |
| **smoke**          | Que lo compilado arranca y responde lo básico. Menos de un minuto entre todas.                                                                | Un puñado  |
| **e2e `@story`**   | Una historia de usuario: un criterio de aceptación de su issue de GitHub, en una pantalla, desde un estado preparado.                         | Pocas      |
| **e2e `@journey`** | El recorrido de una persona por varias funciones, de principio a fin («la iglesia crea un evento, alguien se inscribe, se marca su ingreso»). | Muy pocas  |

Las pruebas de **contrato** entre repos son trabajo futuro (lista de deuda técnica de srtomy-ui).

### Cómo elegir el nivel

1. **Todo cambio de lógica trae su prueba**, junto al archivo que prueba; el hook Stop de Claude Code la pide si falta.
2. **Pregúntate qué se rompería** y escribe la prueba en el nivel más bajo que lo detecta. Una regla de negocio se rompe en una función: unit. Un mapeo HTTP se rompe en el controlador: component. Una consulta SQL se rompe contra Postgres: integration.
3. **Una validación, un mensaje de error, un estado de carga o un permiso sobre un botón nunca son e2e.** Son unit o component.
4. **No repitas arriba lo que ya prueba abajo.** El nivel de arriba prueba que las piezas se conectan (el camino feliz y un caso de error), no cada variante de la regla.
5. **Un e2e es `@story` o `@journey`**, y lo dice en su etiqueta. Una `@story` cita su issue de GitHub. Antes de agregar un e2e, comprueba que no basta con uno de component.
6. **Un bug se reproduce en el nivel más bajo posible**, con una prueba que falla sin la corrección.
7. **Cada prueba dice su nivel** en el nombre del archivo o en su etiqueta (ver «En este repo»). El CI y los hooks lo usan para correrla en su etapa, y lo comprueban.
8. **Prueba comportamiento, no implementación**, y sin red: lo que está fuera del repo se reemplaza por un doble.

### Dobles de prueba

Un **doble** es cualquier sustituto de una dependencia en una prueba. Se usa la API del framework (Mockito, `vi.fn`, `vi.mock`) tal cual, sin discutir si es stub, spy o mock; la referencia del vocabulario es _xUnit Test Patterns_ (<http://xunitpatterns.com/Test%20Double%20Patterns.html>).

1. **Verifica resultados o estado antes que llamadas.** Verifica una llamada (`verify`, `toHaveBeenCalledWith`) solo cuando esa interacción es el requisito: se envía un correo, se publica un evento, se llama a una API externa.
2. **No verifiques llamadas cuyo único fin es devolver un valor** que ya se refleja en el resultado.
3. **Nunca reemplaces partes del código bajo prueba**: evita `spy()` o `spyOn` sobre él. Solo se reemplazan sus dependencias.
4. **Para almacenamiento con mucha interacción, prefiere un fake en memoria** a encadenar muchos stubs.
5. **Cada dependencia sustituida por un doble tiene al menos una prueba con la implementación real** (normalmente de integración).

### Al bajar una prueba de nivel

Muévela en vez de borrarla: escribe la prueba nueva abajo, comprueba que falla si rompes lo que prueba, y recién entonces quita la de arriba. Si arriba quedaba algo que solo ella probaba (la conexión entre piezas), deja un caso que lo cubra.

## En este repo

| Nivel           | Herramienta                                                                                                          | Nombre de la clase  | Ejemplo                                        |
| --------------- | -------------------------------------------------------------------------------------------------------------------- | ------------------- | ---------------------------------------------- |
| **unit**        | JUnit 5 y AssertJ; colaboradores con Mockito (`@ExtendWith(MockitoExtension.class)`). Sin Spring.                    | `*Tests`            | un `*CommandHandler`, un validador, el dominio |
| **component**   | `@WebMvcTest` con `MockMvcTester` y los handlers simulados (`@MockitoBean`).                                         | `*Tests`            | `AttendanceCheckInControllerTests`             |
| **integration** | `@SpringBootTest` con el Postgres de `docker compose` / del CI.                                                      | `*IntegrationTests` | `SecurityConfigIntegrationTests`               |
| **smoke**       | `@SpringBootTest(webEnvironment = RANDOM_PORT)`: el contexto arranca, `/actuator/health` y `/v3/api-docs` responden. | `*SmokeTests`       | —                                              |
| **e2e**         | No hay en este repo: los recorridos completos se prueban en srtomy-ui (`tests/`).                                    | —                   | —                                              |

- El sufijo es el nivel, y `ArchitectureTests` lo comprueba (`full_context_tests_say_so_in_their_name`): `*IntegrationTests` y `*SmokeTests` cargan el contexto completo y son lentos; todo lo demás es `*Tests` y no lo carga. Una clase con `@SpringBootTest` que no termina en uno de esos dos sufijos está mal nombrada.
- **Una regla de dominio** (fechas que deben caer dentro de un evento, cupos, estados permitidos) se prueba en unit, sobre el dominio o el handler. En `*IntegrationTests` queda el camino feliz y un caso de error que muestre que la regla está conectada (el 400 llega), no cada variante de la regla.
- **Un controlador** se prueba con `@WebMvcTest`: el mapeo, los códigos HTTP, el permiso que pide (`AuthorizeQueryHandler` simulado) y que el cuerpo se valida, con un 400 por ruta que muestre que `@Valid` está conectado. Las variantes de una validación no van aquí.
- **Una validación del cuerpo** (Bean Validation en un DTO, o una anotación propia) se prueba en unit, con un `Validator` y sin Spring. La anotación propia, con todas sus variantes, sobre un record de prueba. Cada DTO que la usa, con un caso válido y uno inválido, incluida la cascada `@Valid` de un objeto anidado (`EventRequestTests`). En el controlador queda solo el 400 de cada ruta, y sobra si otra prueba de esa ruta ya lo muestra.
- **Antes de commitear**, por cada prueba nueva que no es unit, di qué prueba que ninguna de abajo pruebe; si no puedes, bájala o quítala. La señal más común de que una regla se repite arriba es un `@ParameterizedTest` con muchas variantes en un `*ControllerTests` o un `*IntegrationTests`.
- **`@SpringBootTest` solo cuando hace falta el contexto completo**: la cadena de filtros de seguridad de punta a punta, Flyway, transacciones que cruzan módulos, consultas JPA no triviales, el outbox.
- **Las historias.** Una clase que prueba los criterios de aceptación de un issue lleva `@Story(value = "Módulo › Funcionalidad", issue = 123)` (`shared/Story.java` de `src/test`, que trae `@Tag("story")` adentro), o `issue = {118, 119}` si cubre escenarios de más de un issue, y cada método de prueba un `@DisplayName` en español que se lee como el escenario. El nivel lo sigue diciendo el sufijo. Varias clases pueden ser de la misma funcionalidad: repiten el título y el issue. Una clase que mezcla funcionalidades, o criterios de aceptación con pruebas técnicas, pone los de cada issue en una clase interna `@Nested` con su propio `@Story`, y deja afuera, sin `@Story`, las técnicas (no salen en el catálogo); una `@Story` no va dentro de otra. Los módulos son pocos y salen de las secciones del portal y del `GLOSSARY.md`; la lista es `STORY_MODULES` en `ArchitectureTests`, la misma que usa srtomy-ui, y un módulo nuevo se agrega en los dos repos. `ArchitectureTests` falla si el título no tiene esa forma, el módulo no está en la lista, no cita ningún issue, alguno no es mayor que 0 o se repite, a un método le falta su `@DisplayName` o una `@Story` está dentro de otra.

  ```java
  @Story(value = "Eventos › Inscripción", issue = 123)
  class EventRegistrationIntegrationTests {
    @Test
    @DisplayName("al agotarse los cupos, una inscripción más se rechaza")
    void rejectsRegistrationWhenFull() { /* … */ }
  }
  ```

- Los datos de prueba se arman con los `*Fixtures` que ya existen en cada módulo; no copies inserts entre clases.

### Comandos

Los mismos del CI, que corre las etapas en este orden y se detiene en la primera que falla (`.github/workflows/ci.yml`):

```sh
./mvnw test -Dtest=FooTests                                        # una clase
./mvnw verify -Dtest='!*IntegrationTests*,!*SmokeTests*'             # 1: unit y component, formato y JaCoCo (sin base de datos)
./mvnw test -Dtest='*IntegrationTests' -Djacoco.skip=true          # 2: integración (Postgres)
./mvnw test -Dtest='*SmokeTests' -Djacoco.skip=true                # 3: smoke
./mvnw verify                                                      # todo junto, antes de abrir el PR
python3 scripts/features.py                                        # lo que hace la API: módulo → funcionalidad → escenarios (--md, en Markdown)
```

La cobertura (el piso de JaCoCo) se mide solo en la etapa 1.
