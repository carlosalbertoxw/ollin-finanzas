# Modelo de datos

Room sobre SQLite cifrado. Siete tablas, versión de esquema **2** y esquemas exportados en `app/schemas/`, que se versionan en git.

Las entidades de Room son también el modelo de dominio: [`Entidades.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/Entidades.kt).

## Tablas

### `cuenta`

Dónde está el dinero. Índice único por `nombre`.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | Long | Autogenerado |
| `nombre` | String | Único |
| `tipo` | `TipoCuenta` | Decide si el saldo es liquidez, deuda o patrimonio no líquido. Es copia de la `base` de su tipo propio |
| `tipoDeCuentaId` | Long? | El [tipo propio](#tipo_cuenta) en que se agrupa. Llave foránea con `SET NULL`; solo es nula entre la migración de la versión 1 y el arranque que se lo asigna |
| `medioPorDefecto` | `Medio` | Medio sugerido al capturar. Evita marcar la cartera como electrónica |
| `soloElectronico` | Boolean | Por esta cuenta no puede pasar dinero en mano |
| `limiteCentavos` | Long? | Solo tarjetas; permite mostrar el % de uso |
| `incluirEnPatrimonio` | Boolean | Apagado, la cuenta se registra pero no suma en ninguna cifra agregada |
| `archivada`, `orden`, `colorHex`, `notas` | | |

`soloElectronico` es una regla **de la cuenta y no del tipo**: una tarjeta no se cobra en efectivo, pero un préstamo familiar registrado con el mismo tipo sí puede recibir dinero en mano.

`incluirEnPatrimonio` existe para el dinero que pasa por tus manos sin ser tuyo: se sigue registrando, pero no infla el patrimonio ni los meses de colchón.

### `tipo_cuenta`

Los tipos de cuenta propios: "Tarjetas", "Afore", "Cuentas de la empresa". Agrupan las cuentas en la pantalla de Cuentas y en el Balance del `.xlsx` con el nombre que les pongas. Índice único por `nombre`.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | Long | Autogenerado |
| `nombre` | String | Único |
| `base` | `TipoCuenta` | Con cuál de los seis de fábrica se comporta |
| `orden` | Int | |

**Un tipo propio no inventa reglas.** Cada uno se comporta como una de las seis naturalezas de `TipoCuenta`, y de esa sale todo: si su saldo es liquidez o deuda, si captura en efectivo, si recibe compras de patrimonio, si admite ajustes de valor. Así ningún cálculo se encuentra con un tipo que no sabe tratar.

`cuenta.tipo` repite la base de su tipo a propósito: todos los cálculos y consultas ya leen esa columna, y unirla con `tipo_cuenta` en cada uno solo agregaría joins. El precio es mantenerlas iguales, y lo paga el repositorio en dos lugares: `guardaCuenta` le pone a la cuenta la base de su tipo, y `guardaTipoDeCuenta`, al cambiarle la base a un tipo, se la cambia a todas sus cuentas en la misma transacción (y si la base nueva es efectivo, además pasan a capturar en efectivo).

Los seis de fábrica son renglones como cualquier otro: se renombran y se borran. Un tipo solo se borra si ya no agrupa ninguna cuenta. Si alguna vez una cuenta necesita una naturaleza de la que ya no queda tipo —al importar, por ejemplo—, [`TiposDeCuenta`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/TiposDeCuenta.kt) crea uno con el nombre de esa naturaleza. Esa clase es la única que decide el tipo de una cuenta nueva: la usan el arranque, el repositorio y la importación.

### `categoria`

Con qué se clasifica el movimiento. Índice único por (`nombre`, `padreId`).

| Columna | Notas |
|---|---|
| `padreId` | FK a la misma tabla, `SET NULL` al borrar. `null` = categoría raíz |
| `tipo` | `GASTO`, `INGRESO`, `PATRIMONIO`, `TRASPASO` |
| `esencial` | Distingue lo que no puedes dejar de pagar de lo que sí |
| `colorHex`, `archivada`, `orden` | |

Un solo nivel de anidamiento: padre e hija bastan para el análisis, y un árbol profundo obliga a decidir en cada consulta hasta dónde subir.

El tipo `PATRIMONIO` es lo que separa el consumo real de la compra de bienes. Ver [movimientos](movimientos.md#gasto-contra-patrimonio).

Una instalación nueva arranca con seis cuentas y un catálogo de categorías deliberadamente genéricas ([`Semilla.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/Semilla.kt)): describen la naturaleza del rubro, no un banco ni una persona concretos. Están para renombrarse.

