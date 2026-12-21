# Historial de cambios

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y versionado según [SemVer](https://semver.org/lang/es/).

**Este archivo manda.** No es un resumen escrito después: es de donde salen las tres cosas que definen una publicación.

1. [`app/build.gradle.kts`](app/build.gradle.kts) lee de aquí el `versionName` y deriva el `versionCode`. No hay ningún número de versión escrito a mano en el build.
2. El flujo de [publicación](.github/workflows/publicacion.yml) toma la sección de la versión etiquetada y la usa como cuerpo de la release de GitHub.
3. El [sitio](docs/sitio.md) publica el `version.json` que consulta la app para avisar de una actualización.

Por eso un tag `v1.2.0` sin su `## [1.2.0]` aquí arriba **falla antes de compilar nada**. Es a propósito: una versión sin notas es una versión que nadie sabe si le conviene instalar.

Lo que todavía no se publica se va acumulando bajo `## [Sin publicar]`; al etiquetar, esa sección se renombra con el número y la fecha.

Los enlaces van con dirección completa: el mismo texto se lee en GitHub, en el sitio y en el cuerpo de la release, y una ruta relativa solo funcionaría en uno de los tres.

## [Sin publicar]

### Seguridad

- **Las herramientas de compilación ya no arrastran una guava con una vulnerabilidad conocida.** El plugin de Android traía la 33.7.1, Lint la 33.4.0 y el procesador de Room la 33.2.1, las tres afectadas por [GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94); ahora el build exige la 33.7.2. No viajaba en el APK, pero corría en la máquina que firma las releases.
- **La base cifrada pasa a SQLCipher 4.22.0, con SQLite 3.55.0.** Sus autores piden actualizar, sobre todo a quien abre bases o SQL que no controla: esa versión de SQLite trae muchas correcciones importantes. Sigue siendo SQLCipher 4, así que la base no cambia de formato y no hay nada que migrar.

### Cambiado

- Bibliotecas y herramientas al día, iguales en las dos apps: AndroidX Core 1.20.0, Fragment 1.9.2, KSP 2.3.16, Gradle 9.9.4, Spotless 8.12.0, el plugin del SBOM de CycloneDX 3.6.1 y Vite 8.4.4. Kotlin sigue en 2.4.21: CodeQL todavía no analiza Kotlin 2.5.

### Corregido

- **La fusión automática de Dependabot ya arranca.** El flujo que activa el auto-merge en los parches y las menores usaba `pull_request_target`, que GitHub ya no deja arrancar en un repositorio público: salía en rojo en cada PR y nunca llegó a fusionar nada. Ahora usa `pull_request`.

## [1.4.0] - 2026-12-10

Tus propios tipos de cuenta, las reglas de categoría a la vista y la categoría que se pone sola al capturar, un respaldo que lleva toda tu configuración, y cifras y fechas que se leen completas.

### Añadido

- **Ollin Finanzas se puede compilar para Google Play.** La copia de Play no busca versiones nuevas —ahí avisa y actualiza la tienda— y ni siquiera tiene permiso de internet. La del sitio no cambia. Ver [Google Play](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/docs/publicacion.md#google-play).
- **Tus propios tipos de cuenta.** Las cuentas se agrupan como quieras —"Tarjetas", "Afore", "Cuentas de la empresa"— y cada tipo elige con cuál de los seis de fábrica se comporta, que es lo que decide si su saldo cuenta como liquidez, deuda o patrimonio. Se crean desde Cuentas, y tocando el nombre de un tipo se renombra, se le cambia el comportamiento o se borra si ya no tiene cuentas. Los seis de siempre se pueden renombrar como cualquier otro. El `.xlsx` lleva el tipo de cada cuenta y lo devuelve al importar, y el Balance se agrupa con tus nombres. Ver [tipos de cuenta](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/docs/modelo-de-datos.md#tipo_cuenta).
- **Reglas de categoría a la vista.** Lo que la app aprendía de tus capturas —qué descripción va en qué categoría— vivía por dentro, sin forma de verlo ni de corregir una regla aprendida mal. Ahora está en **Ajustes → Reglas de categoría** (también desde Categorías): se buscan, se corrigen, se borran y se escriben nuevas, para las dos direcciones o solo para entradas o salidas.
- **El respaldo lleva toda tu configuración.** El `.xlsx` trae siempre tres pestañas más: **Tipos de cuenta**, **Reglas** y **Configuracion** —tema, aviso de compromisos, respaldo y exportación—, y al importarlo vuelven: lo que ya tenías con el mismo nombre se actualiza y lo que falta se agrega, sin borrar nada. El candado y el PIN nunca viajan: el libro sale sin cifrar. Ver [la hoja Configuracion](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/docs/excel.md#la-hoja-configuracion).
- **La captura elige la categoría por ti.** Al escribir una descripción que tiene regla, la categoría se pone sola y la pantalla lo dice. Si eliges otra, ninguna regla la vuelve a cambiar.

### Cambiado

- Bibliotecas y herramientas al día, iguales en las dos apps: AGP 9.5.3, KSP 2.3.15, kotlinx-serialization 1.13.0, Compose BOM 2026.12.00, lifecycle 2.11.1, activity-compose 1.13.0, biometric 1.4.0, DataStore 1.3.0, SQLCipher 4.21.0 —con SQLite 3.54.1—, Robolectric 4.18.1, Gradle 9.8.2, Spotless 8.10.4, Vite 8.4.1 y las acciones de GitHub en sus últimas versiones. Kotlin se queda en 2.4.21 hasta que CodeQL pueda analizar Kotlin 2.5. Compose 1.13 exige compilar contra la API 37.1 o posterior, así que la app se compila contra la 37.2; se sigue portando como en la 36. El classpath del build fija jackson 2.23.0.
- El sitio declara su dirección canónica, Open Graph y datos estructurados, para que el enlace se vea completo al compartirlo, y publica su propio sitemap y la política de privacidad de la app, en su propia página.
- Los parches y las versiones menores que propone Dependabot se fusionan solos cuando el CI queda en verde, y las pruebas de interfaz corren en cada PR que toca la app.

### Corregido

- **Reparar movimientos sin categoría respeta la dirección.** Salud de los datos solo buscaba la regla general de una descripción; ahora, como al importar, usa primero la de ese sentido: unos "intereses" que salen van a comisiones y no a rendimientos.
- **Las cifras ya no se cortan.** En un teléfono angosto, las tarjetas de dos en fondo —Liquidez y Deuda en el tablero, Gastado en el presupuesto, Ingresos y Consumo en la analítica— recortaban el final de cualquier importe de seis cifras: «$171,650.50» se leía «$171,650.5». Ahora la letra se encoge hasta que cabe la cifra entera, y el patrimonio neto ya no se parte en dos renglones.
- **Las fechas se leen como fechas.** Movimientos agrupaba por «2026-10-18»; ahora dice «Hoy», «Ayer» o «Sábado 17 de octubre», y cada renglón ya no repite la fecha de su encabezado. El próximo pago de un compromiso, el aviso de saldo inicial repetido y los meses sin registros de *Salud de los datos* también dejaron el formato de intercambio, y las gráficas y la tasa de ahorro rotulan los meses por su nombre («Sep») y no por su número.

## [1.3.0] - 2026-10-14

### Seguridad

- **Salir de la app la cierra en el acto.** Con candado puesto, la app seguía abierta durante un minuto después de mandarla al fondo: bastaba pulsar Inicio y pasarle el teléfono a alguien. Ese minuto ahora solo se concede al volver del selector de archivos o de la credencial del sistema, que es para lo que existía. Girar el teléfono no cuenta como salir.
- **Un candado que no se puede leer ya no abre la app.** Si el modo de bloqueo guardado dejaba de reconocerse —un archivo de preferencias dañado, un cambio de versión—, la app lo tomaba como «sin bloqueo» y abría el libro sin pedir nada. Ahora lo deduce de lo que queda: el PIN si hay huella, y si no, la credencial del teléfono.
- **El PIN de Ajustes ya tiene freno.** Para cambiar o quitar el PIN, *Ajustes* pide el actual, y ese diálogo lo comprobaba sin la espera de la pantalla de bloqueo: quien encontrara la app abierta podía probar los diez mil PIN ahí. Ahora los dos pasan por el mismo control, con la misma cuenta de fallos y la misma espera.
- **La huella del PIN ya no se puede comprobar fuera del teléfono.** Además de PBKDF2, se sella con una llave del Keystore que no se puede extraer: con el archivo de preferencias copiado, probar los diez mil PIN ya no es cuestión de minutos. Los PIN puestos con versiones anteriores siguen abriendo, y se sellan solos la siguiente vez que aciertas.
- **El aviso de versión nueva solo manda a este repositorio.** Bastaba con que el enlace fuera `https`. Si el dominio del sitio cambiara de manos, quien lo tuviera podría anunciar una «versión nueva» con su propio APK. Ahora la descarga solo puede venir de las releases de GitHub del proyecto, y el sitio y sus redirecciones, solo de sus dos direcciones conocidas.
- **Un `.xlsx` en UTF-16 ya no se salta el filtro de `DOCTYPE`.** El lector buscaba la declaración comparando bytes, y en UTF-16 cada letra lleva un cero al lado: un archivo escrito así podía colar una bomba de entidades. Ahora el prólogo se lee con su propio juego de caracteres, y el parser ya no va a buscar entidades externas.
- **Un selector de archivos que no llega a abrirse ya no deja la app abierta al salir.** Si el teléfono no tenía con qué elegir el `.xlsx`, el minuto de gracia del selector se quedaba guardado y se lo llevaba la siguiente salida de verdad, la de pulsar Inicio. Ahora se retira en cuanto el selector falla, y además caduca si la app no sale al fondo en unos segundos.
- **La consulta de versión nueva ya no dice qué teléfono tienes.** Sin un nombre propio, Android la mandaba con el suyo, que incluye el modelo del teléfono, la versión de Android y la compilación. Ahora solo dice «OllinFinanzas». El aviso de privacidad dice además quién la recibe: GitHub Pages, que ve la IP como con cualquier página web.
- **Un `.xlsx` manipulado tampoco puede agotar la memoria con números de fila.** Una fila marcada como la dos mil millones, o una celda más allá de la última columna de Excel, son unos pocos bytes que obligaban a rellenar millones de celdas vacías. Ahora se rechazan, y el libro entero tiene un tope de celdas.
- **El aviso de versión nueva ya no manda al sitio cuando falta la descarga.** Si el `version.json` no traía un enlace válido a las releases, el botón llevaba al sitio, que vive en el dominio propio: quien se quedara con el dominio podía mandar ahí a todas las instalaciones. Ahora, sin una descarga de las releases de este repositorio, no hay aviso. Es la misma regla que en Ollin Actividades.
- **El PIN se compara con la huella guardada en ese momento.** La pantalla del candado y el diálogo de *Ajustes* comprobaban contra la copia de las preferencias que tenían a mano; con una de antes de cambiar el PIN, el anterior podía seguir abriendo.
- **Cambiar el PIN o el modo de bloqueo estrena la cuenta de fallos.** Quien acaba de demostrar que es el dueño ya no hereda la espera que dejó el PIN anterior.
- **Las herramientas de compilación ya no arrastran bibliotecas con vulnerabilidades conocidas.** El plugin del SBOM traía jackson 2.22.1 y el de cobertura, freemarker 2.3.32; aun en sus versiones nuevas siguen sin traer las corregidas, así que el build fija jackson 2.22.3 y freemarker 2.3.35. No viajaban en el APK, pero corrían en la máquina que firma las releases. Al dejar el plugin de ktlint para Gradle se va también el logback vulnerable que traía.

### Añadido

- **Si la base no abre, la app lo dice.** Antes se cerraba nada más abrirse, sin un mensaje. Ahora enseña qué pasó, aclara que no se tocó nada y deja una línea con el error para poder reportarlo; el detalle queda en el informe de fallos de *Acerca de*.
- **Inventario de bibliotecas (SBOM) en cada release**, en formato CycloneDX, junto al APK y con su huella en `checksums.txt`. Dice qué versión exacta de cada biblioteca lleva ese APK.
- **Cada APK sale atestado.** Además de la firma, la release lleva una atestación de procedencia —de qué commit y con qué flujo se construyó— y otra que ata el SBOM al APK. Se comprueban con `gh attestation verify`; ver el README.
- El sitio de descarga declara una política de seguridad de contenido: el navegador no ejecuta nada que no venga del propio sitio.
- **Exportar avisa que el archivo no va cifrado.** La base sí lo va, y es fácil suponer que la copia también; el `.xlsx` es el libro completo en claro, para que se abra en cualquier hoja de cálculo.

### Cambiado

- **Las fechas de la captura se leen como fecha.** Movimiento, transferencia y compromiso dicen «Martes 13 de octubre» en vez de «2026-10-13», igual que Ollin Actividades. El año solo aparece cuando no es este.
- **El tablero dice «Colchón».** «Fondo de emergencia» no cabía en la tarjeta y se cortaba; el tutorial explica que es lo mismo.
- **Las cuentas y categorías de una instalación nueva llevan acento:** Inversión, Créditos, Transporte público, Teléfono, Educación y las demás. Las que ya tienes no cambian, y un respaldo viejo las reconoce igual.
- El código Kotlin pasa por ktlint en cada cambio, sin excepciones heredadas, y las dependencias del sitio por `npm audit`.
- Cada biblioteca que descarga el build se compara contra su huella registrada, y CI rechaza cualquier dependencia con una licencia que no admita la del proyecto.
- Las migraciones de la base se prueban en un emulador antes de cada publicación, y el análisis de seguridad cubre también el sitio y los flujos de CI.
- La publicación se niega a etiquetar una versión con menor o parche por encima de 99, que repetiría el `versionCode` de otra.
- **La salud de los datos se revisa unas nueve veces más rápido en libros grandes.** Buscar descripciones casi idénticas comparaba cada una contra todas las demás con la tabla completa de distancias; ahora se detiene en cuanto dos textos ya se alejan más de lo que importa, con el mismo resultado. Se nota al abrir el tablero con miles de descripciones distintas.
- Los flujos de CI ya no dejan el token de GitHub guardado en el disco del runner mientras compilan.
- CI mide la cobertura de las pruebas, y hay una prueba de rendimiento, que se corre a mano, con un libro de cincuenta mil movimientos.
- **El permiso de notificaciones se pide cuando hace falta, no al abrir la app.** Se pide al guardar un compromiso o al encender el recordatorio de respaldo, y *Ajustes* avisa si las notificaciones están apagadas, con un botón para permitirlas. Así lo hace también Ollin Actividades.
- **La espera tras fallar el PIN es la misma que en Ollin Actividades.** Tres fallos de gracia y luego 5 s, 15 s, 30 s, 1 min, 2 min y 5 min. La cuenta atrás sale en el botón y el campo se apaga mientras corre; ya no dice «0 s» con el botón todavía apagado.
- **Los textos de la app llevan acentos.** Mensajes, avisos, tutoriales y pantallas se escribían sin tildes. Los encabezados y los nombres de hoja del `.xlsx` no cambian, así que los libros ya exportados se siguen importando igual. Los reintentos dicen «Inténtalo de nuevo», como en Ollin Actividades.
- **La pantalla del candado dice qué app está bloqueada** y los mensajes de error usan el rojo de error del tema, igual que en Ollin Actividades.
- El formato del código lo vigila Spotless con las reglas completas de ktlint, como en Ollin Actividades; la prueba de actualizar sobre la versión anterior instala el APK de **release**, como el que se descarga; el despliegue del sitio se niega a publicar un `version.json` que la app descartaría, y los PR traen una plantilla con lo que hay que comprobar.
- Herramientas al día, iguales en las dos apps: Gradle 9.8.1, Kotlin 2.4.21, SQLCipher 4.19.1, Vite 8.3.4 y las acciones de GitHub en sus últimas versiones.

### Corregido

- **Presupuesto dice el mes con su nombre.** El encabezado decía «2026-10» y ahora «Octubre 2026», y copiar las metas avisa «Se copiaron 3 metas de septiembre» en vez de «de 2026-09».
- **El colchón ya no marca meses negativos.** Con la liquidez en rojo decía «-1.0 meses»; ahora dice 0, y lo que se debe se sigue viendo en *Liquidez*.
- **El botón *Capturar* se anuncia con su nombre.** Con lector de pantalla se oía solo «botón».
- **Los conteos concuerdan en singular:** «1 movimiento», «1 rubro», «Se corrigió 1 movimiento», «Se copió 1 meta».
- **El sitio se despliega bien con la última release.** El flujo pedía la descarga por un campo que `gh release view` no tiene y salía nulo; ahora usa el enlace público y, si una release no lo trae, falla con un mensaje claro en vez de publicar un `version.json` roto.
- Las pruebas que corren en emulador descargan la imagen con reintentos: una descarga corrupta dejaba el job en rojo sin haber corrido ninguna prueba.
- La prueba de interfaz que vuelve atrás desde la captura ya no depende de que la ventana tenga el foco, que el emulador de API 34 a veces no le devolvía.

## [1.2.0] - 2026-10-03

Un candado más difícil de saltar, avisos que no enseñan montos con la app cerrada, el recordatorio de respaldo también en el tablero y las herramientas al día.

### Seguridad

- **El candado del teléfono ya no se puede abrir fingiendo el diálogo.** Al desbloquear con huella, patrón o PIN del teléfono, la app ya no se fía del aviso del diálogo: exige que una llave del Keystore, que solo se habilita tras una autenticación real, funcione. Como las huellas débiles no pueden habilitarla, ahora se pide huella de clase fuerte; con una débil se entra con el patrón o el PIN.
- **Cerrar la app ya no se salta la espera del PIN.** La espera tras varios fallos vivía solo en memoria: cerrar la app desde Recientes después de cada intento daba otro sin esperar. Ahora, al abrir, la app vuelve a cobrar la espera completa que tocan los fallos guardados.
- **Los avisos no enseñan montos si la app tiene candado.** Con candado puesto, la notificación de un compromiso dice que hay un pago por vencer o vencido, sin nombre ni monto: una notificación se ve en la pantalla de bloqueo, fuera del candado.
- **Un `.xlsx` manipulado ya no cierra la app.** Un archivo de unos KB que se expandía a gigas al descomprimirse agotaba la memoria antes de que se aplicara el tope de 64 MB. Ahora el tope se aplica mientras se lee, y el archivo se rechaza con un mensaje.

### Añadido

- **El aviso de respaldo, también en el tablero.** Cuando toca respaldar, además de la notificación semanal sale un aviso arriba del tablero cada vez que abres la app, hasta que exportes. Tocarlo lleva a Archivo, y desaparece solo en cuanto exportas. La cruz lo quita por esta vez; vuelve la siguiente vez que abras la app. Se apaga junto con la notificación, en Ajustes.
- **Informe del último fallo.** Si un error cierra la app, la siguiente vez *Acerca de* enseña el informe —versión, Android y la traza— para leerlo, copiarlo o borrarlo. Se queda en el teléfono; no se manda a ningún lado.
- **Licencias de terceros** en *Acerca de*, con el aviso de SQLCipher y la lista de bibliotecas bajo Apache 2.0.
- **La huella del certificado de firma**, en el README, en el sitio y en las notas de cada release, para comprobar que el APK descargado es el bueno. La publicación se niega a salir si el APK va firmado con otra llave.

### Cambiado

- **Herramientas y bibliotecas al día.** Android Gradle Plugin 9.4.1 —que ya compila Kotlin por sí mismo—, Gradle 9.8, Kotlin 2.4.20, Compose BOM 2026.09, Room 2.8, Navigation 2.10 y SQLCipher 4.19, entre otras. La base cifrada que dejó la 1.1.0 abre igual con el SQLCipher nuevo. La app se compila contra la API 37 de Android, pero se sigue portando como en la 36: subir el `targetSdk` cambia el comportamiento en el teléfono y va aparte. Ya no hace falta un JDK 21 para compilar; sirve cualquiera desde el 17.

### Corregido

- **La tarjeta «Empieza por aquí» ya no parpadea al abrir la app.** El tablero decidía si enseñarla antes de que terminara de abrir la base, cuando todavía no había ninguna cuenta: salía un instante en azul y desaparecía en cuanto llegaban los datos. Ahora espera a tener la base y los ajustes leídos.
- **Las hojas exportadas suman bien aunque un nombre lleve `*`, `?` o empiece con `<`.** Las fórmulas tomaban el nombre de la cuenta o de la categoría como patrón, así que «Ahorro\*» sumaba también «Ahorro 2» al recalcular la hoja. Ahora se compara el nombre literal.
- *Acerca de* decía que la consulta de versiones se apagaba ahí; el interruptor está en Ajustes.

## [1.1.0] - 2026-09-20

### Añadido

- **Periodicidad «Único» para lo que se paga una sola vez.** La colegiatura de este agosto, el depósito del departamento, la reparación ya cotizada: cosas que no se repiten y que antes había que dar de alta como un plan mensual de un solo pago para que no volvieran a aparecer. Se modela como lo que es —un plan de un pago— así que lo cierra el mismo contador que cierra un MSI en su última mensualidad. Descartarlo también lo cierra: no tiene un pago siguiente al que correrse, y sin esto se habría quedado pendiente para siempre en la misma fecha, repitiendo cada día el aviso de algo ya decidido. No entra en la carga fija mensual, porque no se siente todos los meses.

- **Tocar una cuenta en el tablero abre sus movimientos.** La pregunta que sigue a ver un saldo raro es siempre la misma —de dónde salió— y hasta ahora había que ir a Movimientos y armar el filtro a mano. Ahora el renglón de la cuenta lleva directo a la lista ya filtrada por ella.

- **Archivo de compromisos.** Lo que ya no pide nada —el pago único resuelto, el plan a plazos que llegó a su última mensualidad— sale de la lista de pendientes. El botón de la caja, en la barra superior y al lado del de agregar, **cambia la pantalla entre las dos listas**: o lo pendiente o lo cerrado, nunca revueltos, con el título de la barra diciendo en cuál estás. Está siempre, aunque no hayas archivado nada todavía, y con el archivo vacío la pantalla dice qué va a caer ahí. Lo archivado sigue siendo tuyo —se abre, se edita, se borra— y junto al nombre se lee cómo terminó, **Cumplido** o **Descartado**. Las dos cifras de arriba y el recordatorio diario ya solo miran lo pendiente, que es lo que siempre miraron; lo que cambia es que ahora la lista se lee igual que ellos.

- **Licencia MIT.** El código queda bajo [MIT](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/LICENSE): cualquiera puede usarlo, copiarlo, modificarlo y redistribuirlo, incluso con fines comerciales, mientras conserve el aviso de copyright.

### Cambiado

- **Archivo deja de ser pestaña y se muda a Ajustes.** Importar y exportar se hace de vez en cuando; las cuatro pestañas que quedan —Tablero, Movimientos, Presupuesto, Analítica— se miran a diario, y una barra reservada a lo cotidiano se lee de un vistazo. Entra por **Ajustes → Importar y exportar**, y el aviso semanal de respaldo —y el de versión nueva— la siguen abriendo de un toque desde la barra de notificaciones, que es cuando de verdad urge.

- **El filtro de cuenta de Movimientos es un desplegable.** Era un chip que ciclaba: para llegar a la octava cuenta había que tocarlo ocho veces, y pasarse obligaba a dar la vuelta entera hasta volver a empezar. Ahora se abre la lista completa y se elige de una, con **Todas las cuentas** arriba para quitar el filtro. El chip de traspasos se queda a su lado, igual que antes.

- **La prueba de actualización vuelve a bloquear la publicación.** Salió del flujo el 3 de septiembre porque bloqueando daba falsos negativos contra una versión que abre bien en un teléfono real; arreglados los tres —todos del andamiaje, ninguno de la app— pasó en verde contra la 1.0.3 y regresa a donde sirve de algo: si la versión nueva no abre encima de la anterior, no se firma nada ni se crea la release.

### Arreglado

- La prueba de actualización acusaba a la app de no abrirse cuando quien no arrancaba nada era el propio script. Desde Android 13 la versión anterior pide el permiso de notificaciones nada más abrirse, y ese diálogo lo dibuja el sistema: `am force-stop` se lleva la app pero deja el diálogo encima de la tarea, así que el `am start` siguiente entregaba el intent sin levantar ningún proceso. Ahora el permiso se concede antes de abrir, y la prueba distingue «no arrancó porque nadie lo intentó» de «no arrancó porque se cerró». Era el tercero de los tres falsos negativos que la sacaron del flujo de publicación.

- Las cuatro pruebas de `NavegacionTest` fallaban en un emulador de API 34 por la misma razón: el diálogo tapaba la actividad y Compose no encontraba ninguna jerarquía que mirar. Se concede el permiso antes de arrancarla, con el orden de las reglas declarado. En API 26 pasaban porque ahí ese permiso todavía no existe.

## [1.0.3] - 2026-08-31

### Añadido

- **Recordatorio de respaldo.** Un aviso cada siete días si no has exportado tu libro, y otro cuando aparece una versión nueva — que es justo cuando conviene tener una copia. Los dos abren la pantalla de Archivo. La semana se cuenta desde tu último respaldo, así que exportar calla el aviso; el de versión nueva se manda una sola vez por versión. Se apaga en `Ajustes → Respaldo`.

- Una prueba de actualización sobre emulador: instala la versión de la última etiqueta, la abre para que escriba sus preferencias, instala la nueva encima sin desinstalar y comprueba que sigue abriéndose. Es la que habría atrapado el fallo de la 1.0.1. Vive en `actualizacion.yml`. Por ahora informa sin bloquear: al ponerla a detener publicaciones dio tres falsos negativos seguidos contra una versión que abre bien en un teléfono real, y una puerta que detiene releases buenas se acaba ignorando. Vuelve a bloquear en cuanto se le vea pasar contra una versión conocida buena.

## [1.0.2] - 2026-08-31

### Arreglado

- **La app se cerraba al abrirla, después de actualizar a la 1.0.1.** La 1.0.0 guardaba la versión disponible como entero bajo la clave `version_publicada` y la 1.0.1 pidió ese mismo nombre como texto. DataStore guarda el tipo junto al valor, así que la lectura lanzaba `ClassCastException` dentro del flujo que alimenta el arranque, y eso cierra el proceso. Solo pasaba al instalar encima de la versión anterior: una instalación nueva no tiene nada guardado y por eso ni las pruebas ni un teléfono limpio lo veían. **No se pierde nada de lo capturado**: la 1.0.2 lee lo que dejó la 1.0.0 y sigue adelante.

### Cambiado

- Las lecturas de preferencias comprueban el tipo en tiempo de ejecución y tratan como ausente lo que no cuadre, así que un valor heredado no puede volver a cerrar la app. La regla —una clave no cambia de tipo nunca— y su prueba de actualización quedan en [modelo de datos](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/docs/modelo-de-datos.md).
- El trabajo de arranque —sembrar el catálogo, programar el aviso, buscar versión nueva— ya no puede tumbar la app: falla, se anota en el log y la app abre igual.

## [1.0.1] - 2026-08-31

### Cambiado

- **La app consulta `github.io` y no el dominio propio.** La dirección queda compilada dentro de cada APK y no se puede corregir en los que ya están instalados: `carlosalbertoxw.github.io` dura lo que el repositorio, mientras que un dominio se renueva cada año y se puede perder. El comprobador sigue **un** salto de redirección, y solo si el destino también es `https`.
- El repositorio adopta las convenciones de [Ollin Actividades](https://github.com/carlosalbertoxw/ollin-actividades): la versión sale de este archivo, la firma se toma de variables de entorno, los flujos se llaman `pruebas`, `publicacion` y `sitio`, y el sitio le pregunta a GitHub por la release en vez de dar por hecho lo que se compiló.

## [1.0.0] - 2026-08-30

Primera versión pública.

### Añadido

- **El libro.** Entradas, salidas, transferencias y saldos de apertura, con cuentas y categorías de listas cerradas. Los importes viven como centavos enteros, así que un saldo en cero es exactamente cero y las conciliaciones cuadran.
- **Transferencias en una captura.** Mover dinero entre tus cuentas escribe los dos renglones ligados por un mismo grupo. Borrar uno borra el otro: nunca queda media transferencia.
- **Patrimonio aparte del consumo.** Comprar un terreno o cripto es trasladar patrimonio, no gastarlo, y los tableros lo cuentan por separado. Por eso la tasa de ahorro no se desploma el mes que compraste algo grande.
- **Compromisos.** Mensualidades, suscripciones, la renta, el seguro anual, con periodicidad de semanal a anual. El plan solo avanza cuando lo decides —cumplir o descartar— y las dos se deshacen devolviendo el plan justo a donde estaba, incluso uno que cae en día 31.
- **Aviso diario de lo que vence**, a la hora que elijas en Ajustes.
- **Salud de los datos.** Nueve revisiones que corren en continuo: tipos que contradicen al signo del importe, transferencias sin pareja, saldos iniciales duplicados, movimientos sin categoría, medios incoherentes y descripciones casi idénticas. Tres se reparan con un botón, dentro de una sola transacción y sin tocar nunca el importe.
- **Presupuesto y analítica.** Meta contra realidad por categoría y mes, con las metas copiables al mes siguiente, y tendencia mensual.
- **Exportación e importación en Excel.** Un `.xlsx` con fórmulas vivas (`SUMIFS`), escrito y leído sin dependencias externas. Lo que sale puede volver a entrar, catálogos incluidos, y la importación es atómica: o entra todo o no entra nada.
- **Base cifrada.** AES-256 con SQLCipher y la frase envuelta en el Keystore de Android. No hay camino sin cifrar.
- **Bloqueo opcional.** Con la credencial del teléfono (patrón, PIN, huella) o con un PIN propio de Ollin, con espera creciente ante los intentos fallidos.
- **Aviso de actualizaciones.** Ollin consulta una vez al día si hay una versión más nueva publicada y lo enseña en *Acerca de*. Se apaga en Ajustes. Ver [seguridad y privacidad](https://github.com/carlosalbertoxw/ollin-finanzas/blob/main/docs/seguridad.md).
- **Sitio de descarga** en GitHub Pages, con el APK firmado, su huella y las instrucciones de instalación fuera de la tienda.

[Sin publicar]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.4.0...HEAD
[1.4.0]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.3.0...v1.4.0
[1.3.0]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.0.3...v1.1.0
[1.0.3]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/carlosalbertoxw/ollin-finanzas/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/carlosalbertoxw/ollin-finanzas/releases/tag/v1.0.0
