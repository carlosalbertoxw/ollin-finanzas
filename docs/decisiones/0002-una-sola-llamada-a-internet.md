# 2. Sin servidor ni cuentas: una sola llamada a internet

**Estado:** vigente desde el 2026-08-31 (`32a1bb9`).

## Contexto

La app promete que lo que se captura no sale del teléfono. Pero quien la instala desde GitHub no se entera de una versión nueva si la app no pregunta.

## Decisión

No hay cuentas, servidor, analítica ni publicidad. La única petición es un `GET` diario a `version.json` en el sitio del proyecto: sin identificador ni datos, con un `User-Agent` propio, solo por HTTPS y solo a destinos permitidos. Se apaga en Ajustes y nunca instala nada por su cuenta.

## Alternativas descartadas

- **Un servicio de reportes de fallos o de analítica.** Sacaría datos del teléfono, contra lo que promete la app.
- **Depender solo de Google Play.** No avisaría a quien instaló el APK desde GitHub.

## Consecuencias

Los fallos en producción solo se ven en Android vitals de Play Console o cuando alguien los reporta. Los campos de `version.json` son un contrato con las instalaciones que ya existen: se agregan, no se renombran. Detalle en [actualizaciones](../actualizaciones.md).
