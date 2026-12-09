# 0008. El SDK de servidor de PostHog para leer los feature flags

- **Estado**: Aceptada (2026-12-09). Ticket: ouracademy/srtomy-studio#44, parte de ouracademy/srtomy-studio#25. Investigación: la comentan el spike de este PR y el plan del Arquitecto en ese issue. Hecho con los criterios del skill `choose-dependency` del estudio. La herramienta y su forma de uso ya están decididas en el ADR 0003 del estudio (srtomy-studio, `docs/adr/0003-*`).

## Contexto

La API necesita preguntarle a PostHog por el valor de un flag, detrás de la interfaz `shared.flags.FeatureFlags` que ya existe, sin enviar datos de personas ni de iglesias.

## Opciones

- **Sin dependencia nueva**: llamar a `POST /flags` de PostHog con el `HttpClient` del JDK y leer el JSON. Es posible y son pocas líneas, pero habría que seguir nosotros los cambios del protocolo de PostHog (versión de la API, formato de la respuesta) y no ahorra riesgo: se descartó por ahora, no por imposible. Si el SDK da problemas, es la salida.
- **com.posthog:posthog-server 2.29.1** (MIT, publicado el 2026-12-02, organización PostHog, repositorio PostHog/posthog-android): el SDK oficial de JVM. El SDK tiene `personalApiKey` solo para la evaluación local; que la remota no la necesite se confirma en el PR de `PostHogFeatureFlags`. Trae `posthog` 7.2.4, Kotlin stdlib, Gson y OkHttp.
- **com.posthog:posthog-server-openfeature 0.1.3** (MIT, 2026-11-13): proveedor de OpenFeature encima del SDK. Fija `posthog-server` 2.24.2 (más viejo que el elegido) y agrega el SDK de OpenFeature 1.23.0.

## Decisión

Se usa `com.posthog:posthog-server` 2.29.1 directamente, con la versión en `pom.xml` (`posthog-server.version`), y no el proveedor de OpenFeature.

## Motivo

- Spike del proveedor: nuestra interfaz `FeatureFlags` ya es la costura que OpenFeature ofrece, así que el proveedor no agrega nada y sí agrega un SDK más, una versión 0.x y una versión vieja de `posthog-server` que hay que forzar.
- Licencia MIT, mantenimiento activo (versión del 2026-12-02) y una organización detrás.
- Encaja en el stack: una prueba de este PR (`PostHogSdkCompatibilityTests`) carga un contexto de Spring Boot 4.2.0 en Java 25 con el SDK, crea un cliente y lo cierra.
- Vulnerabilidades: no se pudo consultar OSV desde el entorno donde se hizo este PR (el proxy bloqueó `api.osv.dev`); el CI corre `osv-scanner` sobre este cambio y es lo que vale.
- Peso: `posthog` 7.2.4, `kotlin-stdlib` (y `-jdk7`, `-jdk8`), `gson`, `okhttp` y `okio`.

## Consecuencias

- Dependemos de PostHog y de Kotlin en tiempo de ejecución. Spring Boot gestiona las versiones de las transitivas y cambia tres: Kotlin 2.1.21 a 2.4.21, Gson 2.10.1 a 2.14.0 y OkHttp 4.12.1 a 4.12.0. Quedan además `okio-jvm` 3.11.0 y `okio` 3.6.0 a la vez, tal como las resuelve Maven.
- Quitarlo: borrar la dependencia y la propiedad de `pom.xml`, y la implementación que lo use; la interfaz `FeatureFlags` no cambia.
- El valor máximo de espera y la caché se fijan en el PR que escriba `PostHogFeatureFlags`, y se anotan en el ADR 0003 del estudio.
- Al subir de versión mayor el SDK, revisar la configuración de privacidad (sin eventos, sin perfiles de personas) y volver a correr `PostHogSdkCompatibilityTests`.
