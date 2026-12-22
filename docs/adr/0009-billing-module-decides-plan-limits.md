# 0009. El módulo `billing` decide el plan y los topes; los demás le preguntan

- **Estado**: Aceptada (2026-12-18). Ticket: ouracademy/srtomy-api#212, parte de la spec ouracademy/srtomy-api#211. Plan del Arquitecto en ese ticket. Dónde viven precios y topes: reemplazado por [0013](0013-plan-templates-in-the-database.md).

## Contexto

La spec ouracademy/srtomy-api#211 introduce planes con topes (personas, sedes y, más adelante, funciones, IA y recordatorios) que varios módulos deben respetar.

## Decisión

Un módulo nuevo `billing` es el único que sabe qué plan tiene una iglesia y qué permite. Los demás módulos le preguntan por su `CheckCapacityQueryHandler` (y más adelante por un `CheckFeatureQueryHandler`), nunca leen sus tablas. El plan es de la iglesia, y cualquier nodo responde por su iglesia. Un tope se responde siempre con **402** `ProblemDetail` con un `code` estable (`limit.*`, `feature.*`) y un mensaje en español. Precios y topes viven en configuración por plan (`billing.<plan>.*`). Sin suscripción, el plan es `FREE`, y se calcula: no hay fila ni tabla hasta que un ticket la necesite.

## Motivo

Se descartó poner el tope en cada handler (se olvidaría uno) y guardar el contador en la iglesia (se desfasaría). No se registró otra razón que la de la spec ouracademy/srtomy-api#211.

## Consecuencias

- `person` y `organization` dependen de `billing` por su `QueryHandler`, y `billing` de ellos por sus consultas de conteo; `ArchitectureTests` lo acepta (el módulo está en `MODULES`).
- Todo se lee detrás del flag `release_plans_and_payments`: apagado, `check_capacity` no cuenta ni rechaza y `GET /billing` responde 404.
- La tabla `billing_subscription` llega con ouracademy/srtomy-api#213: guarda solo el día en que empezó la prueba de 15 días de Completo (al crear la iglesia, una sola vez). El estado (`TRIAL` o `FREE`) se calcula con ese día y el reloj; una iglesia sin fila sigue en `FREE`.
