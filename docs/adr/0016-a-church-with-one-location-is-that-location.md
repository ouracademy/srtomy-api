# 0016. Una iglesia con una sola sede es esa sede; lo dice la API

- **Estado**: Aceptada (2026-12-23). Parte de la spec ouracademy/srtomy-ui#308.

## Contexto

Casi todas las iglesias tienen una sola sede, pero el portal las trata como dos lugares: el selector lista la iglesia y la sede como filas aparte, y algunas cosas solo se alcanzan desde la iglesia (el plan, los propietarios, borrar a una persona de toda la iglesia). Toda iglesia tiene al menos una sede: `CreateChurchCommandHandlerImpl` crea la iglesia y su primera sede en la misma transacción, y `Organization.isDeletable()` solo deja borrar grupos y ministerios.

## Decisión

El dueño del producto lo decidió en llamadas del 2026-12-22 y del 2026-12-23 («Sí, creo que está bien», a las dos respuestas de abajo):

- **La API dice si una iglesia tiene una sola sede**, contando las sedes al leer, sin guardar ningún estado; el portal muestra lo que la API responde y no cuenta por su cuenta (un usuario puede ver solo una de dos sedes).
- **Con una sola sede, la iglesia y la sede son un solo lugar** en el portal: el selector dice «Iglesia › lugar» y no hay vista general de la iglesia. Con dos o más sedes, todo funciona como antes.
- **Lo que cuelga directamente de la iglesia** (personas, eventos) **se muestra dentro de la sede única.** Solo cambia la vista: en los datos no se mueve nada y el árbol de nodos sigue igual. Si se agrega una segunda sede, eso vuelve a verse arriba, en la iglesia.
- **El nombre de la iglesia se cambia desde los datos de la sede única**, con un campo «Nombre de la iglesia» que solo se ve mientras haya una sola sede.
- Borrar a una persona desde la sede única la borra de toda la iglesia.

## Motivo

Para el pastor de una iglesia con una sede, la iglesia y la sede son lo mismo, y verlas como dos lugares confunde. Cambiar solo la vista, sin mover datos, mantiene el árbol recursivo de nodos igual para todos los tamaños de iglesia y hace que abrir una segunda sede no exija migrar nada. Que la API sea la única que decide evita que la UI cuente sedes con datos parciales.

## Consecuencias

- Las listas de la sede única (personas, eventos) incluyen lo que cuelga directamente del nodo iglesia; lo nuevo se crea en la sede.
- El campo «Nombre de la iglesia» escribe en el nodo iglesia y pide `org.update` sobre él; quien no lo tiene no lo ve.
- Todo va detrás de la bandera `release_single_location`, apagada hasta que el dueño la prenda.
