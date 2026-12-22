# Code style

## Domain modules

The code lives under `org.ouracademy.ovejafiel.<module>`; the modules are the `MODULES` list of `src/test/java/org/ouracademy/ovejafiel/ArchitectureTests.java`, plus `shared`, which is not a domain module (see below).

<!-- check-docs ignore: module-info.java (the file this project does not have) -->

They are Java packages of one Maven project and JAR: there is no `module-info.java` and no multi-module Maven. The compiler does not keep the modules apart; `ArchitectureTests` (ArchUnit, part of `./mvnw test`) does. That class is the executable source of truth of this document: each rule is an `@ArchTest` with its reason. If this text and the test disagree, the test wins, and one of the two gets fixed.

## Inside a module

```
<module>/
├── domain/              # JPA entities, typed id records, domain exceptions
├── command/
│   ├── <action>/                            # one folder per action, in snake_case
│   │   ├── <Action>Command.java            # record, data only
│   │   ├── <Action>CommandHandler.java      # interface, a single handle(...) method
│   │   ├── <Action>CommandHandlerImpl.java  # @Service, the implementation
│   │   └── <Action>Result.java              # output DTO
│   └── <Helper>.java                        # only if more than one action uses it
├── query/
│   ├── <query>/
│   │   ├── <Query>Query.java
│   │   ├── <Query>QueryHandler.java         # interface, a single handle(...) method
│   │   ├── <Query>QueryHandlerImpl.java
│   │   └── <Query>Result.java
│   └── <Helper>.java
├── repository/             # Spring Data JPA, used ONLY inside its own module
└── controller/
    ├── <Module>Controller.java
    └── dto/                 # request and response of the HTTP endpoint
```

Each action has its own folder in `command/` or `query/` with its three or four files. The folder is the simple name of the `Command` or `Query` class without the suffix, from UpperCamelCase to snake_case: `CreateChurchCommand` → `command/create_church/`, `FindOrganizationByIdQuery` → `query/find_organization_by_id/`. A `Result` used by one action lives in that action's folder even when it is not called `<Action>Result` (`AccountabilityResult` in `accountability/query/get_accountabilities_by_parent_and_types/`).

The exception: a class used by more than one action of the same `command/` or `query/` (a shared `Result`, or a helper such as `*Info`, `*Writer`, `*Resolver`) stays at the root of `command/` or `query/` and is `public`, so the folders can see it. Real ones: `organization/command/OrganizationWriter`, `organization/query/PersonDetailsResolver`, `person/query/FindPersonResult`. The `*HandlerImpl` stay package-private, so their tests live in the same folder (one test per action), and an action that uses another depends on its `*Handler` interface, never on its `*HandlerImpl`.

A module that calls an outside service uses `gateway/` instead of `repository/`, with the same idea: the outside call is wrapped there and only used inside its module.

## Authorization

Every endpoint that touches a church's data first calls `iam.query.authorize.AuthorizeQueryHandler` with the JWT's `sub`, the node it acts on (church, location, group or ministry) and the `Permission` it needs. If the endpoint receives an event, a person or a position, it first resolves its node with the `QueryHandler` of the module that owns it. Without the permission the handler throws `AccessDeniedException` and the answer is 403. How roles and positions give access is in the README («Users and access»).

## The API document (OpenAPI)

The OpenAPI document (`/v3/api-docs`) is not written apart: it comes from the **Javadoc** of the controllers and their requests (springdoc reads it with `therapi-runtime-javadoc`). The AI agent reads it (each operation is a tool, and its description is all the model knows about it), and so does the generated client of srtomy-ui.

