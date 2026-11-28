# Estructura por módulos de dominio

El código vive bajo `org.ouracademy.ovejafiel.<modulo>`. Los módulos actuales son:
`party`, `person`, `organization`, `accountability`, `event`, `attendance`,
`complaint`, `user`, `iam`, `invitation`, `notification`, `directory`, y `shared` (no es un módulo de dominio, ver más abajo).

<!-- check-docs ignore: module-info.java (the file this project does not have) -->

Son paquetes Java dentro del mismo proyecto Maven/JAR — no hay `module-info.java`
ni multi-módulo Maven. La regla de aislamiento entre módulos no la impone el
compilador: la impone `src/test/java/org/ouracademy/ovejafiel/ArchitectureTests.java`
(ArchUnit), que corre como parte de `./mvnw test`. Esa clase es la fuente de
verdad ejecutable de las reglas de este documento — si algo acá y el test
difieren, gana el test (y hay que corregir uno de los dos).

## Estructura interna de un módulo

```
<modulo>/
├── domain/              # entidades JPA, records de id tipados, excepciones de dominio
├── command/
│   ├── <accion>/                            # una subcarpeta por acción, en snake_case
│   │   ├── <Accion>Command.java            # record, solo datos
│   │   ├── <Accion>CommandHandler.java      # interfaz, único método handle(...)
│   │   ├── <Accion>CommandHandlerImpl.java  # @Service, implementación
│   │   └── <Accion>Result.java              # DTO de salida
│   └── <Helper>.java                        # solo si lo usa más de una acción
├── query/
│   ├── <consulta>/
│   │   ├── <Consulta>Query.java
│   │   ├── <Consulta>QueryHandler.java      # interfaz, único método handle(...)
│   │   ├── <Consulta>QueryHandlerImpl.java
│   │   └── <Consulta>Result.java
│   └── <Helper>.java
├── repository/             # Spring Data JPA, usado SOLO dentro del propio módulo
└── controller/
    ├── <Modulo>Controller.java
    └── dto/                 # Request/Response del endpoint HTTP
```

Dentro de `command/` y `query/`, cada acción tiene su propia subcarpeta con
sus 3-4 archivos. El nombre de la subcarpeta sale del nombre simple de la
clase `Command`/`Query` sin el sufijo, pasado de UpperCamelCase a
snake_case: `CreateChurchCommand` → `command/create_church/`,
`FindOrganizationByIdQuery` → `query/find_organization_by_id/`. Un `Result`
usado por una sola acción vive en la carpeta de esa acción aunque no se
llame `<Accion>Result` (ej. `AccountabilityResult` en
`accountability/query/get_accountabilities_by_parent_and_types/`).

Excepción: una clase usada por más de una acción del mismo `command/` o
`query/` (un `Result` compartido o un helper tipo `*Info`/`*Writer`/
`*Resolver`) queda en la raíz de `command/`/`query/`, no dentro de la
carpeta de una de ellas, y es `public` para que las subcarpetas la vean.
Ejemplos reales: `organization/command/OrganizationWriter`,
`organization/query/PersonDetailsResolver`,
`person/query/FindPersonResult`. Los `*HandlerImpl` siguen siendo
package-private, así que sus tests viven en la misma subcarpeta (un test por
acción) y una acción que usa otra depende de su `*Handler` (interfaz), nunca
de su `*HandlerImpl`.

Para módulos que llaman servicios externos se usa `gateway/` en vez de
`repository/`, con la misma idea: la llamada externa queda encapsulada y solo
se usa dentro de su propio módulo.

## Reglas que comprueba `ArchitectureTests`

Además del aislamiento entre módulos y de los nombres (más abajo), la prueba revisa:

| Regla | Qué impide |
| --- | --- |
| `domain_depends_on_no_other_layer` | Que `domain/` importe `command`, `query`, `repository`, `gateway` o `controller`. |
| `handlers_do_not_know_http` | Que un handler de `command/` o `query/` use clases de un `controller` (peticiones, respuestas HTTP). |
| `repositories_only_talk_to_the_database` | Que un `repository` dependa de handlers, controladores o gateways. |
| `controllers_go_through_handlers` | Que un controlador use un `repository` o un `gateway`: siempre pasa por un handler. |
| `shared_does_not_depend_on_modules` | Que `shared` importe un módulo. Única excepción: `EntityIdTypeContributor`, que registra los ids de todos. |
| `http_clients_only_in_gateways` | Usar `RestClient`, `RestTemplate`, `WebClient` o `java.net.http.HttpClient` fuera de un `gateway/`. |
| `controllers_live_in_controller_packages` | Un `@RestController` fuera de `controller/` o sin el sufijo `Controller`. |
| `spring_data_repositories_live_in_repository_packages` | Un repositorio de Spring Data fuera de `repository/`. |
| `entities_live_in_domain_packages` | Una `@Entity` fuera de `domain/`. |
| `handler_implementations_are_package_private` | Un `*HandlerImpl` público. |
| `commands_live_in_their_action_package` / `queries_...` | Un `Command`/`Query` fuera de su carpeta en snake_case (`WhatsApp` cuenta como una palabra: `link_whatsapp`). |
| `entity_ids_are_typed` | Un `@Id` que no es un record `EntityId`. Las excepciones que ya existían están en `ENTITIES_WITH_RAW_IDS` (ítem 41 de la deuda técnica). |
| `no_autowired_fields` | `@Autowired`/`@Inject` en un campo: las dependencias van por constructor. |
| `no_standard_streams`, `no_java_util_logging` | `System.out`/`System.err` y `java.util.logging`: se usa el logger. |

