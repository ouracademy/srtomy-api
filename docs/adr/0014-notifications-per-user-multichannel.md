# 0014. Los avisos son por usuario y multicanal; la campana es el primer canal

- **Estado**: Propuesta (2026-12-23), de la spec ouracademy/srtomy-api#248. La acepta el dueño al unir este ADR.

## Contexto

El dueño pidió avisar a los líderes de lo importante, empezando por la oveja ausente: «Sí o sí, primero necesitamos las notificaciones» y «Debe estar la arquitectura como para que soporte eso multicanal... WhatsApp, app, email», con Correo y WhatsApp visibles pero «próximamente» por su costo. La API solo tenía el envío de correos y el outbox de WhatsApp; la campana del portal solo listaba inscripciones, con lo «visto» guardado en el navegador. No había forma de decir a quién le toca un aviso, y la API no tiene eventos de dominio.

## Decisión

- El módulo `notification` guarda un aviso por destinatario (usuario, tipo, nodo, de qué trata, datos mínimos, creado y leído). El texto se arma al leer, en español, desde el tipo y los datos: la UI no tiene textos de avisos.
- Un catálogo de tipos en el código: cada tipo dice qué permiso debe tener el destinatario y cómo se eligen los destinatarios. Un catálogo de canales con su estado: App disponible; Correo y WhatsApp «próximamente», que nunca se llaman. Cada canal entrega por su lado: App guarda la fila; Correo usará el envío de correos y WhatsApp el outbox con una plantilla de Meta.
- Los demás módulos crean avisos llamando al handler público del módulo dentro de su transacción, como ya hacen con el correo. No se agregan eventos de dominio.
- Destinatarios por permiso: quien tiene el permiso del tipo en el nodo del aviso, por un cargo ahí o como Propietario; si nadie, en el nodo de arriba, hasta la iglesia; solo el primer nivel con alguien. Nunca la persona de la que trata el aviso.
- Cada usuario elige por qué canales recibe sus avisos, en su perfil; los valores por defecto viven en el catálogo. El nodo no elige canales.

## Motivo

Un aviso por fila y un canal por clase dejan encender Correo o WhatsApp cambiando su estado, sin tocar a quien crea avisos, que es lo que pidió el dueño. Armar el texto al leer evita copias viejas de un nombre y cumple «nada de valores fijos en la UI». El primer nivel con alguien evita que el pastor reciba cada aviso de toda la iglesia, que hereda por su cargo. Se descartaron los eventos de dominio de Spring: serían el único caso en la API y el handler público ya es el camino entre módulos (`docs/code-style.md`).

## Consecuencias

- Encender Correo pide su texto de correo por tipo; WhatsApp pide una plantilla aprobada por iglesia y contar en la cuota de recordatorios (ouracademy/srtomy-api#219).
- La campana pide el contador cada cierto tiempo; si hiciera falta tiempo real, es otro ADR.
- Los avisos se guardan 90 días.
