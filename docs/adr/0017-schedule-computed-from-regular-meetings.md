# 0017. El horario se calcula de las reuniones regulares, no se guarda

- **Estado**: Aceptada (2026-12-25). Parte de la spec ouracademy/srtomy-ui#309; implementada en ouracademy/srtomy-api#268.

## Contexto

Cada nodo tiene un campo de texto libre, `schedule`, que alguien escribe a mano y que no sabe nada de los eventos: se queda viejo cuando cambia la hora de un culto. Las reuniones ya se registran como eventos que se repiten.

## Decisión

El dueño del producto lo decidió en la llamada del 2026-12-23:

- **El horario no es un campo aparte.** Cada reunión de una iglesia, sede, grupo o ministerio es su propio evento que se repite, marcado como reunión regular.
- **La API arma el horario al leer**, con las reuniones que no han terminado; no se guarda ningún resultado y la UI muestra lo que la API responde.

## Motivo

Un solo dato que mantener: al mover o terminar la reunión, el horario cambia solo. Guardar el texto armado obligaría a rehacerlo en cada edición, borrado y cada vez que una serie termina por fecha, sin que nadie haga nada.

## Consecuencias

- Marcar una reunión la publica: su nombre y su hora salen en la página pública del nodo aunque el evento sea restringido; el enlace solo si cualquiera con el enlace puede abrirlo.
- Si desde una fecha se cambia la hora de una reunión, hasta esa fecha salen la anterior y la nueva: las dos series tienen fechas por venir.
- El texto `organization.schedule` queda guardado y sin usar detrás de `release_meeting_schedule`; salir del contrato es ouracademy/srtomy-api#262.
