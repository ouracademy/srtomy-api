# 0005. Pedir otro enlace de WhatsApp no invalida el anterior

- **Estado:** Aceptada (decidida por el dueño del producto, 30 nov 2026).
- **Antes:** escenario US1.3 de la spec 014 (ouracademy/srtomy-api#128).

## Contexto

La spec 014 pedía que, con una conexión `PENDING`, pedir otro enlace de configuración dejara sin valor el anterior, para que hubiera uno solo activo. El API no lo hace: cada pedido crea un enlace nuevo en Kapso (`RequestSetupLinkCommandHandlerImpl`), y cada enlace vence solo en su `expiresAt`.

## Decisión

No se invalida el enlace anterior.

## Motivo

El dueño del producto lo dio por bueno: el enlace vence solo, y quien lo usa conecta el número de su propia iglesia, que es lo que se busca.

## Consecuencias

- Mientras no venzan, puede haber varios enlaces de la misma iglesia que sirven.
- Conecta el primero que se use; la conexión es una por iglesia.
