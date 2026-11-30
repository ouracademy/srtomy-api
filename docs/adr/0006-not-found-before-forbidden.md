# 0006. Lo que no existe responde 404; lo ajeno, 403

- **Estado:** Aceptada (decidida por el dueño del producto, 30 nov 2026).
- **Antes:** escenario US2.5 de la spec 003 (ouracademy/srtomy-api#117).

## Contexto

La spec 003 pedía que, ante un recurso que no existe, la respuesta no revelara si existe a quien no tiene acceso («403 o 404 de forma consistente»). El API hace otra cosa: un evento que no existe responde 404 antes de revisar permisos (`EventControllerTests.anEventThatDoesNotExistIsNotFoundBeforeAnyPermissionCheck`), y uno que existe pero es de otra iglesia responde 403. Así se puede distinguir si un id existe.

## Decisión

Se mantiene así: 404 para lo que no existe y 403 para lo que existe sin permiso.

## Motivo

El dueño del producto lo dio por bueno. Esconder la existencia sirve cuando los ids se pueden adivinar o recorrer, y aquí no: son UUIDv7 (`shared/domain/IdGenerator`), con al menos 62 bits aleatorios. Distinguir los dos casos además le dice a la UI si el enlace está roto o si falta pedir acceso.

## Consecuencias

- Quien tiene un id puede saber si existe, aunque no vea nada de él.
- Los datos siguen protegidos: sin permiso, la respuesta es 403 y no trae nada.
- Si algún día un id se vuelve adivinable (números correlativos, un slug elegido por el usuario), hay que revisar esta decisión para ese recurso.