- **Every controller method has Javadoc.** The first sentence is the summary: it starts with a verb and says what it does ("Lists the events…", "Creates…"). Then what a caller needs: what it returns, which permission it asks for (`events.write`), the edge cases (404, 409), and whether it replaces everything or a part. No implementation details.
- **Every parameter has its `@param`** (path and query): what the id is of and where to get it, the format of a date with an example, and whether it is optional.
- **Every field of a request has Javadoc**: on the field in a class, with `@param` in the Javadoc of a `record`.
- A validation method that is not data (`isValidTimeZone`) is hidden with `@Schema(hidden = true)`.
- `OpenApiTextCustomizer` puts the text on one line, without HTML; line breaks need no care.
- `OpenApiDocumentationIntegrationTests` fails when an operation, a parameter or a request field is published without a description (`/v1/internal/**` and `/v1/webhooks/**` are left out: they are not for people). The same test leaves the document in `target/openapi/srtomy-api.json`, to copy to srtomy-ui and srtomy-agent without starting the app: `./mvnw test -Dtest=OpenApiDocumentationIntegrationTests`.

## Comments

Comment the **why**, not the what: a rule that is not visible, a constraint, a trade-off or a surprise. If the code needs a comment to be understood, it may need a better name. The Javadoc of controllers and requests is not a comment but the API document (the section above). Do not leave commented-out code: it is in git. No `TODO` in the code either: open an issue. What an ADR already says is linked (`docs/adr/`), not copied.

## Scheduled work and outside systems

**Inside the database**, a command is one transaction (`@Transactional` on the handler): all or nothing.

**Outside it** (email, WhatsApp, webhooks, another service) there is no such guarantee, so an outside system is never called inside the transaction: if the provider fails the work is lost, and if the commit fails after sending, a message goes out about something that does not exist. The **transactional outbox** (module `outbox`) is used, with **Cloud Tasks** as the queue:

