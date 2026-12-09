package com.carlosalbertoxw.ollin.finanzas.data.repo

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.Compromiso
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.db.Movimiento
import com.carlosalbertoxw.ollin.finanzas.data.db.MovimientoDetallado
import com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase
import com.carlosalbertoxw.ollin.finanzas.data.db.Presupuesto
import com.carlosalbertoxw.ollin.finanzas.data.db.SaldoCuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.TipoDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.UsoCategoria
import com.carlosalbertoxw.ollin.finanzas.data.excel.DatosExportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.EsquemaExportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.ExportadorExcel
import com.carlosalbertoxw.ollin.finanzas.data.excel.HojaExportable
import com.carlosalbertoxw.ollin.finanzas.data.excel.ImportadorExcel
import com.carlosalbertoxw.ollin.finanzas.data.excel.OpcionesImportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.ResultadoImportacion
import com.carlosalbertoxw.ollin.finanzas.domain.model.Contraparte
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID

/**
 * Punto unico de acceso a los datos. Concentra tambien las reglas que no deben
 * poder saltarse desde la interfaz: una transferencia siempre genera sus dos
 * patas y la contraparte siempre se deriva.
 */
class FinanzasRepositorio(private val db: OllinDatabase, private val resolver: ContentResolver) {

    private val cuentas = db.cuentaDao()
    private val categorias = db.categoriaDao()
    private val movimientos = db.movimientoDao()
    private val presupuestos = db.presupuestoDao()
    private val compromisos = db.compromisoDao()
    private val mapeos = db.mapeoDescripcionDao()
    private val tiposDeCuenta = db.tipoDeCuentaDao()
    private val reglaDeTipos = TiposDeCuenta(tiposDeCuenta, cuentas)

    // ------------------------------------------------------------ consultas

    fun observaCuentas(): Flow<List<Cuenta>> = cuentas.observaActivas()
    fun observaTodasLasCuentas(): Flow<List<Cuenta>> = cuentas.observaTodas()
    fun observaSaldos(): Flow<List<SaldoCuenta>> = cuentas.observaSaldos()
    fun observaTiposDeCuenta(): Flow<List<TipoDeCuenta>> = tiposDeCuenta.observaTodos()
    fun observaCategorias(): Flow<List<Categoria>> = categorias.observaActivas()
    fun observaTodasLasCategorias(): Flow<List<Categoria>> = categorias.observaTodas()
    fun observaUsoDeCategorias(): Flow<List<UsoCategoria>> = movimientos.observaUsoPorCategoria()
    fun observaCompromisos(): Flow<List<Compromiso>> = compromisos.observaTodos()
    fun observaFlujoMensual() = movimientos.observaFlujoMensual()
    fun observaConteoMovimientos(): Flow<Int> = movimientos.observaConteo()

    fun observaMovimientos(
        cuentaId: Long? = null,
        categoriaId: Long? = null,
        desde: LocalDate? = null,
        hasta: LocalDate? = null,
        incluyeTraspasos: Boolean = true,
        texto: String? = null,
        limite: Int = 300,
        desplazamiento: Int = 0
    ): Flow<List<MovimientoDetallado>> = movimientos.observaFiltrados(
        cuentaId = cuentaId,
        categoriaId = categoriaId,
        desde = desde?.toEpochDay(),
        hasta = hasta?.toEpochDay(),
        incluyeTraspasos = incluyeTraspasos,
        texto = texto?.ifBlank { null },
        limite = limite,
        desplazamiento = desplazamiento
    )

    /** Suma de todo lo que cumple el filtro, no solo de la pagina cargada. */
    fun observaTotalFiltrado(
        cuentaId: Long? = null,
        categoriaId: Long? = null,
        desde: LocalDate? = null,
        hasta: LocalDate? = null,
        incluyeTraspasos: Boolean = true,
        texto: String? = null
    ): Flow<Long> = movimientos.observaTotalFiltrado(
        cuentaId = cuentaId,
        categoriaId = categoriaId,
        desde = desde?.toEpochDay(),
        hasta = hasta?.toEpochDay(),
        incluyeTraspasos = incluyeTraspasos,
        texto = texto?.ifBlank { null }
    )

