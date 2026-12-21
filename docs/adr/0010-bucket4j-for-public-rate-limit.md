# 0010. Bucket4j para el límite por IP de los endpoints públicos

- **Estado**: Aceptada (2026-12-20). Ticket: ouracademy/srtomy-api#220. Investigación: comentada en ese issue. Hecho con los criterios del skill `choose-dependency` del estudio.

## Contexto

La API necesita limitar cuántas veces por minuto llama una IP a los endpoints públicos que escriben, con una cuenta compartida entre las instancias de Cloud Run.

## Opciones

- **Sin dependencia nueva**: un contador por minuto en Postgres con `JdbcTemplate`. Funciona, pero el algoritmo lo mantenemos nosotros y una ventana fija deja pasar el doble del límite entre dos minutos seguidos.
- **Cloud Armor** (GCP, no es una dependencia): es la opción de GCP que limita por IP. Pide un balanceador externo delante de Cloud Run y cerrar la URL directa, con un costo mensual fijo frente al tope de la carta del estudio.
- **Bucket4j** (`com.bucket4j:bucket4j_jdk17-postgresql`, Apache-2.0): usa el Postgres que ya tenemos.
- **Redisson** (Apache-2.0): pide un Redis.
- **Resilience4j** (Apache-2.0): su limitador cuenta en memoria, por instancia.

## Decisión

Se usa Bucket4j sobre Postgres, con la versión en `pom.xml` (`bucket4j.version`). La clave (IP o bloque `/64`), qué endpoints se limitan y la respuesta 429 siguen en nuestro filtro.

## Motivo

- El dueño del producto prefiere una librería madura a un limitador hecho a mano.
- No agrega infraestructura ni costo mensual.

## Consecuencias

- Dependemos de Bucket4j (`core` y `postgresql`). Quitarlo: borrar la dependencia de `pom.xml` y reescribir `PublicRateLimiter`.
- Cada llamada limitada, aceptada o no, usa una conexión a la base. Si hay abuso real, revisar Cloud Armor.
- La tabla `public_rate_limit` tiene las columnas que Bucket4j espera; al subir de versión mayor, revisar ese esquema.
