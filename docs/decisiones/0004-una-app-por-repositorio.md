# 4. Cada app en su propio repositorio

**Estado:** vigente, registrada el 2026-12-09.

## Contexto

Ollin Finanzas y Ollin Actividades comparten mucho: el candado, el cifrado, la búsqueda de actualizaciones, la lectura y escritura de Excel y los flujos de CI.

## Decisión

Cada app se mantiene independiente, con su propio repositorio, código, versiones, publicación y sitio. Lo que aplica a las dos se cambia en las dos.

## Alternativas descartadas

- **Un repositorio común** con un módulo compartido y flujos reutilizables.
- **Un monorepo** con las dos apps.

Las dos atarían el código, las versiones o las publicaciones de una app a las de la otra.

## Consecuencias

Un arreglo de lo común se hace dos veces, y hay que cuidar que no se quede en una sola.
