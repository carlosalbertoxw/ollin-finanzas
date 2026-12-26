# Desarrollo

## Entorno

| Pieza | Versión |
|---|---|
| Gradle wrapper | 9.9.4 |
| Android Gradle Plugin | 9.5.3 (con Kotlin integrado) |
| Kotlin / KSP | 2.4.21 / 2.3.16 |
| Compose BOM | 2026.12.00 |
| Room | 2.8.5 |
| SQLCipher | 4.22.0 |
| JDK del proyecto | 17 (`sourceCompatibility`, `jvmTarget`) |
| JDK para correr Gradle | 17 o superior (probado con 21 y 26) |
| compileSdk / targetSdk / minSdk | 37.2 / 36 / 26 |
| Node (solo para el sitio) | 22 |

### El JDK de Gradle

Cualquier JDK desde el 17 sirve; está probado con el 21 —el que usan los flujos de GitHub— y con el 26.

Hasta octubre de 2026 no era así. Kotlin 2.1.20 no arrancaba con JDK 25 ni 26: su compilador no sabía leer esas versiones y la compilación moría con un mensaje que era solo el número de versión, sin más pista (`* What went wrong: 26.0.1`). Desde Kotlin 2.4 y Gradle 9.8 eso quedó atrás. Si vuelve a pasar con un JDK más nuevo que el compilador, el síntoma es ese mismo.

Para fijar el JDK, si hace falta, **se pone una sola vez en el `gradle.properties` del usuario** (`~/.gradle/gradle.properties`), y vale para todos los proyectos de la máquina:

```
org.gradle.java.home=C:/Users/<usuario>/.jdks/jbr-21.0.11
```

Ese archivo **no** es el `gradle.properties` del proyecto, y la diferencia importa: el del proyecto sí se versiona, así que una ruta de máquina escrita ahí tumbaría los flujos de GitHub en cuanto intentaran usarla sobre Linux. Los flujos ya fijan el 21 por su cuenta con `setup-java`; esto solo pone la máquina a la par.

Para una ejecución suelta, sin tocar nada, sirve igual la variable de entorno:

```bash
JAVA_HOME="$HOME/.jdks/jbr-21.0.11" ./gradlew tasks
```

Desde Android Studio, el ajuste equivalente es *Gradle JDK*.

`local.properties` (no versionado) debe apuntar al SDK de Android:

```
sdk.dir=C\:\\Users\\<usuario>\\AppData\\Local\\Android\\Sdk
```

## Comandos

```bash
./gradlew :app:assembleDebug      # APK de depuración
./gradlew :app:installDebug       # instala en el dispositivo conectado
./gradlew :app:testDebugUnitTest  # pruebas unitarias (JVM)
./gradlew :app:connectedDebugAndroidTest  # pruebas de interfaz (necesita dispositivo)
./gradlew :app:assembleRelease    # con minify y shrink de recursos
./gradlew spotlessApply           # da formato al codigo con ktlint
./gradlew spotlessCheck           # solo comprueba el formato, como en CI
./gradlew :app:koverHtmlReportDebug  # cobertura de las pruebas unitarias
./gradlew :app:licenseeAndroidRelease  # que lo que viaja en el APK tenga una licencia permitida
./gradlew :app:cyclonedxDirectBom # SBOM del APK de release, en app/build/reports/sbom/
./gradlew clean
```

El APK queda en `app/build/outputs/apk/debug/`. La variante `debug` lleva `applicationIdSuffix = ".debug"` y `versionNameSuffix = "-debug"`, así que convive con la de producción instalada.

## APK de producción

Android no instala un APK sin firmar, así que `assembleRelease` necesita una llave. La configuración de firma se lee de `keystore.properties`, en la raíz del proyecto y **fuera del control de versiones**.

### 1. Crear el almacén (una sola vez)

```bash
keytool -genkeypair -v -keystore ollin-finanzas-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias ollin-finanzas
```

`keytool` viene con el JDK, pero no suele estar en el `PATH`: llámalo por ruta completa (`$HOME/.jdks/jbr-21.0.11/bin/keytool`) o usa *Build → Generate Signed App Bundle / APK → Create new…* en Android Studio, que es el mismo programa con formulario. Pide una contraseña y los datos del certificado; solo el *nombre y apellidos* (CN) aparece luego en la firma.

El alias lleva el nombre de la app y no solo `ollin` porque hay otras apps de la familia (Ollin Actividades). El alias solo tiene que ser único **dentro de un mismo archivo**, así que dos keystores separados podrían usar el mismo sin romperse; el motivo es no confundirte al abrirlo con `keytool -list` dentro de unos años, y dejar la puerta abierta a guardar ambas llaves en un solo almacén.

Los 10 000 días (~27 años) no son capricho: Google Play exige un certificado válido más allá de 2033, y una llave caducada deja la app sin poder actualizarse.

> **El archivo es irremplazable.** Android identifica al autor de la app por esta llave: un APK firmado distinto no se instala encima del anterior, obliga a desinstalar y con ello borra la base de datos del usuario. Nadie —tampoco Google— puede regenerarla. Guarda una copia fuera de la máquina.

### 2. Declarar dónde está

```bash
cp keystore.properties.example keystore.properties
```

Y rellena los cuatro valores:

```properties
storeFile=ollin-finanzas-release.jks
storePassword=<la del almacén>
keyAlias=ollin-finanzas
keyPassword=<la de la llave>
```

`storeFile` es relativa a la raíz del proyecto; si guardas el `.jks` fuera del repositorio —lo recomendable—, pon la ruta absoluta.

### 3. Construir

```bash
./gradlew :app:assembleRelease   # APK  -> app/build/outputs/apk/release/
./gradlew :app:bundleRelease     # AAB  -> app/build/outputs/bundle/release/  (solo para Play)
```

El APK sale ya firmado y listo para instalar con `adb install` o pasándolo al teléfono.

### Cuando falta la configuración

Sin `keystore.properties` el build **no falla**: el `signingConfig` queda nulo, el APK sale sin firmar y Gradle avisa con un `warning`. Es a propósito, para que el proyecto recién clonado siga compilando y pasando pruebas sin exigir una llave.

Si el archivo existe pero está incompleto, o apunta a un `.jks` inexistente, ahí sí falla de inmediato y dice cuál es el problema: a esas alturas la intención de firmar ya es evidente y un APK sin firma sería una sorpresa peor.

## Configuración notable del build

- **`resourceConfigurations += listOf("es")`** — la app está escrita en español; no se empaquetan los recursos de las bibliotecas en los otros ochenta idiomas.
- **`room.schemaLocation`** — KSP escribe los esquemas en `app/schemas/`, que sí se versionan: son el contrato de cada versión de la base y la referencia contra la que se escribe la migración siguiente.
- **La versión sale de `CHANGELOG.md`** — el `versionName` y el `versionCode` se derivan del primer encabezado `## [x.y.z]`, no del `build.gradle.kts`. Ver [publicación](publicacion.md).
- **`buildConfig = true`** — solo para `URL_ACTUALIZACIONES`: la dirección que consulta la app tiene que quedar dentro del APK, y este es el único camino para ponerla ahí sin escribirla a mano en el código.
- **`androidx.fragment` fijado a mano** — `biometric` 1.1.0 arrastraba `fragment` 1.2.5, anterior a la API de `ActivityResult`: su `FragmentActivity` rechazaba los request codes de más de 16 bits que genera `activity`, y **cualquier** selector de archivos reventaba al abrirse. `biometric` 1.4.0 ya pide la 1.6.2, que no tiene ese problema, pero sin la línea de `libs.versions.toml` `fragment` bajaría a esa desde la 1.9.2 con la que se prueba la app.
- **`testOptions.unitTests`** con `isIncludeAndroidResources` y `isReturnDefaultValues`, para que las pruebas en la JVM no tropiecen con las clases stub de Android.
- **`release`** con `isMinifyEnabled` e `isShrinkResources`.

La pantalla de Acerca de lee la versión del **paquete instalado** (`PackageManager`) y no de `BuildConfig`: así muestra la que de verdad está corriendo en el teléfono.

## Pruebas

Hay dos suites: las **unitarias**, en la JVM, y las **de interfaz**, que necesitan dispositivo. Las unitarias, el lint y el formato corren en cada push y cada PR ([`pruebas.yml`](../.github/workflows/pruebas.yml)).

### Unitarias (JVM)

```bash
./gradlew :app:testDebugUnitTest
```

