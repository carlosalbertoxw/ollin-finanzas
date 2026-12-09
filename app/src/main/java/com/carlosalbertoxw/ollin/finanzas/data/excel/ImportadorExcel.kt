package com.carlosalbertoxw.ollin.finanzas.data.excel

import androidx.room.withTransaction
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.CategoriaDao
import com.carlosalbertoxw.ollin.finanzas.data.db.CompromisoDao
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.CuentaDao
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcionDao
import com.carlosalbertoxw.ollin.finanzas.data.db.Movimiento
import com.carlosalbertoxw.ollin.finanzas.data.db.MovimientoDao
import com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase
import com.carlosalbertoxw.ollin.finanzas.data.db.Presupuesto
import com.carlosalbertoxw.ollin.finanzas.data.db.PresupuestoDao
import com.carlosalbertoxw.ollin.finanzas.data.db.Semilla
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave
import java.io.InputStream

/**
 * Lee un libro de Excel y lo vuelca en la base de Ollin Finanzas.
 *
 * No se limita a copiar: al entrar corrige lo que en una hoja de calculo se
 * degrada solo — tipos que contradicen al signo del importe, transferencias a
 * medias y contrapartes que dejaron de mantenerse a mano.
 *
 * Registros es la hoja principal, pero no la unica: si el libro trae
 * Diccionarios, Presupuesto o Compromisos, tambien entran. Exportar el libro
 * completo y volver a importarlo devuelve el catalogo de cuentas y categorias,
 * las metas del mes y los pagos por venir, no solo los movimientos.
 *
 * Recibe la base entera y no sus DAOs sueltos porque necesita abrir una
 * transaccion: importar reemplazando borra todo antes de escribir, y sin
 * atomicidad un fallo a medio camino deja el libro vacio. Ver [importa].
 */
class ImportadorExcel(private val db: OllinDatabase) {

    private val cuentaDao: CuentaDao = db.cuentaDao()
    private val categoriaDao: CategoriaDao = db.categoriaDao()
    private val movimientoDao: MovimientoDao = db.movimientoDao()
    private val mapeoDao: MapeoDescripcionDao = db.mapeoDescripcionDao()
    private val presupuestoDao: PresupuestoDao = db.presupuestoDao()
    private val compromisoDao: CompromisoDao = db.compromisoDao()
    private val tiposDeCuenta = TiposDeCuenta(db.tipoDeCuentaDao(), cuentaDao)
    private val catalogos = ImportadorCatalogos(
        cuentaDao,
        categoriaDao,
        mapeoDao,
        presupuestoDao,
        compromisoDao,
        tiposDeCuenta
    )

    /**
     * La lectura del archivo va fuera de la transaccion y toda la escritura
     * dentro.
     *
     * Con `reemplazarTodo` la importacion borra los movimientos antes de
     * insertar los nuevos, y entre una cosa y otra todavia crea categorias.
     * Suelto, cualquier tropiezo en ese tramo —disco lleno, una restriccion, o
     * que Android mate el proceso por memoria— dejaba el libro sin nada y sin
     * reemplazo: la peor perdida posible en una app cuyo valor es el registro.
     * Dentro de la transaccion, o entra el libro completo o no se toca nada.
     *
     * Parsear fuera tambien importa: es la parte que puede quedarse sin memoria
     * con un archivo grande, y asi revienta antes de haber borrado nada.
     */
    suspend fun importa(
        entrada: InputStream,
        opciones: OpcionesImportacion = OpcionesImportacion()
    ): ResultadoImportacion {
        val libro = XlsxLector.lee(entrada)

        return db.withTransaction {
            // Los tipos de cuenta antes que todo: las cuentas de Diccionarios y
            // de Registros se agrupan en ellos al crearse.
            val tiposCreados = if (opciones.importarOtrasHojas) {
                catalogos.aplicaTiposDeCuenta(libro)
            } else {
                emptyList()
            }
            val diccionarios = if (opciones.importarOtrasHojas) {
                LectorCatalogos.leeDiccionarios(libro)
            } else {
                LectorCatalogos.Diccionarios()
            }

            val delLibro = ClavesDelLibro()
            val hoja = eligeHojaDeDatos(libro)
            var resultado = if (hoja != null) {
                procesa(hoja, opciones, diccionarios, delLibro)
            } else {
                // Un libro de puros catalogos tambien sirve: entra lo que traiga y
                // los movimientos se quedan como estaban. Vaciarlos aqui borraria
                // todo a cambio de nada.
                sinRegistros(diccionarios, opciones, delLibro)
            }

            if (opciones.importarOtrasHojas) {
                resultado = catalogos.conPresupuestos(libro, resultado, opciones)
                resultado = catalogos.conCompromisos(libro, resultado, opciones)
                // Las reglas despues de las categorias, que ya entraron con
                // Diccionarios y Registros: una regla apunta a una que exista.
                resultado = catalogos.conReglas(libro, resultado, delLibro)
                resultado = resultado.copy(
                    tiposDeCuentaCreados = tiposCreados,
                    configuracion = LectorCatalogos.leeConfiguracion(libro)
                )
            }

            // Al final de todo: las metas y los compromisos tambien sostienen
            // catalogo, y barrer antes de leerlos se llevaria lo que ellos usan.
            if (hoja != null && opciones.reemplazarTodo) {
                resultado = purgaCatalogoSinUso(resultado, delLibro)
            }
            if (hoja == null) resultado.conAvisoDeHojaFaltante() else resultado
        }
    }