    /** Cuantos cumplen el filtro, para saber si queda algo por debajo de la pagina. */
    fun observaConteoFiltrado(
        cuentaId: Long? = null,
        categoriaId: Long? = null,
        desde: LocalDate? = null,
        hasta: LocalDate? = null,
        incluyeTraspasos: Boolean = true,
        texto: String? = null
    ): Flow<Int> = movimientos.observaConteoFiltrado(
        cuentaId = cuentaId,
        categoriaId = categoriaId,
        desde = desde?.toEpochDay(),
        hasta = hasta?.toEpochDay(),
        incluyeTraspasos = incluyeTraspasos,
        texto = texto?.ifBlank { null }
    )

    /** Los movimientos exactos que senala un hallazgo de calidad. */
    fun observaMovimientosPorIds(ids: List<Long>): Flow<List<MovimientoDetallado>> =
        if (ids.isEmpty()) flowOf(emptyList()) else movimientos.observaPorIds(ids)

    fun observaPresupuestos(anio: Int, mes: Int): Flow<List<Presupuesto>> =
        presupuestos.observaDelMes(anio, mes)

    suspend fun cuenta(id: Long): Cuenta? = cuentas.porId(id)
    suspend fun categoria(id: Long): Categoria? = categorias.porId(id)
    suspend fun movimiento(id: Long): Movimiento? = movimientos.porId(id)

    /** Las dos patas de una transferencia, para poder editarla como una sola cosa. */
    suspend fun movimientosDeGrupo(grupo: String): List<Movimiento> = movimientos.porGrupo(grupo)
    suspend fun balanceInicialDe(cuentaId: Long): Movimiento? =
        movimientos.balanceInicialDe(cuentaId)
    suspend fun compromiso(id: Long): Compromiso? = compromisos.porId(id)
    suspend fun listaCuentas(): List<Cuenta> = cuentas.todas()
    suspend fun listaCategorias(): List<Categoria> = categorias.todas()
    suspend fun listaCompromisos(): List<Compromiso> = compromisos.todos()

    /**
     * Todos los movimientos y nada mas. La auditoria de calidad usaba
     * [datosParaExportar] para llegar a ellos, y de paso cargaba presupuestos y
     * compromisos que no mira.
     */
    suspend fun listaMovimientos(): List<Movimiento> = withContext(Dispatchers.IO) {
        movimientos.todos()
    }
    suspend fun totalCategoriaEnPeriodo(categoriaId: Long, periodo: String): Long =
        movimientos.totalCategoriaEnPeriodo(categoriaId, periodo)

    // -------------------------------------------------------------- escritura

    /**
     * Guarda un movimiento simple. La contraparte no se recibe: se deriva del
     * tipo, que es lo que evita que el campo se degrade con el tiempo.
     */
    suspend fun guardaMovimiento(movimiento: Movimiento): Long {
        val normalizado = movimiento.copy(
            contraparte = if (movimiento.tipo.esTransferencia || movimiento.tipo.esInterno) {
                Contraparte.PROPIA
            } else {
                Contraparte.TERCERO
            },
            actualizadoEn = System.currentTimeMillis()
        )
        return if (normalizado.id == 0L) {
            val id = movimientos.inserta(normalizado)
            aprendeCategoria(normalizado)
            id
        } else {
            movimientos.actualiza(normalizado)
            aprendeCategoria(normalizado)
            normalizado.id
        }
    }

