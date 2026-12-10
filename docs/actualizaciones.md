# Aviso de actualizaciones

Ollin pregunta una vez al día si hay una versión más nueva y lo enseña en **Acerca de**. Es lo único para lo que la app usa la red.

## Por qué existe

Ollin se instala fuera de la tienda. Google Play avisa de una versión nueva y la instala sola; un APK descargado de una página no lo hace nadie. Sin esto, quien instaló Ollin en marzo sigue con el APK de marzo para siempre, incluidos los fallos que se hayan corregido desde entonces y que le afecten.

Por eso **nace encendido**. No es lo mismo que el aviso de compromisos: ese recuerda algo que ya sabías, y enterarse de que se corrigió un fallo no lo puede dar la memoria de nadie. Se apaga en `Ajustes → Actualizaciones`.

## Qué sale del teléfono

Una petición `GET` a un archivo estático. Nada más.

- **No lleva identificador**, ni de instalación ni de dispositivo.
- **No lleva la versión instalada.** La comparación ocurre en el teléfono, con el JSON ya descargado.
- **No lleva nada del libro**, evidentemente: ni un saldo, ni una cuenta, ni un movimiento.
- **No lleva el modelo del teléfono.** Sin un `User-Agent` propio, Android manda el suyo —`Dalvik/2.1.0 (Linux; U; Android 14; <modelo> Build/<id>)`—, que dice el modelo exacto, la versión de Android y la compilación. La petición manda `OllinFinanzas` y nada más ([`AGENTE`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/actualizaciones/ComprobadorActualizaciones.kt)), y una prueba lo exige.

