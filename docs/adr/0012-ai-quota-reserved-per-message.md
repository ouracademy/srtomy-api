# 0012. La cuota del asistente se reserva por mensaje, en una sentencia

- **Estado**: Aceptada (2026-12-20). Ticket: ouracademy/srtomy-api#218, parte de la spec ouracademy/srtomy-api#211. Plan del Arquitecto en ese ticket.

## Contexto

El asistente de IA no debe pasar la cuota mensual de la iglesia ni su tope en dólares, aunque corran varias instancias del agente, y un mensaje que el modelo no llegó a responder no debe contar.

## Decisión

- srtomy-api es la única que cuenta. El agente pide `reserve` antes del modelo y `record` después (`/v1/internal/billing/ai-usage/**`, solo la cuenta de servicio del agente).
- `reserve` comprueba y cuenta en una sola sentencia condicionada sobre la fila de la iglesia y el mes (`insert ... on conflict ... do update ... where`), sin bloqueo aparte.
- Cada reserva tiene un id y una fila en `billing_ai_reservation`. `record` la consume una sola vez: suma tokens y costo, o devuelve el mensaje si el modelo no respondió (`answered: false`).
- El mes es el de Lima (`billing.zone`). Con `quota` y `spend` a la vez, el motivo es `quota`. El tope en dólares es inclusivo: con el costo igual al tope se niega.
- Con el flag `release_plans_and_payments` apagado, `reserve` dice que sí sin contar y `record` no hace nada.

## Motivo

Se descartó contar en el agente (no sabe el plan y cada instancia tendría su propia cuenta) y contar sin id de reserva (un `record` repetido sumaría dos veces y un fallo del modelo dejaría un mensaje cobrado sin respuesta). No se registró otra razón que la de la spec ouracademy/srtomy-api#211 y los criterios de QA del ticket.

## Consecuencias

- Una reserva sin `record` (el agente se cayó) queda contada, que es lo prudente; sus filas se limpian aparte (`docs/tech-debt-and-future-work.md`).
- Los endpoints no salen en el OpenAPI público (`/v1/internal/**`).
- Los precios por modelo son configuración (`billing.ai.*`), no código; la cuota y el tope de cada plan están en su plantilla ([0013](0013-plan-templates-in-the-database.md)).