    /**
     * Una transferencia se captura una vez y produce las dos patas unidas por
     * el mismo grupo. Es lo que impide que quede media transferencia colgando.
     *
     * Al editar no se actualizan las patas: se borran y se vuelven a escribir
     * dentro de una sola transaccion. Asi el par siempre nace completo, incluso
     * cuando lo que habia era una pata suelta ([idsAReemplazar]) o un grupo con
     * mas renglones de los que debia.
     */
    suspend fun guardaTransferencia(
        fecha: LocalDate,
        importeCentavos: Long,
        cuentaOrigenId: Long,
        cuentaDestinoId: Long,
        descripcion: String,
        nota: String? = null,
        grupoExistente: String? = null,
        idsAReemplazar: List<Long> = emptyList(),
        categoriaId: Long? = null
    ) {
        require(importeCentavos > 0) { "El importe de una transferencia se captura en positivo" }
        require(
            cuentaOrigenId != cuentaDestinoId
        ) { "El origen y el destino no pueden ser la misma cuenta" }

        val grupo = grupoExistente ?: UUID.randomUUID().toString()

        val origen = cuentas.porId(cuentaOrigenId) ?: error("Cuenta origen inexistente")
        val destino = cuentas.porId(cuentaDestinoId) ?: error("Cuenta destino inexistente")
        // Una compra de patrimonio conserva su categoria ("Inmuebles") aunque viaje
        // como transferencia; el traspaso generico es solo el valor por omision.
        val categoriaFinal = categoriaId ?: categorias.todas()
            .firstOrNull { it.nombre.normalizaClave() == "transferencia entre cuentas" }?.id

        db.withTransaction {
            grupoExistente?.let { movimientos.eliminaGrupo(it) }
            if (idsAReemplazar.isNotEmpty()) movimientos.eliminaPorIds(idsAReemplazar)
            movimientos.insertaTodos(
                listOf(
                    Movimiento(
                        fecha = fecha,
                        importeCentavos = -importeCentavos,
                        cuentaId = cuentaOrigenId,
                        categoriaId = categoriaFinal,
                        descripcion = descripcion,
                        medio = origen.medioPorDefecto,
                        tipo = TipoMovimiento.TRANSFERENCIA_SALIDA,
                        contraparte = Contraparte.PROPIA,
                        grupoTransferencia = grupo,
                        nota = nota
                    ),
                    Movimiento(
                        fecha = fecha,
                        importeCentavos = importeCentavos,
                        cuentaId = cuentaDestinoId,
                        categoriaId = categoriaFinal,
                        descripcion = descripcion,
                        medio = destino.medioPorDefecto,
                        tipo = TipoMovimiento.TRANSFERENCIA_ENTRADA,
                        contraparte = Contraparte.PROPIA,
                        grupoTransferencia = grupo,
                        nota = nota
                    )
                )
            )
        }
    }

    /** Borrar una pata borra la otra: media transferencia no es un estado valido. */
    suspend fun eliminaMovimiento(movimiento: Movimiento) {
        val grupo = movimiento.grupoTransferencia
        if (grupo != null) movimientos.eliminaGrupo(grupo) else movimientos.elimina(movimiento)
    }

    /**
     * Corrige un lote de movimientos en una sola transaccion. La usa
     * [com.carlosalbertoxw.ollin.finanzas.domain.usecase.ReparaDatos]: una
     * reparacion es todo o nada, porque a medias deja el libro en un estado
     * que nadie pidio.
     *
     * No pasa por [guardaMovimiento] a proposito: aqui ya vienen las filas
     * completas y volver a derivar la contraparte de cada una pisaria justo lo
     * que la reparacion acaba de decidir.
     */
    suspend fun actualizaMovimientos(cambios: List<Movimiento>): Int {
        if (cambios.isEmpty()) return 0
        val ahora = System.currentTimeMillis()
        val sellados = cambios.map { it.copy(actualizadoEn = ahora) }
        db.withTransaction { movimientos.actualizaTodos(sellados) }
        return sellados.size
    }

    /** Todas las descripciones ya clasificadas, de clave normalizada a categoria. */
    suspend fun mapeoDeDescripciones(): Map<String, Long> =
        mapeos.todos().associate { it.clave to it.categoriaId }

