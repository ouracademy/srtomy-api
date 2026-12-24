# 0015. La configuración de un nodo hereda del nodo de arriba

- **Estado**: Propuesta (2026-12-23), de la spec ouracademy/srtomy-api#248. La acepta el dueño al unir este ADR.

## Contexto

El dueño pidió que la alerta de oveja ausente se configure en cualquier nodo: «Todo esto debe ser configurable a nivel de nodo... no estamos hablando que es sede, o grupo, o lo que fuera», con un valor global y un valor por nodo, y aprobó que cada nodo herede del de arriba si no cambia nada. La API no tenía configuración heredada: cada nodo guarda sus datos propios (visibilidad, horario) sin mirar a su padre.

## Decisión

- La configuración de avisos de un nodo tiene campos opcionales (alerta activa, umbral en reuniones, mensaje sugerido). Un campo vacío hereda: se busca en el padre, hasta la iglesia, y si nadie lo fijó, en los valores de Sr. Tommy, que viven en la configuración de la API, en un solo lugar.
- Leer la configuración devuelve, por campo, el valor efectivo, el propio y de qué nodo viene. Cambiarla fija o vuelve a heredar cada campo, con `org.update` en ese nodo.
- Todo viene preconfigurado: un nodo nuevo ya tiene cada valor listo (heredado o de Sr. Tommy) y el líder solo cambia lo que quiera. El dueño: «todo eso debe venir preconfigurado».
- Vale igual para los cuatro tipos de nodo.

## Motivo

Configurar una vez en la iglesia y ajustar solo donde hace falta (un grupo de jóvenes con menos días), como pidió el dueño. Guardar solo lo propio, y no copiar valores a cada nodo, hace que un cambio en la iglesia llegue a todos los que no lo cambiaron. Decir de dónde viene cada valor evita que un nodo «se porte raro» sin explicación.

## Consecuencias

- La herencia se calcula al leer; un árbol hondo hace unas lecturas más, que el tamaño de una iglesia permite.
- Otra configuración por nodo que llegue después puede usar el mismo patrón.
