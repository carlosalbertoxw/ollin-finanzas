# 1. La base va cifrada y su llave no sale del teléfono

**Estado:** vigente desde el 2026-08-09 (`3d9d3cb`).

## Contexto

El libro de movimientos vive solo en el teléfono, sin servidor. Quien copie el archivo de la base —por USB, desde un respaldo, con el teléfono desbloqueado un momento— no debería poder leerlo.

## Decisión

La base es SQLCipher (AES-256). Su frase se genera una sola vez al azar y se guarda envuelta con una llave AES del Keystore de Android, de donde no se puede extraer. La base, la llave envuelta y las preferencias quedan fuera del respaldo de Android y del traspaso a otro teléfono ([`data_extraction_rules.xml`](../../app/src/main/res/xml/data_extraction_rules.xml)).

## Alternativas descartadas

- **Base sin cifrar, confiando en el cifrado del teléfono.** No protege una copia del archivo hecha con el teléfono desbloqueado.
- **Dejar que Android respalde la base.** Llegaría ilegible a otro teléfono, porque la llave del Keystore no viaja.

## Consecuencias

El único respaldo es la exportación a `.xlsx`, que sale sin cifrar y que la app recuerda hacer. Perder el teléfono sin haber exportado es perder los datos. Detalle en [seguridad](../seguridad.md#cifrado-de-la-base).