    // --------------------------------------------------------------- reglas

    /** Las reglas de autocategorizar, es decir, la tabla de mapeo tal cual. */
    fun observaReglas(): Flow<List<MapeoDescripcion>> = mapeos.observaTodos()

    /**
     * Guarda una regla escrita o corregida a mano. Si su clave ya la usa otra
     * regla, no escribe nada y devuelve esa otra: el indice unico la pisaria en
     * silencio, y quien edita tiene que saber que ya existia.
     *
     * Toda regla que pasa por aqui queda como del usuario, aunque haya nacido
     * con la semilla: corregirla a mano es justamente lo que la hace suya.
     */
    suspend fun guardaRegla(regla: MapeoDescripcion): MapeoDescripcion? = db.withTransaction {
        val choque = mapeos.porClave(regla.clave)
        if (choque != null && choque.id != regla.id) return@withTransaction choque
        val propia = regla.copy(generadoPorSistema = false)
        if (propia.id == 0L) mapeos.guarda(propia) else mapeos.actualiza(propia)
        null
    }

    suspend fun eliminaRegla(regla: MapeoDescripcion) = mapeos.elimina(regla)

    /** Recuerda la categoria que elegiste para esa descripcion y la reusa despues. */
    private suspend fun aprendeCategoria(movimiento: Movimiento) {
        val categoriaId = movimiento.categoriaId ?: return
        if (movimiento.tipo.esTransferencia) return
        mapeos.guarda(
            MapeoDescripcion(
                clave = movimiento.descripcion.normalizaClave(),
                categoriaId = categoriaId,
                generadoPorSistema = false
            )
        )
    }

    /**
     * Guarda la cuenta con la naturaleza de su tipo. La que traiga [Cuenta.tipo]
     * solo sirve si no trae tipo propio: entonces se agrupa en el primero que
     * se comporta asi. Es lo que mantiene a la cuenta y a su tipo diciendo lo
     * mismo, que es de lo que dependen todos los calculos.
     */
    suspend fun guardaCuenta(cuenta: Cuenta): Long = db.withTransaction {
        val tipo = cuenta.tipoDeCuentaId?.let { tiposDeCuenta.porId(it) }
            ?: reglaDeTipos.paraBase(cuenta.tipo)
        val coherente = cuenta.copy(tipo = tipo.base, tipoDeCuentaId = tipo.id)
        if (coherente.id == 0L) {
            cuentas.inserta(coherente)
        } else {
            cuentas.actualiza(coherente)
            coherente.id
        }
    }

    /**
     * Guarda un tipo de cuenta. Si el nombre ya lo tiene otro, no escribe nada
     * y devuelve ese otro, para poder decir cual estorba.
     *
     * Cambiarle la base a un tipo se la cambia a todas sus cuentas en la misma
     * transaccion: un tipo y sus cuentas no pueden comportarse distinto. Si la
     * base nueva es efectivo, ademas pasan a capturar en efectivo.
     */
    suspend fun guardaTipoDeCuenta(tipo: TipoDeCuenta): TipoDeCuenta? = db.withTransaction {
        val clave = tipo.nombre.normalizaClave()
        val choque = tiposDeCuenta.todos().firstOrNull {
            it.id != tipo.id && it.nombre.normalizaClave() == clave
        }
        if (choque != null) return@withTransaction choque
        if (tipo.id == 0L) {
            tiposDeCuenta.inserta(tipo.copy(orden = tiposDeCuenta.siguienteOrden()))
        } else {
            val antes = tiposDeCuenta.porId(tipo.id)
            tiposDeCuenta.actualiza(tipo)
            if (antes != null && antes.base != tipo.base) {
                reglaDeTipos.cambiaBase(tipo.id, tipo.base)
            }
        }
        null
    }