### `movimiento`

El libro. Es la única tabla que crece con el uso diario. Índices en `fecha`, `cuentaId`, `categoriaId`, `grupoTransferencia` y `compromisoId`.

| Columna | Notas |
|---|---|
| `fecha` | Día local, guardado como día epoch |
| `importeCentavos` | Centavos **con signo**: negativo sale, positivo entra |
| `cuentaId` | FK con `RESTRICT`: no puede quedar un movimiento sin cuenta |
| `categoriaId` | FK con `SET NULL` |
| `descripcion` | El detalle libre. Complementa a la categoría, no la sustituye |
| `medio` | `EFECTIVO` o `ELECTRONICO` |
| `tipo` | Uno de los seis `TipoMovimiento` |
| `contraparte` | Se deriva del tipo, no se captura |
| `grupoTransferencia` | Une las dos patas de una transferencia; ambas comparten el mismo uuid |
| `compromisoId` | El compromiso que originó el pago, si vino de ahí |
| `nota`, `creadoEn`, `actualizadoEn` | |

### `presupuesto`

Meta por categoría y mes. Índice único por (`categoriaId`, `anio`, `mes`); FK a `categoria` con `CASCADE`.

`montoCentavos` es **siempre positivo**: es un tope de gasto o una meta de ingreso, y compararlo contra el valor absoluto del real evita razonar sobre dos signos a la vez.

### `compromiso`

Lo que ya está comprometido y todavía no se paga.

| Columna | Notas |
|---|---|
| `nombre` | |
| `cuentaId`, `categoriaId` | Admiten nulo: un compromiso puede existir antes de decidirlos |
| `montoCentavos` | Importe de cada pago, positivo |
| `periodicidad` | `UNICO`, `SEMANAL`, `QUINCENAL`, `MENSUAL`, `BIMESTRAL`, `TRIMESTRAL`, `SEMESTRAL`, `ANUAL` |
| `fechaPrimerPago` | El próximo pago se calcula desde aquí, no se guarda |
| `totalPagos` | `null` = indefinido (una suscripción). Un MSI sí tiene número de pagos; un `UNICO` se guarda con uno |
| `pagosRealizados`, `pagosDescartados` | Los dos contadores que mueven el plan |
| `activo`, `avisarDiasAntes`, `notas` | |

El próximo pago es `fechaPrimerPago` más `(pagosRealizados + pagosDescartados)` periodos. Al derivarlo, avanzar el plan es incrementar un contador y no reescribir una fecha que podría quedar desfasada.

**La periodicidad mide en días o en meses, nunca en los dos.** `SEMANAL` y `QUINCENAL` avanzan sumando días; de `MENSUAL` en adelante se suman meses. No se pueden unificar sin mentir: sumar 30 días no es sumar un mes —el plan se correría un día en cada febrero— y "medio mes" no es una cantidad de meses que exista. Nadie lee `dias` ni `meses` por su cuenta: se avanza con `Periodicidad.avanza`, se retrocede con `retrocede` y se lee con `cada`. `equivalenteMensual` es lo que permite sumar cadencias distintas en una sola cifra mensual.

**`UNICO` es la única sin paso**, y por eso `esUnico` la distingue: no se repite, así que `avanza` devuelve el ancla intacta, `vecesPorAnio` es cero y no entra en la carga fija mensual. Se modela como un plan de un solo pago —`totalPagos = 1`— para que lo cierre el mismo contador que cierra un MSI en su última mensualidad. Descartarlo también lo cierra: sin siguiente pago al que correrse, un descarte lo dejaría pendiente para siempre en la misma fecha.

