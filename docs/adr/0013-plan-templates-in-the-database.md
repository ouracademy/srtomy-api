# 0013. Los planes son plantillas en la base de datos, y cada iglesia está enlazada a la suya

- **Estado**: Aceptada (2026-12-22). Reemplaza la frase de [0009](0009-billing-module-decides-plan-limits.md) y de [0012](0012-ai-quota-reserved-per-message.md) sobre precios y topes en configuración. Parte de la spec ouracademy/srtomy-api#211.

## Contexto

Los precios y topes de Gratis, Básico y Completo vivían en configuración (`billing.<plan>.*`, con valores por defecto en el código), y la landing de srtomy-ui tenía otra copia escrita a mano (precios, topes, el extra del número propio). Cambiar un precio exigía tocar dos lugares. Además, que una iglesia estuviera en un plan era un cálculo, sin un enlace que permitiera contar cuántas iglesias hay en cada plan.

## Decisión

El dueño del producto (llamada del 2026-12-22) pidió «planes plantilla» a nivel de todo Sr. Tommy y el plan por iglesia aparte, enlazado, sin valores fijos en la UI:

- La tabla `billing_plan_template` guarda los tres planes: nombre, para quién es, moneda, precio mensual y anual, topes de personas, sedes, mensajes del asistente y recordatorios por WhatsApp, tope de dólares del asistente, precio del número propio, si es el recomendado, qué más incluye (en frases, para la landing) y las funciones de pago que `billing` comprueba (`included_features`, ouracademy/srtomy-api#216). Los niveles de acceso propios no son una de ellas: todos los planes los tienen, también Gratis (decisión del dueño del 2026-12-22). Es el único lugar de esos valores: los lee `PlanCatalog`, y de ahí los topes, `GET /organizations/{id}/billing` y el catálogo público `GET /public/plans` que lee la landing.
- `billing_subscription` (una fila por iglesia) apunta con `plan_template_id` a la plantilla de su plan. Toda iglesia tiene fila: la migración creó las que faltaban, en Gratis. La prueba de 15 días da los topes de Completo sin cambiar el enlace.
- Un precio o un tope cambia con una migración nueva que actualiza su fila (`update billing_plan_template set ... where code = 'BASIC'`), nunca desde la app. Reemplaza la historia 28 de ouracademy/srtomy-api#211 («cambiar precios, topes y cuotas por configuración, sin desplegar código»): un cambio pide migración y despliegue.

## Motivo

Un solo lugar para cada valor: el que pidió el dueño («si quiero cambiar el valor no voy a cambiarlo en dos lados»). El enlace por clave permite contar iglesias por plan (métricas, a largo plazo) y no copia valores a cada iglesia. Se descartó dejar la configuración y publicarla por el endpoint: la iglesia seguiría sin un enlace que contar.

## Consecuencias

- Un ajuste propio de una iglesia (un descuento, un extra) no existe hoy; si llega, va como columna sobre su fila de `billing_subscription`, sin copiar el plan ni romper el enlace.
- Asignar un plan pagado a una iglesia llega con el pago (ouracademy/srtomy-api#214). Fuera de la prueba, una iglesia en un plan pagado está en `ACTIVE`.
- El catálogo público responde aunque `release_plans_and_payments` esté apagado: son precios públicos y la landing los muestra siempre (el dueño pidió quitar los planes viejos de la landing). `GET /billing` y los topes siguen detrás de la bandera.
