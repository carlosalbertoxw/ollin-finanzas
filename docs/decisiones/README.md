# Decisiones

Cada archivo registra una decisión que da forma a la app: el contexto, lo que se eligió, lo que se descartó y lo que cuesta. El detalle vive en el resto de `docs/`; aquí queda el porqué en una página.

Una decisión no se borra. Si cambia, se escribe otra que la reemplaza, y la anterior pasa a «reemplazada por» la nueva.

| # | Decisión |
|---|---|
| 1 | [La base va cifrada y su llave no sale del teléfono](0001-base-cifrada.md) |
| 2 | [Sin servidor ni cuentas: una sola llamada a internet](0002-una-sola-llamada-a-internet.md) |
| 3 | [Cada dependencia se verifica por su huella](0003-dependencias-verificadas.md) |
| 4 | [Cada app en su propio repositorio](0004-una-app-por-repositorio.md) |
| 5 | [Las pruebas de interfaz avisan; las de migración bloquean](0005-pruebas-de-interfaz-avisan.md) |
| 6 | [Kotlin se queda en 2.4 mientras CodeQL no analice 2.5](0006-kotlin-2-4-por-codeql.md) |
| 7 | [La cobertura se mide sin umbral](0007-cobertura-sin-umbral.md) |

## Para agregar una

Un archivo `NNNN-titulo-corto.md`, con el siguiente número, y estas secciones: **Estado** (vigente desde cuándo y con qué commit), **Contexto**, **Decisión**, **Alternativas descartadas** y **Consecuencias**. Luego, su línea en esta tabla.