1. The handler saves its change **and** enqueues a message with `EnqueueMessageCommandHandler`, always inside the same transaction. For email, `SendEmailCommandHandler` is enough. The message is a row of `outbox_message` (`channel`, `type`, `recipient`, `payload`, `status`).
2. On enqueue, **before the commit**, a Cloud Tasks task is created (one queue per channel: `outbox-email`, `outbox-whatsapp`) named by the message id, with a **1-second delay**, so that the transaction has usually finished when it arrives (if not, the attempt answers 503 and the queue retries). If creating the task fails, the exception rolls back the whole transaction and the user sees the error: nothing is saved. If the commit fails afterwards, the task does not find the message and ends doing nothing.
3. Cloud Tasks calls `POST /v1/internal/outbox/{id}/attempt` (OIDC token of the scheduler's account). The handler locks the row, delivers through the channel's `OutboxMessageHandler` and answers **200** if it went out, was already done or gives up (`FAILED`), and **503** for the queue to retry, also when the message does not exist yet (the commit may not have finished; if it never arrives, the attempts run out harmlessly). Retries and their waits are the queue's (`infra/terraform/modules/tasks`); the API only counts attempts and gives up at `outbox.max-attempts`, which must equal the queue's `max_attempts`.
4. A handler throws `PermanentDeliveryException` when retrying is pointless (Resend answers 4xx except 408, 409, 425 and 429): the message goes to `FAILED` at once. Any other exception is transient.
5. Once done (`SENT` or `FAILED`), the **`payload` is deleted**: it may hold a secret (the link of an invitation).
6. If the reason for a waiting message goes away (an invitation is cancelled or replaced), it is withdrawn with `CancelMessageCommandHandler` in the same transaction: it goes to `CANCELLED`, its content is deleted, and the task, when it arrives, sees it is no longer pending and sends nothing. A message already sent cannot be withdrawn.
7. Whoever needs to show the status keeps the message id and asks `FindOutboxStatusesQueryHandler` (`PENDING`, `SENT`, `FAILED`). The invitation shows it and lets it be sent again.
8. For a **bulk** send (today's birthdays), a job creates the rows with `dispatchNow = false` and the tasks are created after the commit. The daily sweep of Cloud Scheduler (`POST /v1/internal/outbox/dispatch-pending`) schedules the ones left without a task.

A new channel is an `OutboxMessageHandler` (its `channel()` and `deliver(id, recipient, payload)`) that must be safe to repeat: delivery is **at least once**, and the message id is the idempotency key with the provider (Resend remembers it for 24 hours, which is why the queue never retries for more than 12).

Locally and in the tests there is no queue: `LocalTaskGateway` tries the delivery once, right after the commit, and does not retry.

**Never `@Scheduled` or `@EnableScheduling`** (`ArchitectureTests` checks it): Cloud Run may have no instance running and, with several, each would fire the work. Work on a calendar (extending series, sweeping the outbox) is an internal endpoint under `/v1/internal/**` (only the scheduler's service account may call it, see `InternalSecurityConfig`) plus a `google_cloud_scheduler_job` in `infra/terraform/modules/scheduler`.

If the volume ever grows, or services in other languages appear, the contract (the `outbox_message` table and the handlers per channel) does not depend on Java: Debezium or Datastream can read the same table and publish to Pub/Sub without changing who enqueues.

## Naming, with no exceptions

- No `UseCase` or `Interactor` in any class name.
- Writes: `<Action>Command` and `<Action>CommandHandler`. Reads: `<Query>Query` and `<Query>QueryHandler`.
- The only method of any handler is `handle(...)`; never `execute`, `process`, `run` or another.
- Every `handle(...)` of a command or query handler returns a type whose name ends in `Result` (never `Response` or `Output`, and never an `@Entity`). It may be wrapped in `Optional<...Result>` or a collection (`List<...Result>`).
- `repository/` and `gateway/` need no extra "port" interface: they are the concrete implementation, used directly by the handlers of their module.

## Between modules, strictly

A module talks to another only by calling the other's public `CommandHandler` or `QueryHandler`. No module imports another's `repository`, `gateway` or `controller`.

Object relations inside a module (JPA attributes such as a foreign key) stay as they are. For relations that **cross** modules, the module that needs the data calls the owning module's `QueryHandler` to check that it exists (it returns a `Result`, never the entity), and then uses `EntityManager.getReference(OtherEntity.class, id)` to set the JPA reference on save, never the other module's `repository`. Real ones: `event` checks `organizationId` through `organization.FindOrganizationByIdQueryHandler` and then uses `EntityManager.getReference(Organization.class, id)`; `accountability` does the same with `party.domain.Party` for its generic `child` and `parent`.

### The documented exceptions (the only ones)

1. **Class inheritance**: extending `shared.domain.*` (such as `DomainObject`) or `party.domain.Party` from any module is allowed; they are base classes, not business logic. `Person` and `Organization extends Party` is the real case.
2. **A concrete type JPA requires**: a `@ManyToOne`, `@OneToOne` or `@OneToMany` field may be typed with the concrete `@Entity` of another module (under its `..domain..` package), because JPA requires it, but never with its `repository`, `gateway` or `controller`. Example: `event.domain.Event.organization` is an `organization.domain.Organization`.
3. **Read-only JPQL across tables**: a JPQL `@Query` in a module's own `repository` may join (`join`, `TREAT`) another module's table for a read (`person.repository.PersonRepository` joining `Accountability`), as long as it does not import the other module's repository *class*, only its domain entities. It is a pragmatic allowance for reads, not a general way around the rule.

These three are exactly what `ArchitectureTests` allows by not restricting the `domain` subpackage. Any other way of crossing modules, even a temporary one during a migration, is written down in the `PENDING_MIGRATION_EXCEPTIONS` map of that test, with a comment on which step removes it; it is never implicit.

## Life cycles (states and transitions)

A state with more than two values (`OutboxStatus`, `InvitationStatus`…) is an enum, and the aggregate changes it, not the handler:

- **The aggregate checks each change.** A method such as `markSent` or `accept` checks the state it comes from and fails if the transition does not exist. The guard does not stay in the handler that calls it: another handler would forget it.
- **Which exception.** What a user can cause (accepting an invitation already accepted) throws `DomainValidationException`, or `ConflictException` if the client must react. What only a bug can cause (marking as sent a message that already failed) throws `IllegalStateException`: the 500 and the log are right, because no normal flow gets there.
- **Idempotent transitions are said.** If repeating a transition does nothing on purpose (webhook retries, `revoke` on something no longer pending), the method says so and a test pins it; it is not a forgotten `if`.
- **A derived state is not stored.** If it is computed (an expired invitation, `Invitation.effectiveStatus`), the computation lives in the aggregate and the rest call it.
- **A test walks every pair** of from and to states and checks that only the transitions of the table pass (see `OutboxMessageTests`).
- No state machine libraries (Spring Statemachine and the like): an enum and its guards are enough at these sizes.

## Feature flags

New behaviour goes behind a flag that is off. Flags are global (no per-user evaluation) and are read through `shared.flags.FeatureFlags`; the real implementation reads PostHog (ADR 0003 of the studio, ADR 0008) when `posthog.project-token` and `posthog.host` are both set, and otherwise answers every flag with its declared default (off) without calling anything. A timeout (500 ms), an error or an unknown key also answer the default; answers are cached 30 s per process (5 s for a failure), see `PostHogFeatureFlags`. Tests inject `InMemoryFeatureFlags` to turn any flag on or off.

Each flag is declared once, in `FeatureFlagRegistry`: key (`<type>_<function>`, lowercase with underscores; emergency flags are named by their emergency state, `ops_disable_<function>`, so `false` is normal), type (`release`, `experiment` or `ops`), default (always off), ticket and, for `release` only, expiration date and cleanup ticket. `FeatureFlagRegistryTests` (part of `./mvnw verify`) fails on a missing field, a default that is on, a bad key or an expired `release` flag.

## Migrations

A schema change is a new Flyway migration in `src/main/resources/db/migration`, named by timestamp (`V<yyyyMMddHHmmss>__description.sql`, made with `tools/migration-lint/new.sh`; why in ADR 0011), never with the next sequential number: two parallel branches would take the same one. `tools/migration-lint/versions.sh` refuses a new migration named otherwise and two migrations with the same version, in pre-commit and in CI. An applied migration is never edited, because Flyway checks its checksum and the database of a church already ran it. The migrations a change adds are linted by `tools/migration-lint/` (rules in its `eslint.config.js`, why in ADR 0007): it rejects what loses data, such as a `DELETE` or `UPDATE` without `WHERE`, dropping or renaming a column or table, changing a column type, `TRUNCATE ... CASCADE` and `ON DELETE CASCADE`, and a migration cannot switch a rule off. Flyway itself refuses `clean` and a badly named file (`spring.flyway` in `application.yml`, checked by `FlywaySettingsTests`).

## What is shared

- Common base classes (`DomainObject`, `EntityId`, `IdGenerator`, `EntityIdJavaType`, `EntityIdTypeContributor`) go in `shared/domain/`.
- Global Spring configuration and global exception handling go in `shared/` (`SecurityConfig`, `GlobalExceptionHandler`, `WebConfiguration`, `OvejafielApplication`).
- `shared` is not a domain module: it has no `command`, `query` or `controller` of its own with isolation rules; it is the base every module may import.

## Entity ids

Every JPA entity has its own typed id class (a `record implements EntityId`, such as `PartyId` or `EventId`), not a raw `UUID` or `Long`, nor a generic id shared by unrelated entities. The id class lives next to its entity, in `<module>/domain/`. See `org.ouracademy.ovejafiel.party.domain.PartyId` (and its entity `Party`) for the pattern, and `org.ouracademy.ovejafiel.shared.domain` for the shared plumbing every id type depends on (`EntityId`, `IdGenerator`, `EntityIdJavaType`, `EntityIdTypeContributor`). All ids are UUIDv7, generated in Java by a field initializer, `@Id XxxId id = XxxId.generate();`: no `@GeneratedValue`, no `AttributeConverter` (Hibernate refuses them on `@Id` fields).
