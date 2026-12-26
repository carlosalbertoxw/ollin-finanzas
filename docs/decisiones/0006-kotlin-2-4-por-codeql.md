# 6. Kotlin se queda en 2.4 mientras CodeQL no analice 2.5

**Estado:** vigente desde el 2026-12-09 (`8aa257c`).

## Contexto

El análisis de Kotlin de CodeQL (bundle 2.27.6, el más reciente a esa fecha) solo acepta versiones anteriores a 2.4.30. Con Kotlin 2.5.0 el job «Analizar Kotlin» no compila, y es un check obligatorio de `main`.

## Decisión

Kotlin se queda en 2.4.21. El PR de Dependabot que sube a 2.5 se deja abierto como recordatorio, y se fusiona cuando una versión nueva de `github/codeql-action` lo analice.

## Alternativas descartadas

- **Subir y quitar el análisis de Kotlin.** Perder el análisis de seguridad del código de la app por una versión del compilador no compensa.
- **Subir y dejar el check en rojo.** Bloquearía todas las fusiones.

## Consecuencias

El resto del grupo de Kotlin (KSP, kotlinx-serialization) sí se actualiza. El comentario en [`libs.versions.toml`](../../gradle/libs.versions.toml) explica por qué Kotlin no sube.

Revisado el 2026-12-21: el bundle 2.27.7, el que trae `codeql-action` v4.39.7, sigue sin aceptar 2.5.0. La rama principal de CodeQL ya lo agrega a las versiones que analiza (`java/kotlin-extractor/versions.bzl`), así que debería llegar con el próximo bundle.

Revisado el 2026-12-25: sin cambios. `codeql-action` v4.39.7 y el bundle 2.27.7 siguen siendo los más recientes.

## Mientras tanto: el PR no se toca

El PR en espera es el [#67](https://github.com/carlosalbertoxw/ollin-finanzas/pull/67), que sube `org.jetbrains.kotlin.plugin.compose` de 2.4.21 a 2.5.0. Está en rojo a propósito: **no hay que intentar arreglarlo, fusionarlo ni cerrarlo.**

El error que muestra hoy engaña. Los jobs «App Android» y «Analizar Kotlin» fallan con `Dependency verification failed`, como cualquier PR de Gradle sin sus huellas, y parece que basta con correr `scripts/actualiza-huellas.sh`. No basta: con las huellas puestas, «Analizar Kotlin» seguiría fallando porque CodeQL no acepta Kotlin 2.5.

Se retoma cuando se cumplan las dos condiciones:

1. Hay una versión de [`codeql-action`](https://github.com/github/codeql-action/releases) con un bundle posterior al 2.27.7 cuyas notas digan que analiza Kotlin 2.5.
2. Los flujos de este repositorio ya usan esa versión.

Entonces sí: se regeneran las huellas en la rama del PR, como explica [desarrollo](../desarrollo.md#dependencias-verificadas), y se fusiona con el CI en verde. Conviene hacerlo a la vez en las dos apps.