### `mapeo_descripcion`

Traduce una descripción a su categoría. Es lo que permite que un libro con puras etiquetas planas entre ya clasificado. Índice único por `clave`.

| Columna | Notas |
|---|---|
| `clave` | Descripción normalizada (sin acentos, minúsculas) |
| `categoriaId` | |
| `generadoPorSistema` | Falso cuando es del usuario —aprendida al capturar o escrita en Reglas—; así no la pisa una resiembra |

La clave puede llevar sufijo `|ENTRADA` o `|SALIDA` cuando la misma descripción significa cosas distintas según la dirección: los intereses son ingreso cuando entran y comisión del banco cuando salen. [`ClaveRegla`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/domain/model/Reglas.kt) la lee y la arma por partes, y `categoriaPara` resuelve en el mismo orden en todos lados: primero la regla de ese sentido, luego la que vale para los dos.

El mapeo se alimenta de cuatro fuentes: cada categoría hoja se mapea a sí misma por nombre, los alias explícitos de `Semilla.ALIAS_DESCRIPCION`, lo que aprende el repositorio cada vez que eliges una categoría para una descripción, y lo que escribes a mano en **Ajustes → Reglas de categoría** (también desde Categorías). Esa pantalla muestra la tabla entera y deja crear, corregir y borrar cada regla; guardar una a mano la marca como del usuario.

Se usa en tres lugares: al **capturar** —escribir la descripción elige la categoría mientras no hayas elegido una tú—, al **importar** un `.xlsx` y al **reparar** movimientos sin categoría desde Salud de los datos.

## El dinero y las fechas

**Todo importe es un `Long` de centavos.** En punto flotante un saldo que debería ser cero queda en `999.999999999996`; con enteros el cero es cero y las conciliaciones cuadran. La conversión a decimal solo ocurre al formatear o al escribir la hoja de cálculo ([`Dinero`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/domain/model/Dinero.kt)).

