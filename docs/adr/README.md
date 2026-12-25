# Decisiones de arquitectura y producto (ADR)

Cada archivo guarda algo que el dueño del producto **decidió no hacer** (o hacer de cierta forma), con su contexto y su motivo, para que nadie lo vuelva a proponer sin saber por qué se descartó. Lo pendiente vive en [`../tech-debt-and-future-work.md`](../tech-debt-and-future-work.md).

Formato: `NNNN-titulo-corto.md` con Estado, Contexto, Decisión, Motivo y Consecuencias. Los números no se reutilizan. Si una decisión cambia, se agrega un ADR nuevo que reemplaza al anterior y el viejo pasa a «Reemplazada por NNNN».

| #    | Decisión                                                                       |
| ---- | ------------------------------------------------------------------------------ |
| 0001 | [Sin zona horaria por organización](0001-no-organization-timezone.md)          |
| 0002 | [No mover todo un mega evento con sus sub-eventos](0002-no-move-whole-mega-event.md) |
| 0003 | [No repetir mega eventos](0003-no-repeating-mega-events.md)                    |
| 0004 | [Dejamos spec-kit y addy por el stack de Matt Pocock](0004-matt-pocock-skills.md) |
| 0005 | [Pedir otro enlace de WhatsApp no invalida el anterior](0005-whatsapp-setup-link-not-invalidated.md) |
| 0006 | [Lo que no existe responde 404; lo ajeno, 403](0006-not-found-before-forbidden.md) |
| 0007 | [Lint de las migraciones nuevas con eslint-plugin-postgresql](0007-eslint-plugin-postgresql-for-migrations.md) |
| 0008 | [El SDK de servidor de PostHog para leer los feature flags](0008-posthog-server-sdk-for-feature-flags.md) |
| 0009 | [El módulo `billing` decide el plan y los topes; los demás le preguntan](0009-billing-module-decides-plan-limits.md) |
| 0010 | [Bucket4j para el límite por IP de los endpoints públicos](0010-bucket4j-for-public-rate-limit.md) |
| 0011 | [Versiones por fecha para las migraciones nuevas](0011-timestamp-versions-for-migrations.md) |
| 0012 | [La cuota del asistente se reserva por mensaje, en una sola sentencia](0012-ai-quota-reserved-per-message.md) |
| 0013 | [Los planes son plantillas en la base de datos, y cada iglesia está enlazada a la suya](0013-plan-templates-in-the-database.md) |
| 0014 | [Los avisos son por usuario y multicanal; la campana es el primer canal](0014-notifications-per-user-multichannel.md) |
| 0015 | [La configuración de un nodo hereda del nodo de arriba](0015-node-settings-inherit-from-above.md) |
| 0016 | [Una iglesia con una sola sede es esa sede; lo dice la API](0016-a-church-with-one-location-is-that-location.md) |
| 0017 | [El horario se calcula de las reuniones regulares, no se guarda](0017-schedule-computed-from-regular-meetings.md) |
