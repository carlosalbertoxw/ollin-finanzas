# 7. La cobertura se mide sin umbral

**Estado:** vigente desde el 2026-10-12 (`e257297`).

## Contexto

Kover mide qué líneas recorren las pruebas unitarias. El total incluye las pantallas de Compose, que se prueban en la suite de interfaz y que Kover no mide.

## Decisión

El CI genera el informe de cobertura en cada corrida y lo guarda como artefacto, pero no exige un mínimo. Sirve para ver qué quedó sin probar —sobre todo en `data/excel/` y en las reglas de `data/seguridad/`—, no para perseguir un porcentaje.

## Alternativas descartadas

- **Un mínimo sobre el total.** Pondría el CI en rojo solo por agregar una pantalla, que nunca tendrá pruebas unitarias.

## Consecuencias

Que la cobertura baje no rompe nada: hay que mirar el informe. Detalle en [desarrollo](../desarrollo.md).