**La fecha se guarda como día epoch**, un entero ordenable y sin zona horaria de por medio ([`Convertidores.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/Convertidores.kt)). Las consultas que agrupan por mes lo reconstruyen con `strftime('%Y-%m', fecha * 86400, 'unixepoch')`.

Los enums viajan a SQLite por nombre, no por ordinal: reordenar el enum no debe cambiar el significado de lo ya guardado.

## Invariantes que impone el repositorio

Toda escritura pasa por [`FinanzasRepositorio`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/repo/FinanzasRepositorio.kt):

- **La contraparte siempre se deriva del tipo.** No se recibe de la interfaz.
- **Una transferencia se captura una vez y produce sus dos patas** unidas por el mismo grupo. Al editarla no se actualizan: se borran y se vuelven a escribir dentro de una sola transacción, así el par siempre nace completo aunque lo que hubiera fuera una pata suelta.
- **Borrar una pata borra la otra.** Media transferencia no es un estado válido.
- **El origen y el destino no pueden ser la misma cuenta**, y el importe se captura en positivo.
- **Cada categoría elegida se aprende**: se guarda el par descripción → categoría en `mapeo_descripcion`, salvo en transferencias.
- **El compromiso solo avanza cuando el usuario lo decide.** Guardar un movimiento ligado a un compromiso no sube el contador: cumplir o descartar el pago es un gesto explícito en la lista de compromisos, porque el cargo puede llegar por fuera de la app o no llegar. Cumplir sube `pagosRealizados`; descartar sube `pagosDescartados`. Ambas tienen su inversa (`retrocedeCompromiso`, `restauraPagoCompromiso`) para deshacer el toque.
- **Una reparación de Salud es todo o nada.** [`ReparaDatos`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/domain/usecase/ReparaDatos.kt) no escribe por su cuenta: arma la lista de movimientos corregidos y la manda a `actualizaMovimientos`, que la aplica en una sola transacción. A medias dejaría el libro en un estado que nadie pidió.

### El próximo pago se calcula, no se guarda

`Compromiso` ancla en `fechaPrimerPago` —la fecha del pago número cero, que no se mueve nunca— y expone `proximoPago` sumando hacia adelante `(pagosRealizados + pagosDescartados)` periodicidades. Es la única fórmula: la usan los recordatorios, el tablero, la captura precargada y la hoja de Excel.

El ancla es inmóvil por una razón concreta. `plusMonths` recorta el día al último válido del mes destino y no lo recuerda, así que **encadenar sumas sobre un valor ya recortado arrastra el error**. Si avanzar el plan moviera `fechaPrimerPago`, un plan del 31 de enero pasaría al 28 de febrero y deshacerlo lo devolvería al 28 de enero en vez de al 31: el día se perdería para siempre y cada paso volvería a recortarlo. Calculando siempre desde el ancla, el 31 reaparece en cada mes que lo tiene.

Queda una limitación conocida de las cadencias en meses, anotada en el diálogo de edición: si eliges un próximo pago cuyo día no existe en el mes del ancla (un 31 retrocedido a febrero), el día se recorta. No hay ancla que lo evite —ninguna fecha de febrero más un mes cae en un 31 de marzo—; resolverlo pediría guardar el día de pago aparte del ancla. Las cadencias en días no tienen el problema: restar días es exacto.

## Las preferencias también son datos guardados

La base tiene migraciones, versión de esquema y una prueba que vigila la cadena. DataStore no tiene nada de eso, y es igual de persistente: lo que la app escribió ayer sigue ahí cuando se instala la versión de mañana encima.

**Una clave nunca cambia de tipo.** DataStore guarda el tipo junto al valor, así que pedir como texto algo que se escribió como entero lanza `ClassCastException`. Y no es una preferencia perdida: la lectura ocurre dentro del `Flow` que alimenta el arranque y todas las pantallas, así que la excepción cierra la app — en el teléfono de quien actualiza, nunca en una instalación nueva.

Si el dato cambia de forma, **se estrena nombre** y el viejo se agrega a `Claves.DE_LA_1_0_0` (o a la lista que corresponda) para barrerlo en la siguiente escritura. El nombre viejo queda quemado para siempre.

Por debajo hay una red: las lecturas pasan por `lee()`, que comprueba el tipo en tiempo de ejecución con `as?` y trata como ausente lo que no cuadre. Ojo con la forma de escribirla — envolver la lectura en un `runCatching` **no** funciona: con los genéricos borrados, el `checkcast` no queda dentro de la función sino en el punto donde se usa el valor. Hace falta un parámetro `reified` y un `as?` de verdad.

[`PreferenciasHeredadasTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/PreferenciasHeredadasTest.kt) es la prueba que faltaba: construye las preferencias tal como las dejó una versión anterior y comprueba que se leen sin reventar. Al agregar una clave, agrega también su caso ahí.

## Proyecciones

[`Proyecciones.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/Proyecciones.kt) declara lo que devuelven las consultas con join o agregación. Son de solo lectura: nadie las inserta ni las modifica.

| Proyección | Para qué |
|---|---|
| `SaldoCuenta` | Saldo vivo = suma de todos los movimientos de la cuenta |
| `FlujoMes` | Ingresos, gasto de consumo y compra de patrimonio del mes; de ahí salen el neto y la tasa de ahorro |
| `MovimientoDetallado` | Movimiento + nombre de cuenta, nombre de categoría y tipo de cuenta |
| `RenglonPresupuesto` | Meta contra realidad, con desviación y avance |
| `UsoCategoria` | Cuántos movimientos cuelgan de cada categoría; decide si se puede borrar o solo archivar |

## Migraciones

Al otro lado de cada versión publicada hay un teléfono con un libro de finanzas dentro. Room se niega a abrir una base cuyo esquema no reconoce, así que **cambiar una entidad sin migración deja la app sin arrancar** en el teléfono de quien ya tenía datos — y esos datos están cifrados, de modo que no hay forma de rescatarlos a mano.

| Versión | Cambio |
|---|---|
| 1 | Esquema inicial |
| 2 | `tipo_cuenta` y `cuenta.tipoDeCuentaId`: los tipos de cuenta propios |

La versión vigente es la constante `VERSION_BASE` en [`OllinDatabase.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/OllinDatabase.kt). Vive fuera de la clase a propósito: así una prueba de la JVM puede leerla sin cargar Room ni Android.

### Cómo se agrega una

1. **Cambia las entidades.**
2. **Sube `VERSION_BASE`** a N.
3. **Compila.** KSP escribe `app/schemas/N.json`; agrégalo a git. Es el contrato de esa versión y la referencia contra la que se escribe la migración siguiente.
4. **Escribe la migración** en [`Migraciones.kt`](../app/src/main/java/com/carlosalbertoxw/ollin/finanzas/data/db/Migraciones.kt), comparando el json nuevo contra el anterior para sacar el SQL exacto.

```kotlin
private val DE_1_A_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE compromiso ADD COLUMN diaDePago INTEGER")
    }
}

val MIGRACIONES: Array<Migration> = arrayOf(DE_1_A_2)
```

El `databaseBuilder` ya las registra con `addMigrations(*MIGRACIONES)`: no hay que tocarlo.

Sube también la **versión de la app** ([publicación](publicacion.md#el-número-de-versión)). Un cambio de esquema con migración es de los que mueven el número mayor.

### Lo que vigila la suite

[`EsquemaDeBaseTest`](../app/src/test/java/com/carlosalbertoxw/ollin/finanzas/EsquemaDeBaseTest.kt) corre en la JVM, en cada CI, y falla si:

- falta el `N.json` de la versión vigente, o el que declara adentro no es esa versión;
- alguna versión intermedia se quedó sin exportar;
- la cadena de migraciones tiene un hueco entre 1 y N;
- alguna migración va al revés o se sale del rango.

Es barata y atrapa el olvido típico —subir la versión y no escribir la migración— en el mismo commit que lo comete. Lo que **no** puede decir es si el SQL de la migración hace lo correcto: eso pide una prueba instrumentada con `MigrationTestHelper`, que crea la base en la versión vieja, corre la migración de verdad y valida el esquema resultante. Esa prueba ya existe: [`MigracionesTest`](../app/src/androidTest/java/com/carlosalbertoxw/ollin/finanzas/db/MigracionesTest.kt), en `androidTest` porque necesita dispositivo. Va sin cifrar a propósito —`MigrationTestHelper` abre con el SQLite del sistema— y da igual: el cifrado envuelve el archivo entero y la migración ve el mismo esquema con llave o sin ella. Lee los `N.json` de `app/schemas/`, que el build añade como assets de la suite instrumentada. Hoy, con el esquema en 1, solo comprueba que `1.json` describe una base que Room acepta; **con la primera migración se le agrega una prueba propia** que escriba un renglón antes de migrar y lo lea después, porque la cadena demuestra que el esquema llega entero y solo un dato real demuestra que el libro sobrevive. Bloquea la publicación: ver [publicación](publicacion.md).

### Nunca `fallbackToDestructiveMigration()`

Es la salida cómoda cuando Room reclama una migración que falta, y lo que hace es borrar la base entera y volver a crearla: aquí eso es tirar el libro de finanzas de alguien, en silencio y sin posibilidad de deshacer. Si Room reclama, lo que falta es la `Migration`. La prohibición está anotada también en el `databaseBuilder`, que es donde daría la tentación.

### Durante el desarrollo

Cambiar el esquema sin subir la versión deja la base de **tu** teléfono sin abrir: su `identityHash` ya no coincide. Desinstala y vuelve a instalar. Room tampoco sabe bajar de versión, así que subirla y arrepentirse tiene el mismo precio. Exporta el `.xlsx` antes si te importa lo que tenías capturado.