    /**
     * Solo se borra un tipo que ya no agrupa ninguna cuenta, archivadas
     * incluidas. Devuelve falso si todavia tiene alguna.
     */
    suspend fun eliminaTipoDeCuenta(tipo: TipoDeCuenta): Boolean = db.withTransaction {
        if (cuentas.cuantasDelTipo(tipo.id) > 0) return@withTransaction false
        tiposDeCuenta.elimina(tipo)
        true
    }

    /** Sirve para avisar del nombre repetido antes de que el indice unico rebote el guardado. */
    suspend fun cuentaPorNombre(nombre: String): Cuenta? = cuentas.porNombre(nombre)

    suspend fun eliminaCuenta(cuenta: Cuenta) = cuentas.elimina(cuenta)

    suspend fun guardaCategoria(categoria: Categoria): Long = if (categoria.id == 0L) {
        categorias.inserta(categoria)
    } else {
        categorias.actualiza(categoria)
        categoria.id
    }

    suspend fun eliminaCategoria(categoria: Categoria) = categorias.elimina(categoria)

    suspend fun guardaPresupuesto(presupuesto: Presupuesto) = presupuestos.guarda(presupuesto)
    suspend fun eliminaPresupuesto(categoriaId: Long, anio: Int, mes: Int) =
        presupuestos.elimina(categoriaId, anio, mes)

    /** Copia las metas de un mes al siguiente, que es como se arma un presupuesto real. */
    suspend fun copiaPresupuesto(
        desdeAnio: Int,
        desdeMes: Int,
        haciaAnio: Int,
        haciaMes: Int
    ): Int {
        val origen = presupuestos.delMes(desdeAnio, desdeMes)
        if (origen.isEmpty()) return 0
        presupuestos.guardaTodos(
            origen.map {
                Presupuesto(
                    categoriaId = it.categoriaId,
                    anio = haciaAnio,
                    mes = haciaMes,
                    montoCentavos = it.montoCentavos
                )
            }
        )
        return origen.size
    }

    suspend fun guardaCompromiso(compromiso: Compromiso): Long = if (compromiso.id == 0L) {
        compromisos.inserta(compromiso)
    } else {
        compromisos.actualiza(compromiso)
        compromiso.id
    }

    suspend fun eliminaCompromiso(compromiso: Compromiso) = compromisos.elimina(compromiso)

    /**
     * Da por pagada una mensualidad y apaga el plan si con esa se acabo. Lo
     * dispara el usuario desde la lista de compromisos: nada avanza solo,
     * porque un cargo puede llegar por fuera de la app y otro puede rebotar.
     *
     * Apagarlo es lo que lo manda a los archivados de la pantalla de
     * Compromisos: ahi van tanto el pago unico que ya se hizo como el plan a
     * plazos que llego a su ultima mensualidad.
     */
    suspend fun avanzaCompromiso(compromisoId: Long) {
        val c = compromisos.porId(compromisoId) ?: return
        val pagados = c.pagosRealizados + 1
        val terminado = c.periodicidad.esUnico || (c.totalPagos?.let { pagados >= it } ?: false)
        compromisos.actualiza(c.copy(pagosRealizados = pagados, activo = !terminado))
    }

    /** Deshace un cumplimiento. Reabre el plan: si se apago al llegar al final, revive. */
    suspend fun retrocedeCompromiso(compromisoId: Long) {
        val c = compromisos.porId(compromisoId) ?: return
        if (c.pagosRealizados == 0) return
        compromisos.actualiza(c.copy(pagosRealizados = c.pagosRealizados - 1, activo = true))
    }