Las reglas nuevas solo miran el código de producción; las pruebas pueden usar `@Autowired` y controladores de prueba.

## Autorización

Cada endpoint que toca datos de una iglesia llama primero a
`iam.query.authorize.AuthorizeQueryHandler` con el `sub` del JWT, el nodo
(iglesia, sede, grupo o ministerio) sobre el que actúa y el `Permission` que
necesita. Si el endpoint recibe un evento, una persona o un cargo, primero
resuelve su nodo con el `QueryHandler` del módulo dueño. Sin permiso, el
handler lanza `AccessDeniedException` y la respuesta es 403. Los roles se
heredan hacia abajo por `organization.parent_id`, como en IAM de GCP. Ver
`specs/003-identity-iam/`.

## Documentación de la API (OpenAPI)

El documento OpenAPI (`/v3/api-docs`) no se escribe aparte: sale del **Javadoc** de los
controladores y de sus peticiones (springdoc lo lee con `therapi-runtime-javadoc`). Lo leen el
agente de IA (cada operación es una herramienta, y su descripción es lo único que el modelo sabe
de ella) y el cliente generado de srtomy-ui.

- **Cada método de un controlador lleva Javadoc.** La primera frase es el resumen: empieza con un
  verbo y dice qué hace («Lists the events…», «Creates…»). Después, lo que quien llama necesita
  saber: qué devuelve, qué permiso pide (`events.write`), qué pasa en los casos límite (404, 409) y
  si reemplaza todo o solo una parte. Sin detalles de implementación.
- **Cada parámetro lleva su `@param`** (los de ruta y de consulta): de qué es el id y de dónde se
  saca, el formato de una fecha con un ejemplo, y si es opcional.
- **Cada campo de una petición lleva Javadoc**: en una clase, sobre el campo; en un `record`, con
  `@param` en el Javadoc del record.
- Un método de validación (`isValidTimeZone`) que no es un dato se oculta con
  `@Schema(hidden = true)`.
- `OpenApiTextCustomizer` deja el texto en una línea y sin HTML; no hace falta cuidar los saltos.
- `OpenApiDocumentationIntegrationTests` falla si se publica una operación, un parámetro o un campo de
  petición sin descripción (quedan fuera `/v1/internal/**` y `/v1/webhooks/**`, que no son para
  personas). La misma prueba deja el documento en `target/openapi/srtomy-api.json`, para copiarlo
  a srtomy-ui y srtomy-agent sin levantar la aplicación:
  `./mvnw test -Dtest=OpenApiDocumentationIntegrationTests`.

## Trabajo programado y sistemas externos

**Dentro de la base de datos**, un comando es una transacción (`@Transactional` en el handler): todo o nada.

**Fuera de ella** (correo, WhatsApp, webhooks, otro servicio) no existe esa garantía, así que nunca se llama a un sistema externo dentro de la transacción: si el proveedor falla se pierde el trabajo, y si el commit falla después de enviar queda un mensaje de algo que no existe. Se usa el **outbox transaccional** (módulo `outbox`) con **Cloud Tasks** como cola:

1. El handler guarda su cambio **y** encola un mensaje con `EnqueueMessageCommandHandler` (obligatoriamente dentro de la misma transacción). Para correo basta `SendEmailCommandHandler`. El mensaje es una fila de `outbox_message` (`channel`, `type`, `recipient`, `payload`, `status`).
2. Al encolar, **antes del commit**, se crea una tarea de Cloud Tasks (una cola por canal, `outbox-email`, `outbox-whatsapp`) con el id del mensaje como nombre y **1 segundo de retraso**, para que lo normal sea que la transacción ya haya terminado cuando llegue (si no, el intento responde 503 y la cola reintenta). Si crear la tarea falla, la excepción revierte toda la transacción y el usuario ve el error: no se guarda nada. Si falla el commit después, la tarea no encuentra el mensaje y termina sin hacer nada.
3. Cloud Tasks llama a `POST /v1/internal/outbox/{id}/attempt` (token OIDC de la cuenta del scheduler). El handler bloquea la fila, entrega por el `OutboxMessageHandler` del canal y responde: **200** si salió, ya estaba hecho o se rinde (`FAILED`); **503** para que la cola reintente, también cuando el mensaje aún no existe (el commit puede no haber terminado; si nunca llega, los intentos se agotan sin daño). Los reintentos, con su espera, son los de la cola (`infra/terraform/modules/tasks`); el API solo cuenta intentos y se rinde al llegar a `outbox.max-attempts`, que debe ser igual a `max_attempts` de la cola.
4. Un handler lanza `PermanentDeliveryException` cuando reintentar no sirve (Resend responde 4xx salvo 408, 409, 425 y 429): el mensaje pasa a `FAILED` de inmediato. Cualquier otra excepción es transitoria.
5. Al terminar (`SENT` o `FAILED`) se **borra el `payload`**: puede llevar un secreto (el enlace de una invitación).
6. Si el motivo del mensaje desaparece mientras espera (se cancela o se reemplaza una invitación), se retira con `CancelMessageCommandHandler` en la misma transacción: pasa a `CANCELLED`, se borra su contenido y la tarea, al llegar, ve que ya no está pendiente y no envía nada. Un mensaje ya enviado no se puede retirar.
7. Quien necesite mostrar el estado guarda el id del mensaje y lo consulta con `FindOutboxStatusesQueryHandler` (`PENDING`, `SENT`, `FAILED`). La invitación lo muestra y permite reenviar.
8. Para un envío **masivo** (los cumpleaños de hoy), un job crea las filas con `dispatchNow = false` y las tareas se crean después del commit. El barrido diario de Cloud Scheduler (`POST /v1/internal/outbox/dispatch-pending`) programa las que se quedaron sin tarea.

Un canal nuevo es un `OutboxMessageHandler` (su `channel()` y `deliver(id, recipient, payload)`), que debe poder repetirse sin efecto doble: se entrega **al menos una vez**, y el id del mensaje es la clave de idempotencia con el proveedor (Resend la recuerda 24 horas, por eso la cola nunca reintenta más de 12).

En local y en las pruebas no hay cola: `LocalTaskGateway` intenta la entrega una vez, justo después del commit, y no reintenta.

**Nunca `@Scheduled` ni `@EnableScheduling`** (lo verifica `ArchitectureTests`): Cloud Run puede no tener ninguna instancia encendida y, con varias, cada una dispararía el trabajo. El trabajo en calendario (extender series, barrer el outbox) es un endpoint interno bajo `/v1/internal/**` más un `google_cloud_scheduler_job` en `infra/terraform/modules/scheduler`.

Si algún día hay mucho volumen o servicios en otros lenguajes, el contrato (la tabla `outbox_message` y los handlers por canal) no depende de Java: se puede añadir Debezium o Datastream leyendo la misma tabla y publicando en Pub/Sub, sin cambiar a quien encola.

## Naming — sin excepciones

- Nada de `UseCase` ni `Interactor` en ningún nombre de clase.
- Escrituras: `<Accion>Command` + `<Accion>CommandHandler`. Lecturas:
  `<Consulta>Query` + `<Consulta>QueryHandler`.
- El único método de cualquier handler se llama `handle(...)`. Nunca
  `execute`, `process`, `run` ni otra variante.
- Todo `handle(...)` de un Command/QueryHandler devuelve un tipo cuyo nombre
  termina en `Result` (nunca `Response`/`Output`, y nunca una entidad
  `@Entity` directamente). Puede estar envuelto en `Optional<...Result>` o en
  una colección (`List<...Result>`) — eso sí está permitido.
- `repository/`/`gateway/` no necesitan una interfaz "port" adicional — ya son
  la implementación concreta, y las usan directo los Handlers de su propio
  módulo.

## Comunicación entre módulos — regla estricta

La única forma en que un módulo puede comunicarse con otro es invocando el
`CommandHandler`/`QueryHandler` público del otro módulo. Ningún módulo puede
importar el `repository`, `gateway` o `controller` de otro módulo.

Las relaciones de objeto de dominio dentro del mismo módulo (atributos JPA
tipo FK) se mantienen sin cambios. Para relaciones que CRUZAN módulos: el
módulo que necesita el dato llama al `QueryHandler` del módulo dueño para
validar existencia (el `QueryHandler` devuelve un `Result`, nunca la
entidad), y luego usa `EntityManager.getReference(OtraEntidad.class, id)`
para fijar la referencia JPA al persistir — nunca el `repository` del otro
módulo (eso rompería el aislamiento). Ejemplos reales: `event` validando
`organizationId` vía `organization.FindOrganizationByIdQueryHandler` y luego
usando `EntityManager.getReference(Organization.class, id)`;
`accountability` haciendo lo mismo con `party.domain.Party` para sus
relaciones `child`/`parent` genéricas.