| Prueba | Qué cubre |
|---|---|
| [`DineroTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/DineroTest.kt) | `parsea` con coma de millares contra coma decimal, formato europeo, paréntesis contables y basura; redondeo HALF_UP; los tres tramos de `formateaCompacto` con signo |
| [`EnumsYNormalizacionTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/EnumsYNormalizacionTest.kt) | `normalizaClave` (acentos, espacios, idempotencia) y el `desdeEtiqueta` de cada enum; el signo esperado de los seis tipos de movimiento |
| [`ProyeccionesTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ProyeccionesTest.kt) | Las guardas de división entre cero de `tasaAhorro` y `avance`, y que el presupuesto use el absoluto del gasto |
| [`FechasTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/FechasTest.kt) | Cómo se leen las fechas: «Hoy», «Ayer», sin el año si es el actual, y la forma corta |
| [`ClavePinTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ClavePinTest.kt) | PIN correcto e incorrecto, hash o sal ausentes, Base64 corrupto, que la derivación sea determinista por sal, y el sello: una huella vieja se reconoce como pendiente de migrar y un sello que falla cuenta como PIN incorrecto |
| [`RevisaCalidadTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/RevisaCalidadTest.kt) | Los nueve detectores, uno por prueba, más el libro sano que no debe reportar nada. Afirma sobre los **datos** del hallazgo (cuentas citadas, periodos, importe), no sobre su prosa |
| [`ReparaDatosTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ReparaDatosTest.kt) | Las tres reparaciones automáticas, y sobre todo que **ninguna toque el importe** |
| [`FinanzasRepositorioTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/FinanzasRepositorioTest.kt) | Los invariantes de la puerta única de escritura: una transferencia nace con sus dos patas y muere con las dos, el origen no puede ser el destino, la contraparte se deriva aunque le manden otra, y el plan de un compromiso avanza y se deshace sin perder el día del mes |
| [`TiposDeCuentaTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/TiposDeCuentaTest.kt) | Que cada cuenta se comporte como la base de su tipo: la siembra, las cuentas sin tipo, guardar y cambiar la base |
| [`ReglasTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ReglasTest.kt) | Las reglas de categoría: su clave, el orden en que se resuelven y que una no pise a otra sin avisar |
| [`ControlBloqueoTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ControlBloqueoTest.kt) | Arrancar cerrado, la gracia del selector de archivos con reloj monótono —y que un aviso retirado o caducado no se la regale a la siguiente salida—, el freno contra la fuerza bruta —escalada de la espera, tope y persistencia del contador— e `intentaPin`: en espera no se comprueba ni el PIN correcto, una huella vieja se guarda sellada al acertar, y una sellada no coincide con otro sello |
| [`RecordatoriosTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/RecordatoriosTest.kt) | Qué avisa y qué no: la ventana, lo vencido primero, planes apagados o ya terminados, y la fecha formateada para una persona. También cuándo se programa la alarma: la hora en punto, la madrugada, el fin de mes, una hora movida por el usuario y una imposible guardada en disco |
| [`ImportadorExcelTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ImportadorExcelTest.kt) | Round trip exportar→importar, sinónimos de encabezado, renglones incompletos, emparejado de transferencias e inferencia de tipo de cuenta |
| [`ImportadorHojasTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ImportadorHojasTest.kt) | El regreso de Diccionarios, Presupuesto y Compromisos: naturaleza declarada, jerarquía de categorías, metas por mes, compromisos reconstruidos desde el próximo pago y el libro sin hoja de movimientos |
| [`ExcelRoundTripTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ExcelRoundTripTest.kt) | Serial de fechas, letras de columna, centavos sin error acumulado, escritura y relectura del libro en ambos esquemas, escapado de XML, exportación parcial y libro vacío |
| [`ConfiguracionEnExcelTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ConfiguracionEnExcelTest.kt) | Tipos de cuenta, reglas y ajustes van y vuelven en el `.xlsx`; el candado nunca |
| [`ExportadorBordesTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ExportadorBordesTest.kt) | Compromisos con datos, catálogos incompletos, nombres que obligan a entrecomillar, y tres años de movimientos diarios |
| [`XlsxLectorSeguridadTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/XlsxLectorSeguridadTest.kt) | Que el lector rechace un `DOCTYPE` —la bomba de entidades—, también escrito en UTF-16, respete el tope de tamaño, y no se deje inflar por índices: filas y columnas fuera de los límites de Excel, referencias que desbordan y el presupuesto de celdas |
| [`XlsxLectorBlindajeTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/XlsxLectorBlindajeTest.kt) | Que el blindaje del parser no cueste una importación: el libro se lee aunque la fábrica de SAX se niegue a `setXIncludeAware` y a todas las banderas de seguridad, como la de Android |
| [`EsquemaDeBaseTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/EsquemaDeBaseTest.kt) | La guardia de la base: cada versión con su json exportado y la cadena de migraciones sin huecos. Ver [modelo de datos](modelo-de-datos.md#migraciones) |
| [`MigracionDeTiposDeCuentaTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/MigracionDeTiposDeCuentaTest.kt) | La migración 1 → 2 corrida en la JVM sobre una base armada con `1.json`, en cada PR y no solo antes de publicar |
| [`RespaldosTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/RespaldosTest.kt) | Cuándo toca recordar un respaldo: la semana desde el último, el ancla cuando no hay ninguno, el reloj movido hacia atrás y qué dice el aviso. Ver [seguridad](seguridad.md#el-recordatorio) |
| [`AvisoDeRespaldoTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/AvisoDeRespaldoTest.kt) | El aviso del tablero: cuándo sale, cuándo se va y cuánto dura quitarlo, con el reloj inyectado |
| [`EstadoTableroTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/EstadoTableroTest.kt) | Cuándo sale «Empieza por aquí»: nunca antes de leer la base y los ajustes |
| [`PreferenciasHeredadasTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/PreferenciasHeredadasTest.kt) | Actualizar por encima de una versión anterior: unas preferencias escritas por la 1.0.0 se leen sin cerrar la app, y una clave con el tipo equivocado se trata como ausente. Ver [modelo de datos](modelo-de-datos.md#las-preferencias-también-son-datos-guardados) |
| [`ActualizacionesTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/ActualizacionesTest.kt) | El aviso de versión nueva sin red: comparación semántica (`1.10.0` es posterior a `1.9.0`), el `version.json` con sus aristas, el salto de redirección que solo se sigue hacia `https` y hacia el sitio, los enlaces que solo pueden ir a una descarga de las releases del repositorio, sin el sitio de respaldo (con `..`, `%2e`, usuario, puerto, consulta y fragmento rechazados), cuándo toca preguntar, que un día sin respuesta no gaste el turno, y que la petición no diga qué teléfono la hace (`User-Agent` propio) |
| [`RegistroDeFallosTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/RegistroDeFallosTest.kt) | Que el informe de un fallo salga completo a la primera, con la traza recortada |
| [`RendimientoTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/RendimientoTest.kt) | Un libro de 50 000 movimientos y 5 000 descripciones: revisar la calidad, exportar e importar. No falla por tiempo —los runners varían demasiado—; comprueba el resultado y deja los tiempos en `app/build/pruebas/rendimiento.txt` para compararlos entre versiones. Tarda cerca de un minuto, así que **solo corre si se pide** (abajo) |

Las pruebas de Excel escriben libros reales en `app/build/pruebas/`, útiles para abrirlos a mano y comprobar el resultado. El reporte HTML queda en `app/build/reports/tests/`.

### Rendimiento

```bash
./gradlew :app:testDebugUnitTest -Pollin.rendimiento=true --tests '*RendimientoTest'
```

Sin la propiedad, `RendimientoTest` aparece como omitida. Conviene correrla antes de tocar la revisión de calidad, el importador o el exportador, y comparar el `rendimiento.txt` de antes y de después. Fue la que mostró que comparar cinco mil descripciones con Levenshtein completo tardaba 31.7 s en una computadora; con la distancia acotada (`distanciaHasta`, comprobada contra la completa en `DistanciaTest`) bajó a 3.4 s. En un teléfono las dos cifras son varias veces mayores, y la revisión corre cada vez que se abre el tablero.

### Cobertura

[Kover](https://github.com/Kotlin/kotlinx-kover) mide qué líneas recorren las pruebas unitarias:

```bash
./gradlew :app:koverHtmlReportDebug
```

El informe queda en `app/build/reports/kover/htmlDebug/`, y CI lo guarda como artefacto en cada corrida. **No hay umbral** a propósito: sirve para ver qué se quedó sin probar —sobre todo en `data/excel/` y en las reglas de `data/seguridad/`—, no para perseguir un porcentaje. Las pantallas de Compose casi no aparecen cubiertas porque se prueban en la suite de interfaz, que Kover no mide. Se excluye solo el código generado (Room, `BuildConfig`, los singletons de Compose).

### La base en memoria

Las suites de calidad, reparación e importación heredan de [`BaseEnMemoria`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/BaseEnMemoria.kt), que abre `OllinDatabase` con `Room.inMemoryDatabaseBuilder` en vez de `OllinDatabase.obten`. Eso **se salta SQLCipher a propósito**: es una biblioteca nativa de Android y en la JVM no existe. Lo que se prueba ahí es el SQL y la lógica que cuelga de él; el cifrado solo se puede verificar en dispositivo.

Dos detalles que se rompen solos si se tocan:

- **`@Config(application = Application::class)`** — con `OllinApp` la prueba sembraría el catálogo y programaría notificaciones antes de empezar.
- **`sdk = [34]`** — Robolectric 4.14.1 no trae imagen para la 36 del `targetSdk`, y sin fijarlo cada prueba muere al arrancar. Al subir Robolectric, sube también este número.

Las claves foráneas están activas, así que un movimiento necesita una cuenta que exista de verdad; para eso están los ayudantes `nuevaCuenta` / `nuevoMovimiento`.

### Lo que no necesita base

`ControlBloqueoTest` y `RecordatoriosTest` corren sin Robolectric y sin DataStore, porque las clases que prueban reciben lo que usan en vez de un repositorio entero: `ControlBloqueo` toma un `Flow<Ajustes>`, la función que guarda los fallos, el sello del PIN, la que guarda la huella migrada y un reloj; `Recordatorios.porVencer` es una función pura sobre fechas.

Dos trampas si tocas `ControlBloqueoTest`:

- El sello de verdad es `LlaveDelPin`, del Keystore, que no existe en la JVM. La prueba pasa un HMAC con llave fija; lo que se comprueba con el Keystore real queda para el dispositivo.
- El control colecciona las preferencias **para siempre**, así que su scope no puede ser el de `runTest`: la prueba esperaría por siempre a ese hijo. Va en un `CoroutineScope` propio que se cancela en `@After`.
- Ese scope usa `UnconfinedTestDispatcher`, así el `collect` corre al construirse y cada prueba arranca con las preferencias ya leídas. La prueba de "arranca bloqueado" es la excepción: recibe un flujo que todavía no emite, porque es justo el instante que quiere retratar.

### De interfaz (dispositivo)

```bash
./gradlew :app:connectedDebugAndroidTest
```

Requieren un emulador o teléfono con **API 26 o superior**; no corren en la JVM. Lo que se instala es `com.carlosalbertoxw.ollin.finanzas.debug`.

| Prueba | Qué cubre |
|---|---|
| [`ComponentesComunesTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/ComponentesComunesTest.kt) | Los componentes de `ui/components` montados solos, sin actividad ni base: `TextoDinero`, `TarjetaCifra`, `TarjetaValor`, `EstadoVacio`, `SeccionTitulo` |
| [`AvisoDeRespaldoEnTableroTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/AvisoDeRespaldoEnTableroTest.kt) | El aviso de respaldo en el tablero real: aparece, se quita con la cruz y se va solo al exportar |
| [`NavegacionTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/NavegacionTest.kt) | Arranque sobre la app real, las pestañas de `Destino`, ir y volver entre ellas, y que el botón de Capturar retire la barra de abajo |
| [`CandadoPinTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/CandadoPinTest.kt) | El candado por PIN en pantalla con el Keystore de verdad: el PIN correcto abre, el incorrecto avisa y cuenta, con fallos guardados hay que esperar aunque el PIN sea el bueno, y el diálogo de *Ajustes* respeta el mismo freno. Cada prueba arma su propio `ControlBloqueo` con un reloj que no avanza solo |
| [`LlaveDelPinTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/LlaveDelPinTest.kt) | El sello del PIN con el Keystore: determinista en el mismo teléfono, y una huella sellada que no coincide fuera de él |
| [`ExportarImportarTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/ExportarImportarTest.kt) | Exportar e importar por el `ContentResolver`, sobre bases en memoria: el round trip sin perder centavos, y que sobrescribir un respaldo grande con uno chico lo trunque |
| [`MigracionesTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/db/MigracionesTest.kt) | Las migraciones de verdad contra los esquemas de `app/schemas/`, de la primera versión a la actual y salto por salto. Corre también sola, bloqueando, en `publicacion.yml` |

Cinco cosas que hay que saber antes de escribir más:

- **Los nombres van en camelCase**, no entre backticks. Los espacios en nombres de método solo son legales desde la API 30 y el `minSdk` es 26.
- **La app arranca bloqueada** hasta que termina de leer las preferencias. `NavegacionTest` espera con `waitUntil` a que aparezca la primera pestaña; sin eso la prueba mira el telón y falla por una carrera ajena a lo que se prueba.
- **Todo se busca con `useUnmergedTree = true`.** `NavigationBarItem` y el botón flotante marcan `mergeDescendants`, así que en el árbol fusionado sus textos dejan de ser nodos propios y se hunden en el del contenedor: cualquier selector por descendiente encuentra cero. Compose lo dice en el propio error — *"the unmerged tree contains 1 node that matches"*—, pero cuesta un rato leerlo.
- **No hay `testTag` en la interfaz.** Se selecciona por texto visible, que en una app monolingüe es estable. Para las pestañas se apunta al contenedor `isSelectable()` y no al texto suelto, porque el título también puede aparecer dentro de la pantalla.
- **El permiso de avisos se concede antes de arrancar la actividad.** `NavegacionTest` lleva una regla propia con `@get:Rule(order = 0)` que hace `grantRuntimePermission` de `POST_NOTIFICATIONS`; la de Compose va con `order = 1`. Sin ella, desde Android 13 el diálogo del sistema tapa la actividad y las cuatro pruebas mueren con `No compose hierarchies found in the app`. El `order` es obligatorio: sin él JUnit no promete cuál regla envuelve a cuál, y si gana la de Compose la actividad arranca antes de que el permiso esté puesto. Por debajo de Android 13 la regla no toca nada, que es por lo que el emulador de API 26 pasaba y el de API 34 no.

### La prueba de actualización

En [`actualizacion.yml`](../.github/workflows/actualizacion.yml), y la única que mira lo que le pasa a alguien que **ya tenía la app instalada**.

Compila dos APK de depuración desde git —el de la última etiqueta y el de esta rama—, instala el primero, lo abre para que escriba sus preferencias, instala el segundo encima sin desinstalar, y comprueba que sigue abriéndose. La lógica vive en [`actualiza-y-abre.sh`](../.github/scripts/actualiza-y-abre.sh) y se puede correr contra un teléfono conectado:

```bash
RUNNER_TEMP=/tmp .github/scripts/actualiza-y-abre.sh
```

Tres decisiones que la sostienen:

- **Los dos APK se compilan aquí, no se descarga la release publicada.** La llave de depuración la genera el propio runner, así que las dos versiones quedan firmadas igual y una se puede instalar sobre la otra; con firmas distintas Android lo rechaza. De paso, el flujo no necesita los secretos de firma.
- **Se afirma poco a propósito**: que el proceso siga vivo y que no haya excepción mortal. No mira la pantalla, porque un fallo de arranque se manifiesta como el proceso que desaparece y eso se ve sin depender de animaciones.
- **La versión anterior tiene que llegar a escribir**: es lo que da sentido a todo. El fallo que motivó esta prueba estaba en *leer* lo que la versión vieja dejó, no en instalar por instalar.

**Bloquea**, en el mismo grupo que las migraciones: un fallo así deja sin app a toda la gente que actualizó y no se arregla desde fuera.

Estuvo fuera de la publicación del 3 al 9 de septiembre de 2026, porque al ponerla a bloquear dio **tres falsos negativos seguidos** contra la 1.0.3, una versión que abre perfectamente en un teléfono real. Los tres eran del andamiaje y no de la app, y conviene tenerlos a la vista antes de volver a tocar el script:

1. El script moría en silencio si el lanzador devolvía un código distinto de cero — sin mensaje ni log, sin forma de saber si la culpa era de la app o de la prueba.
2. `am start` a secas entregaba el intent a la tarea que sobrevive a `install -r`, sin levantar ningún proceso: la prueba medía un arranque que nunca ocurrió. De ahí el `-S`.
3. El tercero era el diálogo de notificaciones, y lo diagnosticó el run del 7 de septiembre de 2026. La versión anterior pide `POST_NOTIFICATIONS` al abrirse, y ese diálogo lo dibuja `com.google.android.permissioncontroller`: `am force-stop` sobre nuestro paquete se lleva la app pero lo deja a él en pie encima de la tarea. En el arranque siguiente el `-S` del punto anterior —que solo cierra el paquete destino— vuelve a encontrar una instancia ajena arriba, y `am start` contesta `TotalTime: 0` sin levantar nada. Ahora el permiso se concede con `pm grant` tras cada instalación desde cero, y `abre()` lee lo que `am start` responde: si dice `Activity not started`, la prueba falla diciendo que la culpa es de ella y no de la app.

El experimento de control se queda: cuando el proceso no queda vivo, la prueba desinstala, instala la misma versión en limpio y lo reintenta, para decir si el problema es *actualizar* o es *esa compilación*. Es lo que en ese run dijo que en limpio sí arrancaba, y con eso la sospecha pasó del APK a la prueba.

Una puerta que detiene publicaciones buenas se acaba ignorando, y una puerta ignorada no protege de nada. Por eso la condición para devolverla a `needs` de `publicar` no fue arreglar los tres, sino **verla pasar en verde contra una versión conocida buena**: el 9 de septiembre de 2026 corrió sobre la 1.0.3 y su paso de emulador duró 158 segundos, que es lo que distingue una prueba que pasó de una que se saltó su propio trabajo.

Al invocarse desde la publicación, el árbol ya es el de la etiqueta que se publica, así que esa etiqueta se excluye al buscar «la anterior» — si no, la prueba instalaría una versión sobre sí misma y no probaría nada.

Existe porque la 1.0.1 se cerraba al abrirse en los teléfonos que venían de la 1.0.0, y las 190 pruebas de entonces no podían verlo: todas empiezan con el disco vacío. Ver [modelo de datos](modelo-de-datos.md#las-preferencias-también-son-datos-guardados).

`No compose hierarchies found in the app` tiene dos causas, y ninguna es que la app esté rota. La primera es el diálogo de notificaciones tapando la actividad, y por eso `NavegacionTest` concede el permiso antes de arrancarla. La segunda: si la suite tarda unos minutos, el teléfono puede dormirse a medio camino y la actividad nunca llega a primer plano. Despierta la pantalla antes de correrlas:

```bash
adb shell input keyevent KEYCODE_WAKEUP
```

El diálogo de huella y el de credencial del sistema son UI del sistema operativo: Espresso y Compose no los alcanzan, y probarlos exige UI Automator.

## Integración continua

Siete flujos, todos con **JDK 21**, en [`.github/workflows/`](../.github/workflows):

| Flujo | Cuándo | Qué corre |
|---|---|---|
| `pruebas.yml` | push a `main` y cada PR | `licenseeAndroidRelease`, `testDebugUnitTest` con su cobertura (`koverXmlReportDebug`, `koverHtmlReportDebug`), `lintDebug`, `spotlessCheck`, `assembleDebugAndroidTest`, `assembleRelease`; y del sitio, `npm audit`, el build y que `version.json` siga trayendo lo que lee la app |
| `pruebas-instrumentadas.yml` | PR que tocan la app, lunes, y a mano | La suite de interfaz sobre un emulador; no bloquea la fusión |
| `dependabot.yml` | cada PR de Dependabot | Activa el auto-merge en los parches y las menores |
| `actualizacion.yml` | al etiquetar, lunes, y a mano | Instala la versión nueva sobre la anterior y comprueba que abre |
| `publicacion.yml` | tag `vX.Y.Z` | Comprueba la etiqueta contra el CHANGELOG, invoca `pruebas.yml` y `actualizacion.yml`, corre `MigracionesTest` en emulador, firma, atesta y publica el APK con su SBOM |
| `sitio.yml` | `web/**`, `CHANGELOG.md`, o al terminar una publicación | Construye el sitio, comprueba que la app aceptaría su `version.json` y lo publica en GitHub Pages |
| `codeql.yml` | push a `main`, cada PR y los lunes | Análisis estático de seguridad del código Kotlin, del JavaScript del sitio y de los propios flujos |
| `dependencias.yml` | push a `main` que toque Gradle, y a mano | Envía a GitHub el grafo real de dependencias de Gradle, para que lleguen sus alertas |

Las acciones van **fijadas por SHA**, con la versión en un comentario (`@<sha> # v4.4.0`). Una etiqueta como `@v4` la puede mover quien controle esa acción, y el job que firma la release corre con las contraseñas del almacén en el entorno: una acción alterada podría llevárselas. [Dependabot](../.github/dependabot.yml) propone cada lunes las versiones nuevas de las acciones, de Gradle y del sitio, así que fijar no significa congelar. El wrapper lleva también `distributionSha256Sum`, para que Gradle compruebe la distribución que descarga.

`publicacion.yml` **invoca** a `pruebas.yml` y a `actualizacion.yml` con `workflow_call` en vez de copiar sus pasos: una etiqueta no puede pasar por una comprobación más floja que un pull request cualquiera. Los dos bloquean la publicación, igual que las migraciones en emulador — si fallan, no se firma nada ni se crea la release.

El job del sitio en `pruebas.yml` y el despliegue de `sitio.yml` comprueban además, con [`comprueba-version-json.sh`](../.github/scripts/comprueba-version-json.sh), que la app aceptaría el `version.json`: `version` como X.Y.Z y `apk` como una descarga de las releases de este repositorio, con las mismas reglas que `DestinosPermitidos.apk`. Es un contrato con cada APK ya instalado, que no se puede corregir desde fuera: si la app lo rechaza, descarta el archivo entero y el aviso de actualización se apaga en todos sin que nada falle. `pruebas.yml` solo ve el que sale sin release; el que lleva los datos de la release de verdad solo existe en `sitio.yml`, y por eso se comprueba también ahí, antes de subirlo.

CodeQL va en la configuración avanzada y no en el *default setup* del repositorio, porque Kotlin hay que compilarlo para analizarlo y aquí se decide cómo. Los dos no conviven: con el *default setup* encendido, GitHub rechaza lo que sube el flujo, así que tiene que estar apagado en *Settings → Code security*.

### Dependencias verificadas

Gradle comprueba el SHA-256 de cada artefacto que descarga —bibliotecas, plugins, sus POM— contra [`gradle/verification-metadata.xml`](../gradle/verification-metadata.xml). Fijar versiones en el catálogo dice *qué* se pide; esto dice que lo que llegó es lo mismo que se revisó. Con un repositorio Maven comprometido, o un artefacto sustituido en el camino, el build falla en vez de meter el cambio en un APK firmado con la llave oficial, que además lee el libro descifrado.

El precio es que **cada cambio de dependencias tiene que traer su metadata**. Los PR de Dependabot no la traen y fallarán con `Dependency verification failed`. Al revisar uno, se regenera en su rama y se empuja junto con el cambio:

```bash
gh pr checkout <número>
bash scripts/actualiza-huellas.sh
git diff gradle/verification-metadata.xml   # solo deben aparecer las versiones del PR
git commit -am "Verifica las dependencias de <lo que suba el PR>" && git push
```

[`scripts/actualiza-huellas.sh`](../scripts/actualiza-huellas.sh) corre las tareas de todos los flujos con `--write-verification-metadata sha256 --refresh-dependencies` y agrega el `aapt2` de Linux (ver abajo). No hace commit: el diff es la revisión.

**Excepción: Kotlin 2.5.** El PR [#67](https://github.com/carlosalbertoxw/ollin-finanzas/pull/67) no se arregla con las huellas: espera a que CodeQL analice esa versión. No hay que tocarlo hasta entonces; ver la [decisión 6](decisiones/0006-kotlin-2-4-por-codeql.md).

**Los parches y las menores se fusionan solos.** [`dependabot.yml`](../.github/workflows/dependabot.yml) activa el auto-merge en esos PR de Dependabot, y GitHub los fusiona cuando pasan los checks que el ruleset exige en `main`: compilar debug y release con las pruebas, el sitio y los tres análisis de CodeQL. Los de Gradle esperan a que se empujen sus huellas; los de las acciones y del sitio entran sin tocarlos. Las versiones mayores se revisan y se fusionan a mano.

Las tareas son las que corren los flujos: si falta una, el flujo que la usa resolverá algo que no está en la lista y fallará. **`--refresh-dependencies` no es opcional.** Sin él, Gradle sirve de la caché local los POM padre y los BOM sin volver a pedirlos, no los apunta, y el runner, que empieza con la caché vacía, falla.

**`aapt2` va aparte.** Es un JAR distinto por sistema operativo (`aapt2-<versión>-windows.jar`, `-linux.jar`…) y Gradle solo apunta el de la máquina que genera la lista, pero los runners son Linux. Cada vez que suba el Android Gradle Plugin hay que agregar el de Linux dentro del `<component name="aapt2">`, comprobando antes que el SHA-1 coincida con el publicado. El script lo hace solo; a mano sería así:

```bash
V=<versión de aapt2 que aparece en la lista>
B=https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/$V
curl -fsSLO "$B/aapt2-$V-linux.jar" && curl -fsSL "$B/aapt2-$V-linux.jar.sha1"; echo
sha1sum aapt2-$V-linux.jar     # tiene que coincidir con la línea anterior
sha256sum aapt2-$V-linux.jar   # este va en <sha256 value="...">
```

Tres sitios corren en `--dependency-verification=lenient`, y solo esos: las pruebas en emulador (el ejecutor de pruebas en dispositivo se descarga solo con un emulador conectado y no está en la lista) y el envío del grafo de dependencias (la acción inyecta su propio plugin). Ninguno produce nada que se publique; lo que se firma sigue verificado en estricto.

Cuando CI falla, el reporte HTML de pruebas y el de lint quedan como artefacto del run durante 14 días — se leen mucho mejor que el rastro de la consola.

Lo mismo que corre allá corre aquí:

```bash
./gradlew spotlessCheck licenseeAndroidRelease testDebugUnitTest koverHtmlReportDebug lintDebug assembleDebugAndroidTest assembleRelease
```

El proceso completo de publicar una versión está en [publicación](publicacion.md).

## El sitio

En [`web/`](../web): Vite sin framework, cuatro archivos de fuente y ninguna dependencia en tiempo de ejecución. Pide Node 22.12 o superior —lo declaran `engines` en `package.json` y `web/.nvmrc`, y es la versión de CI—; con una anterior Vite se niega a arrancar.

```bash
npm --prefix web ci
npm --prefix web run dev      # http://localhost:5173/ollin-finanzas/
npm --prefix web run build
```

`public/version.json` y `src/version.js` los genera el build desde `CHANGELOG.md` y están en `.gitignore`: son derivados, no fuentes. Detalles en [el sitio](sitio.md).

## Convenciones del código

- **Todo en español**: nombres de clases, funciones, variables y comentarios. Los nombres de prueba van en backticks y en prosa (`` `el modo compacto emite exactamente ocho columnas` ``) — salvo en `androidTest`, donde van en camelCase porque los espacios solo son legales desde la API 30.
- **Los comentarios explican el porqué, no el qué.** Si una decisión tiene una alternativa obvia que se descartó, el comentario dice por qué se descartó.
- **Sin acentos en los comentarios**; el texto que ve el usuario sí va acentuado, igual que en Ollin Actividades. La excepción son los nombres de hoja, los encabezados de columna y los alias del `.xlsx`, y los valores que se guardan tal cual —como `(sin descripcion)`—: esos son el formato del archivo o datos, no copy, y cambiarlos rompería la reimportación de libros ya exportados. Las etiquetas de los tipos sí llevan acento: se comparan con `normalizaClave`, que ignora las tildes, así que un libro viejo se sigue leyendo.
- **`.editorconfig` fija el estilo**: LF, UTF-8, cuatro espacios, 100 columnas en Kotlin y sin imports con comodín.
- **ktlint lo vigila**, a través de [Spotless](../build.gradle.kts), con el estilo de IntelliJ (`ktlint_code_style = intellij_idea`, el oficial de Kotlin) y todas sus reglas: sangría, orden de imports, espacios, acomodo de líneas y largo de línea. `spotlessCheck` corre en `pruebas.yml`, así que un cambio con otro formato no entra; `./gradlew spotlessApply` lo deja como debe. Es el mismo estilo y la misma herramienta que en Ollin Actividades. Spotless y no el plugin de ktlint para Gradle porque revisa también los `*.gradle.kts` y no depende de los source sets del plugin de Kotlin, que desde AGP 9 ya no se aplica. **No hay baseline**: CI falla con la primera infracción. La única excepción es [`XlsxEscritor`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/excel/XlsxEscritor.kt), que la declara en su cabecera con `@file:Suppress("ktlint:standard:max-line-length")`: sus partes OOXML van tal cual las define la norma, y partir esas URLs las haría ilegibles. Una línea que solo contiene una cadena tampoco cuenta, así que un texto largo se pone en su propio renglón en vez de partirse a mitad de frase.
- **Una pantalla por archivo**, con sus composables privados; su ViewModel y los modelos de estado que publica van al lado, en `XxxVm.kt`.
- **La escritura pasa por el repositorio.** Las pantallas no tocan los DAO.
- **Los importes son centavos en `Long`**, nunca decimales flotantes.
- **Los mensajes al usuario son los mismos en Ollin Actividades y en Ollin Finanzas**, y se eligen por lo que está en juego:
  - **Deshacer en un snackbar** para lo que se hace de un toque y se revierte sin perder nada —cumplir o descartar un pago—: la acción ocurre en el acto y el aviso de abajo ofrece «Deshacer».
  - **Un diálogo que pregunta antes** solo cuando el control cae justo donde va el pulgar y el error borraría algo sin que nadie se entere —deshacer un hábito ya marcado— o cuando la acción no tiene vuelta, como borrar o reemplazar al importar.
  - **Los errores van en rojo** (`MaterialTheme.colorScheme.error`) y dicen qué hacer, no qué excepción saltó.
  - **Los permisos se piden en contexto**, en el gesto que los necesita —encender un aviso, guardar algo que va a avisar—, nunca al abrir la app. Si el sistema los niega, *Ajustes* lo dice y ofrece el atajo para arreglarlo ([`PermisoAvisos.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/ui/PermisoAvisos.kt)).
  - **Las esperas del PIN se cuentan en el botón** («Espera 15 s»), con el campo apagado mientras corren.
- Las cadenas visibles están en el código, no en `strings.xml`: la app es monolingüe por diseño. En `strings.xml` solo viven el nombre, el lema y los textos del canal de notificaciones.

## Añadir una pantalla

1. Crea en `ui/screens/` la pantalla (`XxxPantalla.kt`) y su ViewModel (`XxxVm.kt`).
2. Declara la ruta en [`ui/nav/Destinos.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/ui/nav/Destinos.kt) (`Destino` si es pestaña, `Rutas` si cuelga de una).
3. Regístrala en el `NavHost` de [`ui/OllinRaiz.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/ui/OllinRaiz.kt).
4. Si la ruta lleva argumentos, agrégalos con `navArgument` y su `defaultValue`; el patrón de la app es usar `0L` como "sin valor" y filtrarlo con `takeIf { it > 0L }`.

## Añadir un tutorial

Agrega una entrada a `TUTORIALES` en [`ui/screens/TutorialesPantalla.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/ui/screens/TutorialesPantalla.kt), con su clave, resumen, pasos y, si lo hay, el truco: lo que casi nadie descubre solo y evita el error más común del tema.

Los pasos son texto plano y no capturas de pantalla a propósito: una captura envejece con el primer cambio de la interfaz y después miente, mientras que el orden de los pasos sigue siendo cierto.

## Cambiar el esquema de la base

Cuatro pasos —cambiar las entidades, subir `VERSION_BASE`, compilar para que KSP exporte el `N.json`, y escribir la migración— explicados con su ejemplo en [modelo de datos](modelo-de-datos.md#migraciones). `EsquemaDeBaseTest` falla en CI si falta cualquiera de los cuatro.