    /**
     * Descarta el pago que toca sin darlo por hecho: recorre el plan al
     * siguiente sin subir el contador de cumplidos. Es lo que se hace con el
     * mes que no se cobro o con el cargo que decidiste saltarte, y por eso no
     * acorta un MSI.
     *
     * Sube un contador en vez de mover [Compromiso.fechaPrimerPago]. Moverla
     * con `plusMonths` recortaba el dia en los meses cortos y el descarte no se
     * podia deshacer: un plan del 31 de enero volvia al 28 y perdia el 31 para
     * siempre. Ver [Compromiso.proximoPago].
     */
    suspend fun descartaPagoCompromiso(compromisoId: Long) {
        val c = compromisos.porId(compromisoId) ?: return
        // Un compromiso de una sola vez no tiene siguiente pago al que correrse:
        // descartarlo es cerrarlo sin haberlo pagado, y se archiva igual que si
        // se hubiera cumplido. Sin esto se quedaria pendiente para siempre en la
        // misma fecha, avisando todos los dias de algo que ya se decidio.
        compromisos.actualiza(
            c.copy(
                pagosDescartados = c.pagosDescartados + 1,
                activo = c.activo && !c.periodicidad.esUnico
            )
        )
    }

    /** Deshace un descarte: devuelve el plan al pago que se habia saltado. */
    suspend fun restauraPagoCompromiso(compromisoId: Long) {
        val c = compromisos.porId(compromisoId) ?: return
        if (c.pagosDescartados == 0) return
        // Revive igual que [retrocedeCompromiso]: si el descarte fue lo que lo
        // archivo, deshacerlo tiene que sacarlo de los archivados.
        compromisos.actualiza(c.copy(pagosDescartados = c.pagosDescartados - 1, activo = true))
    }

    // ---------------------------------------------------------- import/export

    suspend fun importa(uri: Uri, opciones: OpcionesImportacion): ResultadoImportacion =
        withContext(Dispatchers.IO) {
            val importador = ImportadorExcel(db)
            resolver.openInputStream(uri)?.use { importador.importa(it, opciones) }
                ?: error("No se pudo abrir el archivo seleccionado")
        }

    /**
     * [configuracion] son los renglones de la hoja Configuracion. Los arma
     * quien tiene las preferencias, no el repositorio, que solo sabe de la base.
     */
    suspend fun exporta(
        uri: Uri,
        esquema: EsquemaExportacion,
        hojas: Set<HojaExportable>,
        configuracion: List<Pair<String, String>> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val datos = DatosExportacion(
            cuentas = cuentas.todas().filter { !it.archivada },
            categorias = categorias.todas(),
            movimientos = movimientos.todos(),
            presupuestos = presupuestos.todos(),
            compromisos = compromisos.todos(),
            tiposDeCuenta = tiposDeCuenta.todos(),
            reglas = mapeos.todos(),
            configuracion = configuracion
        )
        abreParaEscribir(uri).use { salida ->
            ExportadorExcel(datos, esquema, hojas).escribeEn(salida)
        }
    }

    /**
     * Abre el destino elegido en el selector del sistema.
     *
     * Se pide "wt" (escribir truncando) porque al sobrescribir un archivo mas
     * grande, sin truncar quedaria la cola del viejo pegada al final y el .xlsx
     * saldria corrupto. Pero no todos los proveedores de documentos soportan
     * ese modo: varios gestores de archivos y los de nube revientan con "wt" y
     * solo aceptan "w". Un archivo recien creado por el selector nace vacio,
     * asi que "w" basta y es preferible a no poder exportar.
     */
    private fun abreParaEscribir(uri: Uri): OutputStream {
        runCatching { resolver.openOutputStream(uri, "wt") }
            .getOrNull()
            ?.let { return it }
        return resolver.openOutputStream(uri, "w")
            ?: error("No se pudo escribir en el archivo seleccionado")
    }

    suspend fun datosParaExportar(): DatosExportacion = withContext(Dispatchers.IO) {
        DatosExportacion(
            cuentas = cuentas.todas().filter { !it.archivada },
            categorias = categorias.todas(),
            movimientos = movimientos.todos(),
            presupuestos = presupuestos.todos(),
            compromisos = compromisos.todos(),
            tiposDeCuenta = tiposDeCuenta.todos(),
            reglas = mapeos.todos()
        )
    }
}