    /**
     * Sin hoja de movimientos hay dos desenlaces distintos: si el libro traia
     * catalogos, metas o compromisos, la importacion sirvio y solo hay que
     * decir que los movimientos no se tocaron; si no traia nada, es un error.
     */
    private fun ResultadoImportacion.conAvisoDeHojaFaltante(): ResultadoImportacion {
        val entroAlgo = cuentasCreadas.isNotEmpty() || categoriasCreadas.isNotEmpty() ||
            presupuestosImportados > 0 || compromisosImportados > 0
        val aviso = if (entroAlgo) {
            Diagnostico(
                Severidad.AVISO,
                "El libro no trae una hoja de movimientos (Fecha, Cantidad y Cuenta). " +
                    "Entraron solo las otras pestañas; tus movimientos actuales quedaron como estaban."
            )
        } else {
            Diagnostico(
                Severidad.ERROR,
                "No encontré ninguna hoja con columnas de Fecha, Cantidad y Cuenta."
            )
        }
        return copy(diagnosticos = diagnosticos + aviso)
    }

    /**
     * La hoja de movimientos, de punta a punta. Cada etapa es una funcion con
     * nombre y van en este orden porque cada una se apoya en la anterior: el
     * emparejado necesita los tipos ya corregidos, y la insercion, cuentas y
     * categorias resueltas. Los diagnosticos se acumulan en el orden en que
     * aparecen.
     */
    private suspend fun procesa(
        hoja: HojaLeida,
        opciones: OpcionesImportacion,
        diccionarios: LectorCatalogos.Diccionarios,
        delLibro: ClavesDelLibro
    ): ResultadoImportacion {
        val diagnosticos = mutableListOf<Diagnostico>()
        val lectura = leeRenglones(hoja, diagnosticos)

        if (lectura.filas.isEmpty()) {
            return ResultadoImportacion(
                filasLeidas = hoja.filas.size - 1,
                omitidos = lectura.omitidos,
                diagnosticos = diagnosticos + Diagnostico(
                    Severidad.ERROR,
                    "No hubo ningún renglón aprovechable."
                )
            )
        }

        val alineado = alineaTipos(lectura.filas, opciones, diagnosticos)
        val filas = alineado.filas
        val pares = emparejaTransferencias(filas, opciones, diagnosticos)
        val cuentas = resuelveCuentas(filas, diccionarios, opciones, diagnosticos, delLibro)
        val categorias = preparaCategorias(filas, diccionarios, opciones, diagnosticos, delLibro)
        val insercion = inserta(filas, cuentas.indice, pares.grupos, categorias, opciones)

        if (insercion.contrapartesRecalculadas > 0) {
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "Recalcule la contraparte de ${insercion.contrapartesRecalculadas} movimientos: " +
                    "el archivo los marcaba como si interviniera un tercero, pero son traspasos " +
                    "entre cuentas tuyas."
            )
        }
        if (categorias.sinCategoria > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "${categorias.sinCategoria} movimientos quedaron sin categoría. " +
                    "Puedes asignarlas en lote desde la lista."
            )
        }

        return ResultadoImportacion(
            filasLeidas = hoja.filas.size - 1,
            importados = insercion.importados,
            omitidos = lectura.omitidos + insercion.omitidos,
            cuentasCreadas = cuentas.creadas,
            categoriasCreadas = categorias.creadas,
            sinCategoria = categorias.sinCategoria,
            tiposCorregidos = alineado.corregidos,
            contrapartesRecalculadas = insercion.contrapartesRecalculadas,
            transferenciasEmparejadas = pares.emparejadas,
            transferenciasHuerfanas = pares.huerfanas,
            diagnosticos = diagnosticos
        )
    }

    // ---------------------------------------------- etapas de la hoja

    private class CuentasResueltas(
        /** Por nombre normalizado: las que ya habia y las que se crearon. */
        val indice: Map<String, Cuenta>,
        val creadas: List<String>
    )

    /**
     * Diccionarios va primero: ahi la naturaleza de la cuenta viene declarada,
     * y crearla desde el nombre del movimiento solo la adivina. Ademas entran
     * las cuentas que aun no tienen ningun movimiento.
     */
    private suspend fun resuelveCuentas(
        filas: List<FilaCruda>,
        diccionarios: LectorCatalogos.Diccionarios,
        opciones: OpcionesImportacion,
        diagnosticos: MutableList<Diagnostico>,
        delLibro: ClavesDelLibro
    ): CuentasResueltas {
        val creadas = mutableListOf<String>()
        val indice = cuentaDao.todas()
            .associateBy { it.nombre.normalizaClave() }
            .toMutableMap()

        diccionarios.cuentas.forEach { declarada ->
            delLibro.anotaCuenta(declarada.nombre)
            aseguraCuenta(
                nombre = declarada.nombre,
                tipoDeclarado = declarada.tipo,
                tipoDeCuenta = declarada.tipoDeCuenta,
                indice = indice,
                creadas = creadas,
                diagnosticos = diagnosticos,
                opciones = opciones,
                reportaFaltante = false
            )
        }

        filas.map { it.cuenta }.distinct().forEach { nombre ->
            delLibro.anotaCuenta(nombre)
            aseguraCuenta(nombre, null, null, indice, creadas, diagnosticos, opciones)
        }
        return CuentasResueltas(indice, creadas)
    }

    /**
     * Decide la categoria de cada movimiento mientras se inserta. Puede crear
     * las que nombra la columna Categoria, asi que vive dentro de la
     * transaccion y lleva la cuenta de lo creado y de lo que quedo sin
     * clasificar.
     */
    private inner class ResolutorCategorias(
        private val indice: MutableMap<String, Categoria>,
        private val mapeo: Map<String, Long>,
        private val opciones: OpcionesImportacion,
        val creadas: MutableList<String>
    ) {
        var sinCategoria = 0
            private set

        suspend fun resuelve(fila: FilaCruda): Long? {
            if (fila.tipo.esInterno) return null
            val clave = fila.descripcion.normalizaClave()
            if (clave in Semilla.DESCRIPCIONES_SIN_CATEGORIA) return null

            // a) la columna Categoria manda si viene
            fila.categoria?.let { nombre -> return deLaColumna(nombre, fila.tipo) }

            if (!opciones.autoCategorizar) {
                sinCategoria++
                return null
            }

            // b) mapeo por descripcion, primero la variante especifica por tipo
            mapeo[Semilla.claveAlias(fila.descripcion, fila.tipo)]?.let { return it }
            mapeo[clave]?.let { return it }

            // c) coincidencia directa con una categoria existente
            indice[clave]?.let { return it.id }

            sinCategoria++
            return null
        }

        private suspend fun deLaColumna(nombre: String, tipo: TipoMovimiento): Long? {
            indice[nombre.normalizaClave()]?.let { return it.id }
            if (!opciones.autoCategorizar) return null
            val tipoCat = tipoCategoriaPara(tipo)
            val id = categoriaDao.inserta(Categoria(nombre = nombre, tipo = tipoCat, orden = 999))
            indice[nombre.normalizaClave()] = Categoria(id = id, nombre = nombre, tipo = tipoCat)
            creadas += nombre
            return id
        }
    }

    private suspend fun preparaCategorias(
        filas: List<FilaCruda>,
        diccionarios: LectorCatalogos.Diccionarios,
        opciones: OpcionesImportacion,
        diagnosticos: MutableList<Diagnostico>,
        delLibro: ClavesDelLibro
    ): ResolutorCategorias {
        val creadas = mutableListOf<String>()
        val indice = categoriaDao.todas()
            .associateBy { it.nombre.normalizaClave() }
            .toMutableMap()
        filas.mapNotNull { it.categoria }.forEach(delLibro::anotaCategoria)
        aplicaCategoriasDeDiccionario(
            diccionarios.categorias,
            filas,
            indice,
            creadas,
            diagnosticos,
            delLibro
        )
        val mapeo = mapeoDao.todos().associate { it.clave to it.categoriaId }
        return ResolutorCategorias(indice, mapeo, opciones, creadas)
    }

    private class Insercion(
        val importados: Int,
        val omitidos: Int,
        val contrapartesRecalculadas: Int
    )

    /**
     * Escribe los movimientos. Al reemplazar vacia primero, todavia dentro de
     * la transaccion de [importa]: si algo falla de aqui en adelante, los
     * movimientos de antes siguen donde estaban.
     */
    private suspend fun inserta(
        filas: List<FilaCruda>,
        cuentas: Map<String, Cuenta>,
        grupos: Map<Int, String>,
        categorias: ResolutorCategorias,
        opciones: OpcionesImportacion
    ): Insercion {
        if (opciones.reemplazarTodo) movimientoDao.eliminaTodos()

        var omitidos = 0
        var contrapartesRecalculadas = 0
        val aInsertar = mutableListOf<Movimiento>()

        for (fila in filas) {
            val cuenta = cuentas[fila.cuenta.normalizaClave()]
            if (cuenta == null) {
                omitidos++
                continue
            }

            val derivada = derivaContraparte(fila.tipo)
            val contraparte = if (opciones.derivarContraparte) {
                if (fila.contraparteArchivo != null && fila.contraparteArchivo != derivada) {
                    contrapartesRecalculadas++
                }
                derivada
            } else {
                fila.contraparteArchivo ?: derivada
            }

            aInsertar += Movimiento(
                fecha = fila.fecha,
                importeCentavos = fila.importeCentavos,
                cuentaId = cuenta.id,
                categoriaId = categorias.resuelve(fila),
                descripcion = fila.descripcion,
                medio = fila.medio,
                tipo = fila.tipo,
                contraparte = contraparte,
                grupoTransferencia = grupos[fila.numeroFila],
                nota = fila.nota
            )
        }

        movimientoDao.insertaTodos(aInsertar)
        return Insercion(aInsertar.size, omitidos, contrapartesRecalculadas)
    }

    // -------------------------------------------------- catalogos del libro

    /**
     * Crea la cuenta si no existe. [tipoDeclarado] gana sobre la inferencia por
     * el nombre: cuando el libro dice que "Terreno" es un activo, no hace falta
     * adivinarlo.
     *
     * [tipoDeCuenta] es el tipo propio que declara Diccionarios. Si ya existe
     * uno con ese nombre, manda el suyo y la cuenta se comporta como el; si no,
     * se crea con la naturaleza de la cuenta. Sin el, la cuenta va al primer
     * tipo de su naturaleza.
     */
    private suspend fun aseguraCuenta(
        nombre: String,
        tipoDeclarado: TipoCuenta?,
        tipoDeCuenta: String?,
        indice: MutableMap<String, Cuenta>,
        creadas: MutableList<String>,
        diagnosticos: MutableList<Diagnostico>,
        opciones: OpcionesImportacion,
        reportaFaltante: Boolean = true
    ) {
        val clave = nombre.normalizaClave()
        if (indice.containsKey(clave)) return
        if (!opciones.crearCuentasFaltantes) {
            if (reportaFaltante) {
                diagnosticos += Diagnostico(
                    Severidad.ERROR,
                    "La cuenta \"$nombre\" no existe en Ollin Finanzas."
                )
            }
            return
        }
        val base = tipoDeclarado ?: infiereTipoCuenta(nombre)
        val tipoPropio = if (tipoDeCuenta.isNullOrBlank()) {
            tiposDeCuenta.paraBase(base)
        } else {
            tiposDeCuenta.paraNombre(tipoDeCuenta, base)
        }
        val tipo = tipoPropio.base
        val id = cuentaDao.inserta(
            Cuenta(
                nombre = nombre,
                tipo = tipo,
                medioPorDefecto = Semilla.medioSugerido(tipo),
                soloElectronico = infiereSoloElectronico(nombre, tipo),
                orden = indice.size,
                tipoDeCuentaId = tipoPropio.id
            )
        )
        indice[clave] = Cuenta(id = id, nombre = nombre, tipo = tipo)
        creadas += nombre
    }

    /**
     * Vuelca las categorias de Diccionarios, con su grupo como padre.
     *
     * El tipo de categoria no viaja en esa hoja, asi que se deduce de como se
     * usa en Registros: lo que solo aparece en entradas es ingreso y el resto,
     * gasto. Una categoria de patrimonio vuelve como gasto — la hoja no guarda
     * esa distincion — y por eso se avisa cuando se crea alguna.
     */
    private suspend fun aplicaCategoriasDeDiccionario(
        declaradas: List<LectorCatalogos.CategoriaDeclarada>,
        crudas: List<FilaCruda>,
        indice: MutableMap<String, Categoria>,
        creadas: MutableList<String>,
        diagnosticos: MutableList<Diagnostico>,
        delLibro: ClavesDelLibro
    ) {
        if (declaradas.isEmpty()) return
        val usos = crudas.filter { it.categoria != null }
            .groupBy({ it.categoria!!.normalizaClave() }, { it.tipo })

        val antes = creadas.size
        declaradas.forEach { declarada ->
            delLibro.anotaCategoria(declarada.nombre)
            declarada.grupo?.let(delLibro::anotaCategoria)
            val tipo = tipoSegunUso(usos[declarada.nombre.normalizaClave()])
            val padre = declarada.grupo?.let { aseguraCategoria(it, null, tipo, indice, creadas) }
            aseguraCategoria(declarada.nombre, padre?.id, tipo, indice, creadas)
        }

        if (creadas.size > antes) {
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "Creé ${creadas.size - antes} categorías que venían en la pestaña Diccionarios. " +
                    "La hoja no guarda si una categoría es de patrimonio, así que entraron como " +
                    "gasto o ingreso según su uso; revísalas si alguna era compra de patrimonio."
            )
        }
    }

    private suspend fun aseguraCategoria(
        nombre: String,
        padreId: Long?,
        tipo: TipoCategoria,
        indice: MutableMap<String, Categoria>,
        creadas: MutableList<String>
    ): Categoria {
        val clave = nombre.normalizaClave()
        indice[clave]?.let { return it }
        val id = categoriaDao.inserta(
            Categoria(nombre = nombre, padreId = padreId, tipo = tipo, orden = 999)
        )
        val creada = Categoria(id = id, nombre = nombre, padreId = padreId, tipo = tipo)
        indice[clave] = creada
        creadas += nombre
        return creada
    }

    /**
     * Aplica solo los catalogos, para el libro que no trae hoja de movimientos.
     * Aqui no hay Registros de donde deducir el tipo de las categorias, asi que
     * entran como gasto salvo que ya existieran.
     */
    private suspend fun sinRegistros(
        diccionarios: LectorCatalogos.Diccionarios,
        opciones: OpcionesImportacion,
        delLibro: ClavesDelLibro
    ): ResultadoImportacion {
        if (diccionarios.vacio) return ResultadoImportacion()

        val diagnosticos = mutableListOf<Diagnostico>()
        val cuentasCreadas = mutableListOf<String>()
        val categoriasCreadas = mutableListOf<String>()

        val indiceCuentas = cuentaDao.todas()
            .associateBy { it.nombre.normalizaClave() }
            .toMutableMap()
        diccionarios.cuentas.forEach { declarada ->
            delLibro.anotaCuenta(declarada.nombre)
            aseguraCuenta(
                nombre = declarada.nombre,
                tipoDeclarado = declarada.tipo,
                tipoDeCuenta = declarada.tipoDeCuenta,
                indice = indiceCuentas,
                creadas = cuentasCreadas,
                diagnosticos = diagnosticos,
                opciones = opciones,
                reportaFaltante = false
            )
        }

        val indiceCategorias = categoriaDao.todas()
            .associateBy { it.nombre.normalizaClave() }
            .toMutableMap()
        aplicaCategoriasDeDiccionario(
            diccionarios.categorias,
            emptyList(),
            indiceCategorias,
            categoriasCreadas,
            diagnosticos,
            delLibro
        )

        return ResultadoImportacion(
            cuentasCreadas = cuentasCreadas,
            categoriasCreadas = categoriasCreadas,
            diagnosticos = diagnosticos
        )
    }

    // ------------------------------------------------- limpieza al reemplazar

    /**
     * Quita del catalogo lo que quedo huerfano al reemplazar.
     *
     * "Reemplazar todo" vaciaba los movimientos pero dejaba en pie las cuentas y
     * categorias que ya no sostenian nada —entre ellas las de ejemplo que siembra
     * la app la primera vez—, asi que el telefono terminaba con un catalogo que
     * no correspondia a ningun archivo y ensuciaba cada desplegable.
     *
     * Se borra poco y con pruebas: nada que tenga un movimiento, una meta o un
     * compromiso detras, nada que el libro nombre —una cuenta puede venir en
     * Diccionarios sin un solo movimiento y sigue siendo parte del catalogo— y
     * ningun padre que todavia agrupe a una categoria viva.
     */
    private suspend fun purgaCatalogoSinUso(
        base: ResultadoImportacion,
        delLibro: ClavesDelLibro
    ): ResultadoImportacion {
        val diagnosticos = base.diagnosticos.toMutableList()

        val cuentasUsadas = movimientoDao.cuentasConMovimientos().toSet() +
            compromisoDao.cuentasReferenciadas().toSet()
        val cuentasSobran = cuentaDao.todas().filter {
            it.id !in cuentasUsadas && it.nombre.normalizaClave() !in delLibro.cuentas
        }
        if (cuentasSobran.isNotEmpty()) cuentaDao.eliminaPorIds(cuentasSobran.map { it.id })

        val categoriasUsadas = movimientoDao.categoriasConMovimientos().toSet() +
            presupuestoDao.categoriasConMeta().toSet() +
            compromisoDao.categoriasReferenciadas().toSet()
        val todas = categoriaDao.todas()
        val candidatas = todas.filter {
            it.id !in categoriasUsadas && it.nombre.normalizaClave() !in delLibro.categorias
        }
        val idsCandidatas = candidatas.mapTo(HashSet()) { it.id }
        val padresDeVivas = todas.filterNot { it.id in idsCandidatas }.mapNotNullTo(
            HashSet()
        ) { it.padreId }
        val categoriasSobran = candidatas.filterNot { it.id in padresDeVivas }

        // Vaciar el catalogo entero no seria reemplazarlo sino desmantelarlo: sin
        // una sola categoria la proxima captura no tiene donde clasificar, y la
        // siembra del arranque las repondria igual. Un libro compacto, que no
        // trae categorias, cae justo en este caso.
        val loBorraTodo = categoriasSobran.size == todas.size && todas.isNotEmpty()
        if (categoriasSobran.isNotEmpty() && !loBorraTodo) {
            categoriaDao.eliminaPorIds(categoriasSobran.map { it.id })
            mapeoDao.eliminaHuerfanos()
        }
        val categoriasEliminadas = if (loBorraTodo) 0 else categoriasSobran.size

        if (cuentasSobran.isNotEmpty() || categoriasEliminadas > 0) {
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "Al reemplazar quite ${cuentasSobran.size} cuentas y " +
                    "$categoriasEliminadas categorías que quedaron sin un solo movimiento y " +
                    "que el libro no nombra" +
                    if (cuentasSobran.isEmpty()) {
                        "."
                    } else {
                        ": ${cuentasSobran.joinToString { it.nombre }}."
                    }
            )
        }
        if (loBorraTodo) {
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "El libro no trae categorías, así que las tuyas se quedaron como estaban: " +
                    "borrarlas dejaría la captura sin dónde clasificar."
            )
        }

        return base.copy(
            cuentasEliminadas = cuentasSobran.map { it.nombre },
            categoriasEliminadas = categoriasEliminadas,
            diagnosticos = diagnosticos
        )
    }

    // --------------------------------------------------------- Presupuesto
}

/**
 * Nombres de cuenta y categoria que el libro menciona, ya normalizados.
 *
 * Al reemplazar, lo que no aparece aqui ni sostiene ningun dato es catalogo
 * que sobro de antes —tipicamente las cuentas de ejemplo que sembro la app
 * en el primer arranque— y estorba en cada desplegable.
 */
internal class ClavesDelLibro {
    val cuentas = HashSet<String>()
    val categorias = HashSet<String>()

    fun anotaCuenta(nombre: String) {
        cuentas += nombre.normalizaClave()
    }
    fun anotaCategoria(nombre: String) {
        categorias += nombre.normalizaClave()
    }
}
