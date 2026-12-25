# Glosario

Los términos del dominio de Sr. Tommy tal como los usa este repo, con el nombre que tienen en el código cuando es otro. El mismo glosario, visto desde la pantalla, está en srtomy-ui.

## En el código

- **Party**: lo que tienen en común una persona (`Person`) y una organización (`Organization`): nombre, descripción, teléfono y dirección.
- **Accountability**: una relación entre dos parties, de un hijo con su padre, con un tipo (`AccountabilityType`). Con ella se guarda que una sede es parte de su iglesia (`IS_PART_OF`), el estado de una persona en un nodo (`VISITOR`, `MEMBERSHIP_IN_PROGRESS`, `MEMBER`) y sus cargos.
- **Mega evento** y **sub-evento**: un evento con un programa de sub-eventos dentro (un congreso con sus cursos o salas). La inscripción es la del mega evento.
- **Outbox**: la cola donde se guarda, en la misma transacción, lo que hay que enviar fuera (un correo, un WhatsApp); ver `docs/code-style.md`.

## La iglesia y sus lugares

- **Iglesia**: la raíz del árbol (`CHURCH`). Nace con el alta de iglesia, junto con su primera sede y sus cargos.
- **Sede** (`LOCATION`): cuelga de la iglesia.
- **Grupo** (`GROUP`) y **ministerio** (`MINISTRY`): cuelgan de la iglesia o de una sede.
- **Nodo**: cualquiera de los cuatro (iglesia, sede, grupo o ministerio). Forman un árbol (`parentId`), y lo que vale en un nodo vale en todo lo que cuelga de él.
- **Directorio**: la información básica y el equipo de cada nodo de la iglesia. Siempre visible para la iglesia.
- **Visibilidad** (`memberVisibility`): quién ve la lista de personas de un nodo (cualquiera con el enlace, toda la iglesia, solo los miembros, solo líderes).

## Personas

- **Persona**: alguien registrado en la iglesia. Hay una sola por iglesia; lo que cambia es en qué nodos está y con qué estado. Se dice «Personas», no «Miembros».
- **Estado** (`memberState`): cuánto participa la persona en un nodo: **Visitante** (`VISITOR`), **Asistente** (`MEMBERSHIP_IN_PROGRESS`, membresía en proceso) o **Miembro** (`MEMBER`). Quien tiene un cargo es miembro.
- **Usuario** o **cuenta**: quien entra con Auth0. Se vincula a una persona de la iglesia; una persona puede no tener cuenta («sin cuenta»).
- **Eliminar una persona**: es un _soft delete_; sus membresías y cargos se cierran y quedan como historial, y se puede reactivar.

## Accesos

- **Cargo**: un puesto en la iglesia (Pastor, Diácono, Tesorera…). Da una lista de permisos en el nodo donde se tiene y en lo que cuelga de él. Liderar es tener un cargo: no hay marca de líder. El **equipo** de un nodo es quien tiene un cargo en él. Borrar un cargo cierra sus asignaciones: dejan de dar acceso y quedan como historial.
- **Permiso**: una acción que se puede hacer (`members.write`, `events.read`…). Forman el catálogo de permisos de la API.
- **Rol**: un grupo de permisos. Los permisos de un cargo son la unión de sus roles y sus permisos sueltos. En la pantalla y en las pruebas se le dice **nivel** de acceso (Administrador, Líder…, o un **nivel propio** de la iglesia). No es el cargo: el cargo es el puesto de la persona y el nivel, lo que ese puesto deja hacer. Un cargo sin permisos es una **etiqueta**.
- **Propietario**: un acceso a la iglesia que no viene de un cargo: se agrega aparte, por correo, y solo en la iglesia.
- **Invitación**: un correo con un enlace para que alguien entre a la iglesia; se acepta iniciando sesión con ese mismo correo.

## Eventos

- **Evento**: algo que pasa en un nodo, en una fecha. Puede ser de una **serie** (se repite) y cada repetición es una **ocurrencia**.
- **Reunión regular** (`regularMeeting`): una serie que no es un curso, marcada como reunión de su nodo. El **horario** de un nodo se arma con las que no han terminado (ADR 0017).
- **Curso**: un evento marcado como curso (`isACourse`). No se puede pasar de evento a curso ni al revés.
- **Compartir**: dar a ver o editar un evento a personas por correo (Lector o Editor), a la iglesia o a cualquiera con el enlace.
- **Inscripción**: anotarse en un evento, con cupos y precio, o con **tickets** si hay más de un tipo. Es aparte del compartir y de la asistencia; se puede cancelar sin cuenta.
- **Asistencia**: quién vino a un evento: la lista de personas con su estado, más un contador de **invitados** que no dieron su nombre. Se toma también con el QR del evento o leyendo el del ticket.
- **Mi espacio** (`/me/*`): lo propio de cada usuario: sus eventos, sus grupos, lo compartido con él y sus invitaciones.

## Avisos

- **Aviso** (`Notification`): algo importante que se le cuenta a un usuario, como que una oveja no viene o que aceptaron su invitación. Es de un solo destinatario y se marca como leído.
- **Campana**: donde el portal muestra los avisos del usuario, con el contador de no leídos.
- **Canal**: por dónde llega un aviso: App (la campana), Correo o WhatsApp. Un canal está disponible o «próximamente».
- **Alerta de oveja ausente** (`ABSENCE`): el aviso de que un Miembro o Asistente de un nodo faltó a las últimas reuniones del nodo con asistencia tomada, tantas como el umbral (3 por defecto). Llega una vez por **racha** de ausencia, con un **mensaje sugerido** para escribirle.
- **Seguimiento** (`members.follow_up`): el acceso del cargo de recibir las alertas de ausencia y de visitantes de un nodo.
- **Configuración heredada**: lo que un nodo no fija lo toma del nodo de arriba, hasta la iglesia, y de ahí de los valores de Sr. Tommy.
- **Anfitrión** (`visitors.host`): quien recibe a un visitante nuevo para darle la bienvenida; el acceso propio del cargo de serlo, «Ser anfitrión de visitantes», aparte del de seguimiento.
- **Seguimiento de bienvenida**: los días (7 por defecto) en que el anfitrión acompaña a un visitante nuevo, desde su primera visita hasta que se cierra.
