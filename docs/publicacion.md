# Publicación

Publicar una versión de Ollin Finanzas es empujar una etiqueta. Todo lo demás lo hace [`publicacion.yml`](../.github/workflows/publicacion.yml).

```bash
git tag -a v1.1.0 -m "Ollin Finanzas 1.1.0"
git push origin v1.1.0
```

A partir de ahí: se comprueba que la etiqueta coincide con lo que encabeza el `CHANGELOG`, se pasan las pruebas, se compila el APK firmado, se crea la release con las notas de esa versión y se lanza el despliegue del [sitio](sitio.md) para que anuncie la descarga nueva.

Ese último despliegue se lanza sobre `main` con `gh workflow run` y corre aparte, así que el flujo de publicación termina sin esperarlo. Es a propósito: el entorno `github-pages` solo admite despliegues desde la rama por omisión, y además el contenido del sitio debe salir de `main` y no del árbol al que apunte una etiqueta. Ver [el sitio](sitio.md#siempre-desde-main-nunca-desde-la-etiqueta).

## El CHANGELOG manda

No hay ningún número de versión escrito a mano en el proyecto. [`app/build.gradle.kts`](../app/build.gradle.kts) lee el primer encabezado `## [x.y.z]` de [`CHANGELOG.md`](../CHANGELOG.md) y de ahí saca las dos cosas:

- **`versionName`** es ese número tal cual.
- **`versionCode`** se deriva con tres huecos de dos cifras: `1.2.3` → `10203`. Crece solo, ordena igual que el semver y nunca hay que acordarse de subirlo aparte. Da margen hasta 99 versiones menores y 99 parches, y el flujo de publicación rechaza una etiqueta que pase de ahí: una `1.100.0` daría el mismo código que la `2.0.0`.

Un número escrito a mano en el build se olvida: se publica la 1.2.0 con el build todavía en 1.1.0, y quien instala el APK ve una versión que no corresponde a las notas que leyó. Con el historial como única fuente, subir la versión y explicar por qué son el mismo gesto.

**El flujo se niega a publicar una etiqueta que no encabece el `CHANGELOG`.** No es burocracia: si la etiqueta dijera `v1.2.0` y el archivo encabezara con `1.1.0`, el APK saldría marcado como 1.1.0 dentro de una release llamada 1.2.0. Es la confusión más cara posible, porque se descubre meses después mirando un teléfono.

### Preparar una versión

1. Renombrar `## [Sin publicar]` a `## [1.1.0] - 2026-09-20` y abrir una sección `## [Sin publicar]` vacía encima.
2. Actualizar las referencias de enlace del final del archivo.
3. Empujar a `main` y esperar a que pase [`pruebas.yml`](../.github/workflows/pruebas.yml).
4. Etiquetar.

## Los secretos

El flujo necesita cuatro, y van como secretos del environment `release`, **no** del repositorio. El job que firma declara `environment: release`; si los secretos siguieran en el repositorio, esa línea no protegería nada, porque cualquier flujo de cualquier rama podría leerlos:

1. En *Settings → Environments → release*, agrega los cuatro como secretos del environment.
2. En *Deployment branches and tags*, limita el environment a los tags `v*`.
3. Borra los cuatro de los secretos del repositorio.

Así las contraseñas del almacén solo existen para el job que firma y solo cuando corre sobre una etiqueta: ningún otro flujo —ni un pull request que modifique un workflow— puede leerlas. Si se quiere un paso más, *Required reviewers* obliga a aprobar a mano cada publicación antes de que el job vea los secretos.

| Secreto | Qué es |
|---|---|
| `OLLIN_FINANZAS_KEYSTORE_BASE64` | El `.jks` completo, codificado en base64 |
| `OLLIN_FINANZAS_STORE_PASSWORD` | Contraseña del almacén |
| `OLLIN_FINANZAS_KEY_ALIAS` | `ollin-finanzas` |
| `OLLIN_FINANZAS_KEY_PASSWORD` | Contraseña de la clave |

El almacén viaja en base64 porque un secreto de Actions es texto y un `.jks` es binario:

```bash
base64 -w 0 ollin-finanzas-release.jks > almacen.b64
```

Se pega el contenido de `almacen.b64` y **se borra el archivo**. En el runner se restaura en `$RUNNER_TEMP`, fuera del árbol de trabajo, para que no pueda acabar dentro de un artefacto por descuido.

Los nombres llevan la app completa y no un `OLLIN_` a secas: Ollin Actividades se publica aparte y con su propio almacén, y unos nombres genéricos harían que cada app tomara la llave de la otra sin avisar.

### Sin secretos no se publica

Compilando en local, la ausencia de credenciales **no** falla la compilación: sale `app-release-unsigned.apk` y sigue adelante. Es a propósito, para que quien solo quiere comprobar que R8 no rompió nada no necesite el almacén.

En el flujo de publicación eso sería un desastre silencioso —una release con un APK que no se puede instalar—, así que hay tres redes.

**Antes de compilar** se comprueban los cuatro secretos juntos y se listan todos los que falten de una vez, para arreglarlos en un viaje. Un secreto ausente en Actions es la cadena vacía, no un error: si se deja pasar, la compilación tarda dos minutos en morir dentro de AGP con un `NullPointerException` que no nombra el secreto ni dice que falte uno.

En el mismo paso se abre el almacén con `keytool` para comprobar que el base64 corresponde a un `.jks` de verdad, que la contraseña lo abre y que el alias existe. Tarda un segundo y ahorra los dos minutos que R8 necesita para llegar al momento de firmar y descubrirlo. La contraseña va por `-storepass:env`, nunca por la línea de comandos.

**Después de compilar** se pasa `apksigner verify --print-certs` sobre el APK, antes de crear la release, y la huella SHA-256 del certificado se compara con la que publica el [README](../README.md#comprobar-que-el-apk-es-el-bueno). Firmado no basta: tiene que ser con *la* llave. Un almacén equivocado en los secretos produciría un APK que se instala limpio en un teléfono nuevo y que no puede actualizar a nadie que ya tenga la app. Si las huellas no coinciden, no se publica.

La misma huella se agrega al final de las notas de la release, para que quien descarga pueda compararla por un camino distinto del sitio.

## Qué se publica

El **APK**, su **SBOM**, un `checksums.txt` con el SHA-256 de los dos, y dos **atestaciones**.

El SBOM (`ollin-finanzas-x.y.z.cdx.json`, en CycloneDX) es el inventario de lo que viaja dentro de ese APK: sale de `./gradlew :app:cyclonedxDirectBom` en la misma compilación y solo mira `releaseRuntimeClasspath`, así que no trae las bibliotecas de pruebas ni de Gradle. Sirve para el día que aparezca una alerta sobre una biblioteca: dice qué versión exacta llevaba cada release sin tener que reconstruirla.

Las atestaciones las firma Sigstore con la identidad del flujo, mediante [`actions/attest`](https://github.com/actions/attest): una procedencia SLSA que dice de qué commit y de qué workflow salió el APK, y otra que ata el SBOM a ese mismo APK. La firma de Android dice *quién* firmó; la atestación, *cómo* se construyó. Se comprueba con:

```bash
gh attestation verify ollin-finanzas-x.y.z.apk --repo carlosalbertoxw/ollin-finanzas
```

El `.aab` se compila —un fallo de bundling es un fallo igual y conviene verlo— pero no se adjunta: no se instala en ningún teléfono, solo sirve para subirlo a Play, y una descarga que no hace lo que promete confunde a quien llega de fuera. El que se sube a Play es otro y se compila a mano: ver [Google Play](#google-play).

La huella se publica junto al archivo para que cualquiera pueda comprobar que lo que bajó es lo que salió de esa compilación. El [sitio](sitio.md) la repite, pero calculada sobre el archivo ya publicado.

## Qué se comprueba antes

| Comprobación | Dónde | Bloquea |
|---|---|---|
| Etiqueta contra `CHANGELOG` | `publicacion.yml` | Sí |
| Pruebas unitarias, Lint, `assembleRelease` | `pruebas.yml`, invocado tal cual | Sí |
| Actualizar sobre la versión anterior | [`actualizacion.yml`](../.github/workflows/actualizacion.yml), invocado tal cual | Sí |
| `MigracionesTest` en emulador | `publicacion.yml` | Sí |
| Licencias de lo que viaja en el APK | `pruebas.yml` (`licenseeAndroidRelease`) | Sí |
| Huellas de cada dependencia | `gradle/verification-metadata.xml`, en todo build | Sí |
| Suite de interfaz completa | [`pruebas-instrumentadas.yml`](../.github/workflows/pruebas-instrumentadas.yml) | No |

Las pruebas son **el mismo flujo** que corre en cualquier pull request, invocado con `workflow_call` en vez de copiado. Una etiqueta no puede pasar por una comprobación más floja que un cambio cualquiera, y dos copias de los mismos pasos divergen.

Las migraciones bloquean y las de interfaz no. Una migración equivocada deja la app sin abrir en el teléfono de quien actualiza y no hay forma de arreglarlo desde fuera; las de pantalla dependen de animaciones y relojes, y su intermitencia no puede ser lo que impida publicar una corrección. Esas corren solas los lunes y a mano cuando se ha tocado una pantalla.

La prueba de actualización nació para ese grupo, después de que la 1.0.1 saliera cerrándose al abrirse en los teléfonos que venían de la 1.0.0: instala la versión de la etiqueta anterior, la abre para que escriba sus preferencias, instala la nueva encima y comprueba que sigue abriendo.

Estuvo fuera del 3 al 9 de septiembre de 2026: al ponerla a bloquear dio tres falsos negativos seguidos contra la 1.0.3, una versión que abre perfectamente en un teléfono real, y un trabajo invocado con `uses:` no admite `continue-on-error`, así que dejarla dentro sin bloquear teñía de rojo publicaciones que habían salido bien. Los tres eran fallos del andamiaje; arreglados, volvió a `needs` el día que se la vio pasar en verde contra la 1.0.3. Ver [desarrollo](desarrollo.md#la-prueba-de-actualización).

El esquema sigue en su versión inicial, así que [`MigracionesTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/db/MigracionesTest.kt) por ahora solo comprueba que `1.json` describe una base que Room acepta. Está en la publicación desde antes de la primera `Migration` para que esa no pueda llegar a una release sin pasar por él; [`EsquemaDeBaseTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/EsquemaDeBaseTest.kt) vigila además en la JVM que la cadena no tenga huecos. Ver [modelo de datos](modelo-de-datos.md#migraciones).

## Cuando algo sale mal

### Una versión publicada con un error

Android no permite instalar una versión anterior encima de una más nueva: un `versionCode` menor se rechaza. No hay vuelta atrás; hay vuelta adelante.

1. Marca la release mala como *pre-release* en GitHub, para que deje de ser la «última». Con eso `sitio.yml`, relanzado a mano, vuelve a anunciar la anterior a quien no haya actualizado.
2. Corrige en `main`, agrega la entrada en `[Sin publicar]`, renómbrala a la versión de parche siguiente y etiqueta. El flujo normal hace el resto, y quien ya instaló la mala recibe el aviso de la nueva al día siguiente.
3. No borres la release mala: quien la tiene instalada necesita poder leer qué traía.

### La llave de firma, filtrada

Quien tenga el `.jks` y sus contraseñas puede publicar una «actualización» que todos los teléfonos aceptarían. No se puede revocar: Android no consulta listas de revocación para apps instaladas fuera de Play.

1. Borra en el acto los cuatro secretos de GitHub y revisa en *Actions* qué corrió en los últimos días.
2. Avisa en el sitio y en el README: que nadie instale nada que no venga de las releases de este repositorio, y que comparen la huella.
3. Rota la llave con el linaje de la firma v3 (abajo). Es la salida menos dolorosa, pero no es completa: solo la entienden Android 9 y posteriores, y la llave vieja sigue sirviendo contra los teléfonos que no hayan instalado la versión rotada.
4. Si la rotación no basta —teléfonos con Android 8, o una filtración que ya se explotó—, la salida de fondo es una llave nueva sin linaje, y con ella otro `applicationId`: para Android sería otra app. La gente tendría que exportar su libro, instalar la nueva e importarlo. Escríbelo como versión con su propia entrada en el CHANGELOG, explicando el porqué.

#### Rotar la llave

La compilación ya firma con v3 (`enableV3Signing`), que admite un *linaje*: la llave vieja firma una prueba de que la nueva la sucede, y Android 9 (API 28) en adelante acepta como actualización un APK firmado con la nueva. Rotar exige **tener** la llave vieja; si se perdió, no hay linaje posible.

```bash
apksigner rotate --out linaje.bin \
  --old-signer --ks ollin-finanzas-release.jks --ks-key-alias ollin-finanzas --set-rollback false \
  --new-signer --ks ollin-finanzas-release-2.jks --ks-key-alias ollin-finanzas
apksigner lineage --in linaje.bin --print-certs
```

Las banderas de capacidad (`--set-rollback`, `--set-installed-data`…) se aplican al firmante que las precede. Quitarle a la llave vieja el *rollback* es lo que se quiere si se filtró, para que no pueda volver a firmar actualizaciones que se acepten encima de la rotada; `lineage --print-certs` muestra con qué capacidades quedó cada una.

Después, la versión siguiente se firma con la llave nueva y el linaje (`apksigner sign --lineage linaje.bin …` sobre el APK sin firmar; el flujo de publicación tendría que cambiar para hacerlo), y se actualizan la huella del README y los secretos del environment. El `minSdk` es 26, así que los teléfonos con Android 8 no entienden el linaje y se quedarían sin actualizaciones: para ellos solo queda el camino del punto 4.

Ensáyalo con un almacén de prueba antes de necesitarlo de verdad: el día que haga falta no es el día para aprender las banderas de `apksigner`.

### La llave de firma, perdida

Sin el `.jks` no se puede volver a publicar una actualización de esta app. Es el mismo final que una llave filtrada —otra app, exportar e importar—, sin la urgencia. Por eso debe haber **una copia del almacén y de sus contraseñas fuera de este equipo**, en un gestor de contraseñas o en un medio cifrado sin conexión. El secreto de Actions no sirve de respaldo: GitHub no deja leerlo.

## La identidad de la app

El `applicationId` y el `namespace` son `com.carlosalbertoxw.ollin.finanzas`, y el código fuente vive bajo ese mismo paquete.

Lleva el dominio de quien publica y no un `mx.ollin` a secas: `mx.ollin` no está respaldado por ningún dominio registrado, y el `applicationId` es un identificador global —quien registre `ollin.mx` antes podría reclamarlo—. `com.carlosalbertoxw` sí es un espacio propio, y deja sitio para que Ollin Actividades cuelgue del mismo tronco sin colisionar.

**Ya publicada, esta cadena no se puede cambiar.** Para Android una app con otro `applicationId` es otra app: no actualiza a la instalada, sino que se instala al lado, y el libro de la primera se queda donde estaba, cifrada con una llave del Keystore que la nueva no puede leer.

## Por qué hace falta firmar

Android no instala un APK sin firma, y la firma es lo que ata una actualización a la app que ya está instalada: una versión firmada con otra llave es, para el sistema, una app distinta, y se niega a actualizar. **No hay forma de recuperar un almacén de claves perdido**; la única salida sería publicar con otro `applicationId` y pedirle a cada persona que reinstale desde cero, perdiendo su libro.

Guarda el `.jks` y sus contraseñas en un gestor de contraseñas o en una copia fuera de este equipo. No entran al repositorio: `.gitignore` bloquea `*.jks`, `*.keystore` y `keystore.properties` precisamente porque con ellos cualquiera puede publicar una actualización falsa que Android instalaría sin protestar.

### Crear el almacén

Una sola vez, en la raíz del proyecto:

```bash
"$HOME/.jdks/jbr-21.0.11/bin/keytool" -genkeypair -v -keystore ollin-finanzas-release.jks -alias ollin-finanzas -keyalg RSA -keysize 4096 -validity 10000
```

Los 10 000 días (unos 27 años) son la recomendación de Google: una llave vencida deja de servir para publicar actualizaciones.

**El nombre lleva la app completa, no solo `ollin`.** Ollin Finanzas y Ollin Actividades son dos aplicaciones distintas, cada una con su `applicationId` y su propio almacén. Un archivo `ollin-release.jks` no dice a cuál pertenece, y confundirlos al firmar no se nota hasta que la actualización se niega a instalarse. **Nunca firmes las dos apps con el mismo almacén:** una llave comprometida se llevaría las dos por delante, y rotarla deja fuera a los teléfonos con Android 8 (ver [rotar la llave](#rotar-la-llave)).

## Publicar a mano

Sigue funcionando, para una emergencia o para probar el artefacto de release en un teléfono:

```bash
cp keystore.properties.example keystore.properties   # y rellenarlo
./gradlew assembleRelease
```

Queda en `app/build/outputs/apk/release/app-release.apk`. Para saber con qué llave se va a firmar antes de compilar nada, sin escribir ninguna contraseña:

```bash
./gradlew :app:signingReport
```

Y para comprobar la firma de un APK ya construido:

```bash
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## Google Play

La copia de Play no es la del sitio: sale **sin el aviso de versiones y sin el permiso de internet**. Play no deja que una app instalada desde ahí mande a bajar su APK de otro lado, y allí la tienda ya avisa y actualiza sola. Se elige con la propiedad `ollin.canal` de [`app/build.gradle.kts`](../app/build.gradle.kts); sin ella todo se compila como siempre, así que los flujos de CI no cambian.

```bash
./gradlew :app:aabParaPlay -Pollin.canal=play
```

Queda en `app/build/outputs/play/ollin-finanzas-x.y.z-play.aab`, firmado con la misma llave que el APK. **No se sube el de `outputs/bundle/release/`**: ese lleva el aviso de versiones. Sin `-Pollin.canal=play` o sin el almacén de claves, la tarea falla antes de compilar nada.

- **La llave.** Al dar de alta la app en Play Console, en *Play App Signing* hay que subir la llave propia (*Use a different key* → *Export and upload a key from Java keystore*) en vez de dejar que Google genere una. Con la misma llave en los dos lados, quien instaló el APK del sitio puede pasar a la versión de Play, y al revés, sin desinstalar ni perder la base. Si Google firmara con la suya, Android rechazaría esa actualización por firma distinta. Ya se hizo el 2026-10-18; si hubiera que repetirlo, `pepk.jar` falla con `NoSuchAlgorithmException: RSA/NONE/OAEPWithSHA1AndMGF1Padding` porque trae BouncyCastle sin registrarlo. Se arregla con un archivo de una línea, `security.provider.14=org.bouncycastle.jce.provider.BouncyCastleProvider`, pasado como `-Djava.security.properties=<archivo>` a un OpenJDK como el JBR: el JDK de Oracle rechaza proveedores sin firmar.
- **El `versionCode`** es el mismo en los dos canales, porque sale del CHANGELOG. Play no acepta el mismo dos veces, así que cada subida necesita una versión publicada nueva.
- **Seguridad de los datos.** Sin permiso de internet no hay nada que pueda salir del teléfono: en el formulario de la tienda la respuesta es que la app no recopila ni comparte datos.
- **Contenido de la app** (lo que se declaró en *Política y programas → Contenido de la app*):
  - **Política de privacidad:** <https://carlosalbertoxw.com/ollin-finanzas/privacidad/>, en [`web/privacidad/index.html`](../web/privacidad/index.html).
  - **Clasificación de contenido:** categoría *Utilidad, productividad, comunicación u otro*, y *no* a todo el cuestionario: sin violencia, sin interacción entre usuarios, sin ubicación, sin compras.
  - **Seguridad de los datos:** no recopila ni comparte datos.
  - **Apps gubernamentales:** no.
  - **Funciones financieras:** ninguna. La app solo registra lo que se anota: no mueve dinero, no se conecta a bancos, no presta, no invierte ni aconseja.
  - **Apps de salud:** ninguna función de salud.
  - **Estado de comerciante (UE):** no comerciante: proyecto personal, gratuito, sin anuncios, compras ni ingresos. Si eso cambia, hay que actualizarlo.

- Se compila a mano y no en `publicacion.yml`: subirla sola pediría una cuenta de servicio de Play Console como un secreto más, y por ahora se sube desde el navegador.
- **La ficha de la tienda.** Los textos, el ícono y la imagen destacada están en [`fastlane/metadata/android/es-419/`](../fastlane/metadata/android/es-419/), con la estructura que entienden Play y F-Droid, y se copian a mano en *Ficha de Play Store principal*. El ícono y la destacada se regeneran con [`fastlane/fuentes/genera.sh`](../fastlane/fuentes/genera.sh) (Chrome y Pillow) a partir de los mismos trazos del ícono de la app. Las capturas salen del teléfono con datos inventados, nunca los propios: `./gradlew :app:connectedDebugAndroidTest -Pollin.canal=play -Pandroid.testInstrumentationRunnerArguments.class=com.carlosalbertoxw.ollin.finanzas.muestra.DatosDeMuestra -Pandroid.testInstrumentationRunnerArguments.muestra=si -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` vacía la app `.debug` y la llena con [`DatosDeMuestra`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/muestra/DatosDeMuestra.kt) (sin `muestra=si` la suite pasa de largo y no borra nada). Luego `adb exec-out screencap -p` en cada pantalla, sin candado —con candado la ventana es segura y la captura sale negra—, y se recorta la barra de estado y la de navegación: Play no acepta un lado mayor que el doble del otro. Play pide de dos a ocho.

## Qué lleva la compilación de release

- **R8 con `isMinifyEnabled` e `isShrinkResources`.** Las reglas de [`proguard-rules.pro`](../app/proguard-rules.pro) conservan las entidades de Room —para que los nombres de columna no se ofusquen— y las clases de SQLCipher, a las que se llama desde JNI.
- **Solo recursos en español** (`localeFilters`), porque la app es monolingüe.
- **Firma v2 y v3, sin v1.** `minSdk` es 26 y ya entiende v2; firmar también el zip antiguo solo agrega una firma que nadie verifica.

## Antes de etiquetar

- Que `main` esté verde.
- Revisar que la última corrida de [`pruebas-instrumentadas.yml`](../.github/workflows/pruebas-instrumentadas.yml) esté en verde: corre sola en cada PR que toca la app, pero no bloquea la fusión.
- Instalar el APK de release en un teléfono y abrirlo: R8 puede romper cosas que la compilación de depuración no enseña. Lo que más riesgo corre es que la base abra, por SQLCipher y Room.
- Si hay migración nueva, instalar **encima** de la versión anterior con datos dentro, no sobre una instalación limpia. Es el único camino que recorre la gente y el único que el emulador no reproduce del todo.
- Dejar el `CHANGELOG` como quedará publicado: ese texto es el cuerpo de la release y lo que la app enseña en *Acerca de*.
