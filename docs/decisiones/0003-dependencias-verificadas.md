# 3. Cada dependencia se verifica por su huella

**Estado:** vigente desde el 2026-10-09 (`06c5ecd`).

## Contexto

El APK se firma con la llave oficial y lee los datos ya descifrados. Una biblioteca sustituida en el camino tendría acceso a todo.

## Decisión

Gradle comprueba el SHA-256 de cada artefacto contra [`verification-metadata.xml`](../../gradle/verification-metadata.xml), y las acciones de GitHub van fijadas por SHA. Las huellas nuevas las genera [`scripts/actualiza-huellas.sh`](../../scripts/actualiza-huellas.sh), y quien lo corre revisa el diff. Los parches y las menores de Dependabot se fusionan solos en cuanto el CI queda en verde.

## Alternativas descartadas

- **Fijar solo las versiones en el catálogo.** Dice qué se pide, no que lo que llegó es lo que se revisó.
- **Que el CI regenere las huellas de los PR de Dependabot.** Aceptaría sin que nadie lo vea lo que se haya descargado.

## Consecuencias

Un PR de Gradle no pasa el CI hasta que alguien corre el script y empuja las huellas. Detalle en [desarrollo](../desarrollo.md#dependencias-verificadas).