Quien la recibe es el sitio: Cloudflare, que está delante del dominio propio, y GitHub Pages, que lo sirve detrás. Lo único que pueden deducir es que alguien, desde una dirección IP, pidió ese archivo con Ollin Finanzas: lo mismo que si se abriera la dirección en el navegador, con menos detalle. Ver [seguridad](seguridad.md#por-dónde-podría-entrar-alguien).

## Qué no hace

**No descarga ni instala nada.** Cuando hay versión nueva, la tarjeta de *Acerca de* enseña un botón que abre el sitio en el navegador; a partir de ahí decide la persona.

Una app que se actualiza sola necesita el permiso de instalar paquetes, y con él se convierte en un canal de entrega de software: cualquiera que comprometa el servidor de actualizaciones entrega código arbitrario a todos los teléfonos que lo consultan. Abrir un enlace no tiene ese alcance.

## Cómo funciona

Tres piezas, en `data/actualizaciones/`:

| Pieza | Qué hace |
|---|---|
| [`Version`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/actualizaciones/Version.kt) | Un semver comparable |
| [`ComprobadorActualizaciones`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/actualizaciones/ComprobadorActualizaciones.kt) | Decide si toca, descarga, interpreta y compara |
| [`AcercaDeVm`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/ui/screens/AcercaDePantalla.kt) | Junta lo guardado con lo que está pasando al pulsar el botón |

### Las versiones se comparan como números, no como texto

`"1.10.0" < "1.9.0"` es cierto en orden alfabético y falso en la realidad. Comparar como texto funciona hasta la décima versión menor y a partir de ahí deja a todo el mundo sin enterarse de nada, que es un fallo especialmente feo: se nota tarde y en teléfonos ajenos.

`Version.de()` acepta `1.2.3`, `v1.2.3` y `1.2.3-debug` como la misma versión. La `v` es como se escriben los tags y el `-debug` es el sufijo de la variante de depuración; tratarlos como texto distinto dejaría a la compilación de depuración creyéndose siempre desactualizada.

### Una vez al día

`compruebaSiToca()` mira cuánto ha pasado desde la última consulta. Se apoya en el reloj del teléfono, que se puede mover, y da igual: lo peor que consigue quien lo adelante es preguntar de más, y son 400 bytes.

Se compara el **valor absoluto** del tiempo transcurrido. Sin eso, atrasar la fecha del teléfono dejaría la comprobación congelada hasta que el reloj volviera a alcanzar la marca guardada, que puede ser dentro de años.

El botón *Buscar ahora* de *Acerca de* llama a `compruebaAhora()`, que no mira el reloj: quien lo pulsa quiere saberlo ahora, y hacerle esperar al día siguiente convierte un botón en un adorno.

### Un fallo no gasta el día

La marca de tiempo solo se guarda cuando la respuesta se entendió. Si no hubo red, se reintenta al siguiente arranque en vez de esperar otro día entero.

### Mover el interruptor olvida lo que se supo

En los dos sentidos, por razones distintas. Al **apagarlo**, porque si no quedaría en pantalla el aviso de una versión nueva que ya nadie va a volver a comprobar. Al **encenderlo**, porque se borra también la marca de tiempo: quien acaba de activarlo espera enterarse ahora, no cuando venza el día que corría desde una consulta de hace meses.

## El contrato: `version.json`

Lo publica el sitio en `https://carlosalbertoxw.com/ollin-finanzas/version.json` —la dirección de `github.io` redirige ahí— y lo genera [`genera-version.mjs`](../web/scripts/genera-version.mjs). Ver [el sitio](sitio.md).

```json
{
  "version": "1.0.0",
  "publicada": "2026-08-30",
  "apk": "https://github.com/carlosalbertoxw/ollin-finanzas/releases/download/v1.0.0/ollin-finanzas-1.0.0.apk",
  "sitio": "https://carlosalbertoxw.github.io/ollin-finanzas/",
  "tamanoBytes": 11534336,
  "sha256": "…",
  "notas": "Primera versión pública.",
  "release": "https://github.com/carlosalbertoxw/ollin-finanzas/releases/tag/v1.0.0"
}
```

| Campo | Obligatorio | Qué pasa si falta |
|---|---|---|
| `version` | Sí | El archivo entero se descarta |
| `apk` | Sí | Sin un `apk` válido el archivo se descarta. `sitio` no lo sustituye (ver abajo) |
| `notas` | No | La tarjeta enseña solo el número de versión |
| `sitio`, `publicada`, `tamanoBytes`, `sha256`, `release` | No | Solo los usa la página web |

**Los nombres de los campos no se renombran, se agregan.** Los lee `ComprobadorActualizaciones.lee()`, y cambiar uno rompe el aviso de todas las versiones que ya están instaladas, que por definición no se pueden actualizar para arreglarlo.

### Solo `https`, y solo hacia este repositorio

Un enlace en claro que llegara desde fuera acabaría abriendo el navegador en una descarga manipulable por cualquiera que esté en medio de la red. Pero `https` protege el viaje, no el destino: si `carlosalbertoxw.com` vence o le secuestran el DNS, Pages sigue redirigiendo ahí, y quien se quede con el dominio contestaría el `version.json` con una «versión nueva» y su propio APK. Android no lo instalaría encima por la firma distinta, pero quien desinstale para arreglarlo ya cayó, y el aviso sale de la propia app, que es en lo que más se confía.

Por eso [`DestinosPermitidos`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/actualizaciones/ComprobadorActualizaciones.kt) solo acepta:

| Campo | Destino |
|---|---|
| `apk` | `https://github.com/carlosalbertoxw/ollin-finanzas/releases/download/…` |
| Las redirecciones | `https://carlosalbertoxw.github.io/ollin-finanzas/…` o `https://carlosalbertoxw.com/ollin-finanzas/…` |

Se compara la dirección desarmada —esquema, host exacto, sin usuario ni puerto, sin consulta ni fragmento, ruta bajo el prefijo y hecha solo de letras, cifras, `.`, `_`, `-` y `/`— y no el texto: un `startsWith` dejaría pasar un `../../` o un `%2e%2e` que el navegador resuelve hacia otro repositorio de GitHub. Si `apk` no cabe, el archivo se descarta entero: `sitio` dejó de servir de respaldo porque vive en el dominio propio, que es justo lo que se quiere dejar fuera. Lo que guardó una versión anterior, que aceptaba cualquier `https` o el sitio, pasa por la misma regla antes de enseñarse. Es la misma regla que en Ollin Actividades.

**Mudar el sitio o las releases exige una versión nueva antes de la mudanza**, con el destino nuevo en la lista: las instalaciones que no la tengan dejarán de ver el aviso. La propiedad `ollin.urlActualizaciones` sigue cambiando a dónde se pregunta, pero no a dónde puede mandar la respuesta.

### Un salto, y solo hacia el sitio

La petición va con `instanceFollowRedirects = false`, pero no para rechazar las redirecciones: para seguirlas a mano y poder exigir que el destino siga siendo `https` y uno de los dos domicilios del sitio. `HttpURLConnection` ni siquiera sigue por su cuenta las que cambian de protocolo, y una que se quedara en `http` dejaría la respuesta viajando en claro.

Se sigue **un** salto. Hace falta porque la dirección va compilada dentro de cada APK y no se puede corregir en los que ya están instalados: poner un dominio propio delante de GitHub Pages deja el `.github.io` devolviendo un `301` para siempre, y sin seguirlo el aviso se apaga en todas las instalaciones a la vez. Más de un salto no aporta nada para eso y sí permite que una cadena de redirecciones dé vueltas sin fin.

La decisión vive en `siguienteSalto(codigo, destino)`, separada de la conexión para poder probarla sin levantar un servidor.

Y el manifiesto declara `usesCleartextTraffic="false"`, que prohíbe el texto en claro a nivel de plataforma por si todo lo anterior fallara.

## La descarga

`HttpURLConnection` del propio Android, sin OkHttp ni Retrofit: son megabytes y miles de métodos para una petición que ocurre una vez al día y devuelve un objeto de cinco campos.

Tiene un tope de 64 KB. El archivo real ronda los 400 bytes; el tope está porque es lo único que entra a la app desde la red, y sin límite un archivo enorme —o un servidor que nunca cierra la respuesta— agota la memoria del teléfono. Es el mismo razonamiento que con el `.xlsx`, ver [Excel](excel.md).

## Pruebas

[`ActualizacionesTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ActualizacionesTest.kt), en la JVM y sin red: la descarga entra por parámetro, así que todo lo que decide algo se prueba con un JSON escrito a mano. Cubre el orden de las versiones, el rechazo de enlaces en claro, qué redirecciones se siguen y cuáles no, la ventana de un día, el reloj movido hacia atrás y que un fallo no gaste el día.

Lo único sin cubrir es el `HttpURLConnection` en sí, que no toma ninguna decisión.