### Excepciones documentadas (las únicas permitidas)

1. **Herencia de clase**: extender `shared.domain.*` (ej. `DomainObject`) o
   `party.domain.Party` directamente desde cualquier módulo está permitido —
   son clases base, no lógica de negocio. `Person`/`Organization extends
   Party` es el ejemplo real.
2. **Tipo concreto exigido por JPA**: un campo `@ManyToOne`/`@OneToOne`/
   `@OneToMany` puede tipar contra la clase `@Entity` concreta de otro
   módulo (bajo su paquete `..domain..`), porque JPA lo exige — pero nunca
   contra su `repository`/`gateway`/`controller`. Ejemplo:
   `event.domain.Event.organization` es de tipo
   `organization.domain.Organization`.
3. **JPQL de solo lectura entre tablas**: una `@Query` JPQL dentro del propio
   `repository` de un módulo puede unir (`join`/`TREAT`) contra la tabla de
   otro módulo para una lectura (ej. `person.repository.PersonRepository`
   uniendo `Accountability`), siempre que no importe la *clase* repository
   del otro módulo — solo sus entidades de dominio. Es una concesión
   pragmática de rendimiento/lectura, no una forma general de saltarse la
   regla de arriba.

Estas tres excepciones son exactamente lo que `ArchitectureTests` permite al
no restringir el sub-paquete `domain`. Cualquier otra forma de cruzar
módulos (incluyendo violaciones temporales durante una migración) se
registra explícitamente en el mapa `PENDING_MIGRATION_EXCEPTIONS` de ese
test, con un comentario de qué paso la resuelve — nunca queda implícita.

## Ciclos de vida (estados y transiciones)

Un estado con más de dos valores (`OutboxStatus`, `InvitationStatus`...) es un
enum, y quien lo cambia es el agregado, no el handler:

- **El agregado valida cada cambio.** Un método como `markSent` o `accept`
  comprueba el estado de origen y falla si la transición no existe. La guarda
  no se queda en el handler que lo llama: otro handler la olvidaría.
- **Qué excepción.** Lo que el usuario puede provocar (aceptar una invitación
  ya aceptada) lanza `DomainValidationException`, o `ConflictException` si el
  cliente debe reaccionar. Lo que solo un bug puede provocar (marcar como
  enviado un mensaje que ya falló) lanza `IllegalStateException`: el 500 y el
  log son lo correcto, porque ningún flujo normal llega ahí.
- **Las transiciones idempotentes se dicen.** Si repetir una transición no
  hace nada a propósito (reintentos de un webhook, `revoke` sobre algo que ya
  no está pendiente), el método lo documenta y una prueba lo fija; no es un
  `if` olvidado.
- **Un estado derivado no se guarda.** Si se calcula (una invitación vencida,
  `Invitation.effectiveStatus`), el cálculo vive en el agregado y los demás lo
  llaman.
- **Una prueba recorre todos los pares** origen-destino y comprueba que solo
  las transiciones de la tabla pasan (ver `OutboxMessageTests`).
- No se añaden librerías de máquinas de estado (Spring Statemachine, etc.):
  un enum y sus guardas bastan para estos tamaños.

## Lo compartido

- Clases base comunes (`DomainObject`, `EntityId`, `IdGenerator`,
  `EntityIdJavaType`, `EntityIdTypeContributor`) van en `shared/domain/`.
- Configuración global de Spring y manejo global de excepciones van en
  `shared/` (ej. `SecurityConfig`, `GlobalExceptionHandler`,
  `WebConfiguration`, `OvejafielApplication`).
- `shared` no es un módulo de dominio: no tiene `command`/`query`/
  `controller` propios con reglas de aislamiento — es la base que todos los
  módulos pueden importar libremente.

## Entity ids

Cada entidad JPA tiene su propia clase de id tipada (un `record implements
EntityId`, ej. `PartyId`, `EventId`), no un `UUID`/`Long` crudo ni un id
genérico compartido entre entidades no relacionadas. La clase de id vive
junto a su entidad, en `<modulo>/domain/`, no en un paquete compartido. Ver
`org.ouracademy.ovejafiel.party.domain.PartyId` (y su entidad `Party`) para el
patrón, y `org.ouracademy.ovejafiel.shared.domain` para el plumbing compartido
(`EntityId`, `IdGenerator`, `EntityIdJavaType`, `EntityIdTypeContributor`)
del que depende cada tipo de id. Todos los ids son UUIDv7, generados en Java
vía un field initializer `@Id XxxId id = XxxId.generate();` — sin
`@GeneratedValue`, sin `AttributeConverter` (Hibernate los rechaza en campos
`@Id`).
