# 5. Las pruebas de interfaz avisan; las de migración bloquean

**Estado:** vigente desde el 2026-08-31 (`32a1bb9`). Desde el 2026-12-09 también corren en los PR que tocan la app.

## Contexto

Levantar un emulador cuesta unos diez minutos, y las pruebas de interfaz dependen de animaciones, diálogos y relojes: pueden fallar al azar. Si además bloquearan, acabarían enseñando a ignorar el aspa roja.

## Decisión

[`pruebas-instrumentadas.yml`](../../.github/workflows/pruebas-instrumentadas.yml) corre en los PR que tocan la app, los lunes y a mano, sin ser un check obligatorio. Las de migración sí bloquean: corren solas antes de cada publicación, porque una migración equivocada deja la app sin abrir y no se arregla desde fuera.

## Alternativas descartadas

- **Hacerlas obligatorias.** Un fallo al azar detendría cada fusión.
- **Correrlas solo los lunes.** Una prueba rota entraba a `main` sin que nadie se enterara hasta la semana siguiente.

## Consecuencias

Una prueba de interfaz en rojo no impide fusionar ni publicar: hay que mirarla. Detalle en [publicación](../publicacion.md).
