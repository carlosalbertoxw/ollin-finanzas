package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.CategoriaDao
import com.carlosalbertoxw.ollin.finanzas.data.db.Compromiso
import com.carlosalbertoxw.ollin.finanzas.data.db.CompromisoDao
import com.carlosalbertoxw.ollin.finanzas.data.db.CuentaDao
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcionDao
import com.carlosalbertoxw.ollin.finanzas.data.db.Presupuesto
import com.carlosalbertoxw.ollin.finanzas.data.db.PresupuestoDao
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.ClaveRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave
import kotlin.math.abs

/**
 * Las hojas de catalogo que acompanan a Registros: Tipos de cuenta,
 * Presupuesto, Compromisos y Reglas. [ImportadorExcel] las aplica dentro de
 * su propia transaccion; esta clase no abre ninguna.
 */
internal class ImportadorCatalogos(
    private val cuentaDao: CuentaDao,
    private val categoriaDao: CategoriaDao,
    private val mapeoDao: MapeoDescripcionDao,
    private val presupuestoDao: PresupuestoDao,
    private val compromisoDao: CompromisoDao,
    private val tiposDeCuenta: TiposDeCuenta
) {

    /**
     * La hoja Tipos de cuenta: actualiza los que ya existen y crea los que
     * faltan. No borra ninguno, ni con reemplazar: un tipo sin cuentas no
     * estorba, y borrarlo seria tirar una forma de agrupar que alguien eligio.
     */
    suspend fun aplicaTiposDeCuenta(libro: LibroLeido): List<String> {
        val declarados = LectorCatalogos.leeTiposDeCuenta(libro) ?: return emptyList()
        return declarados.mapNotNull { declarado ->
            tiposDeCuenta.aplica(declarado.nombre, declarado.base, declarado.orden)?.nombre
        }
    }

    /**
     * La hoja Reglas: la regla que ya existe con esa descripcion y ese sentido
     * cambia a la categoria del libro; la que falta se crea. No borra las que
     * el libro no trae.
     *
     * La categoria se busca por nombre y grupo, porque dos rubros pueden tener
     * una hija con el mismo nombre. Una regla cuya categoria no existe no se
     * importa: inventarle la categoria seria adivinar su naturaleza.
     */
    suspend fun conReglas(
        libro: LibroLeido,
        resultado: ResultadoImportacion,
        delLibro: ClavesDelLibro
    ): ResultadoImportacion {
        val declaradas = LectorCatalogos.leeReglas(libro) ?: return resultado
        val categorias = categoriaDao.todas()
        val porId = categorias.associateBy { it.id }
        var aplicadas = 0
        var sinCategoria = 0

        declaradas.forEach { regla ->
            val nombre = regla.categoria.normalizaClave()
            val candidatas = categorias.filter { it.nombre.normalizaClave() == nombre }
            val categoria = regla.grupo?.normalizaClave()?.let { grupo ->
                candidatas.firstOrNull { porId[it.padreId]?.nombre?.normalizaClave() == grupo }
            } ?: candidatas.firstOrNull { it.padreId != null } ?: candidatas.firstOrNull()
            if (categoria == null) {
                sinCategoria++
                return@forEach
            }
            val clave = ClaveRegla.de(regla.descripcion, regla.alcance)
            if (clave.descripcion.isEmpty()) return@forEach
            delLibro.anotaCategoria(categoria.nombre)

            val deFabrica = regla.deFabrica ?: false
            val existente = mapeoDao.porClave(clave.clave)
            if (existente == null) {
                mapeoDao.guarda(
                    MapeoDescripcion(
                        clave = clave.clave,
                        categoriaId = categoria.id,
                        generadoPorSistema = deFabrica
                    )
                )
            } else {
                val actualizada = existente.copy(
                    categoriaId = categoria.id,
                    generadoPorSistema = deFabrica
                )
                if (actualizada != existente) mapeoDao.actualiza(actualizada)
            }
            aplicadas++
        }

        val avisos = if (sinCategoria == 0) {
            emptyList()
        } else {
            listOf(
                Diagnostico(
                    Severidad.AVISO,
                    "$sinCategoria reglas de la hoja Reglas apuntan a categorías que no existen " +
                        "y no se importaron."
                )
            )
        }
        return resultado.copy(
            reglasImportadas = aplicadas,
            diagnosticos = resultado.diagnosticos + avisos
        )
    }

    /**
     * Las metas se cuelgan de categorias que ya existen; no se inventa ninguna.
     * Una meta apunta a una categoria por nombre, y crear la categoria aqui
     * significaria adivinar su naturaleza sin un solo movimiento que la
     * respalde.
     */
    suspend fun conPresupuestos(
        libro: LibroLeido,
        base: ResultadoImportacion,
        opciones: OpcionesImportacion
    ): ResultadoImportacion {
        val metas = LectorCatalogos.leePresupuesto(libro)
        if (metas.isEmpty()) return base

        val diagnosticos = base.diagnosticos.toMutableList()
        val indice = categoriaDao.todas().associateBy { it.nombre.normalizaClave() }
        val aGuardar = LinkedHashMap<Triple<Long, Int, Int>, Presupuesto>()
        var sinCategoria = 0
        var sinPeriodo = 0

        metas.forEach { meta ->
            val categoria = indice[meta.categoria.normalizaClave()]
            if (categoria == null) {
                sinCategoria++
                return@forEach
            }
            val periodo = meta.periodo
            if (periodo == null) {
                sinPeriodo++
                return@forEach
            }
            // La ultima gana: si la hoja repite categoria y mes, el renglon de
            // mas abajo es el que el usuario dejo al final.
            aGuardar[Triple(categoria.id, periodo.year, periodo.monthValue)] = Presupuesto(
                categoriaId = categoria.id,
                anio = periodo.year,
                mes = periodo.monthValue,
                montoCentavos = abs(meta.montoCentavos)
            )
        }

        if (aGuardar.isNotEmpty()) {
            // Reemplazar tambien vale aqui: dejar las metas viejas mezcladas con
            // las del libro haria que ningun mes cuadrara con lo que muestra la
            // hoja. Pero se vacia solo cuando hay con que reponerlas.
            if (opciones.reemplazarTodo) presupuestoDao.eliminaTodos()
            presupuestoDao.guardaTodos(aGuardar.values.toList())
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "Importe ${aGuardar.size} metas de la pestaña Presupuesto."
            )
        }
        if (sinCategoria > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "$sinCategoria metas de presupuesto apuntan a categorías que no existen en " +
                    "Ollin Finanzas. Crea la categoría y vuelve a importar, o captura la meta a mano."
            )
        }
        if (sinPeriodo > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "$sinPeriodo metas de presupuesto no dicen a que mes pertenecen y se omitieron."
            )
        }

        return base.copy(presupuestosImportados = aGuardar.size, diagnosticos = diagnosticos)
    }

    // --------------------------------------------------------- Compromisos

    suspend fun conCompromisos(
        libro: LibroLeido,
        base: ResultadoImportacion,
        opciones: OpcionesImportacion
    ): ResultadoImportacion {
        val leidos = LectorCatalogos.leeCompromisos(libro)
        if (leidos.isEmpty()) return base

        val diagnosticos = base.diagnosticos.toMutableList()
        val cuentas = cuentaDao.todas().associateBy { it.nombre.normalizaClave() }
        val categorias = categoriaDao.todas().associateBy { it.nombre.normalizaClave() }

        // Un compromiso no tiene clave natural en la base, asi que al agregar
        // sobre lo que ya hay el nombre hace de identidad: importar dos veces el
        // mismo libro no debe dejar la lista duplicada. Al reemplazar no hay con
        // que chocar —lo viejo se va— pero el nombre sigue cuidando que la
        // propia hoja no repita.
        val yaExisten = if (opciones.reemplazarTodo) {
            HashSet<String>()
        } else {
            compromisoDao.todos().mapTo(HashSet()) { it.nombre.normalizaClave() }
        }
        var repetidos = 0
        var sinCuenta = 0
        var sinCategoria = 0
        val aInsertar = mutableListOf<Compromiso>()

        leidos.forEach { leido ->
            if (!yaExisten.add(leido.nombre.normalizaClave())) {
                repetidos++
                return@forEach
            }
            val cuentaId = leido.cuenta?.let { nombre ->
                cuentas[nombre.normalizaClave()]?.id.also { if (it == null) sinCuenta++ }
            }
            val categoriaId = leido.categoria?.let { nombre ->
                categorias[nombre.normalizaClave()]?.id.also { if (it == null) sinCategoria++ }
            }
            val restantes = leido.totalPagos?.let { it - leido.pagosRealizados }
            aInsertar += Compromiso(
                nombre = leido.nombre,
                cuentaId = cuentaId,
                categoriaId = categoriaId,
                montoCentavos = leido.montoCentavos,
                periodicidad = leido.periodicidad,
                fechaPrimerPago = leido.fechaPrimerPago,
                totalPagos = leido.totalPagos,
                pagosRealizados = leido.pagosRealizados,
                // Lo que ya termino de pagarse entra apagado: sigue en la lista
                // como historia, pero no vuelve a avisar.
                activo = restantes == null || restantes > 0,
                notas = leido.notas
            )
        }

        if (aInsertar.isNotEmpty()) {
            if (opciones.reemplazarTodo) compromisoDao.eliminaTodos()
            compromisoDao.insertaTodos(aInsertar)
            diagnosticos += Diagnostico(
                Severidad.INFO,
                "Importe ${aInsertar.size} compromisos de la pestaña Compromisos."
            )
        }
        if (repetidos > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "$repetidos compromisos ya existian con el mismo nombre y no se duplicaron."
            )
        }
        if (sinCuenta > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "$sinCuenta compromisos nombran una cuenta que no existe; quedaron sin cuenta asignada."
            )
        }
        if (sinCategoria > 0) {
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "$sinCategoria compromisos nombran una categoría que no existe; quedaron sin " +
                    "categoría. Crea la categoría y vuelve a importar, o asígnala a mano."
            )
        }

        return base.copy(compromisosImportados = aInsertar.size, diagnosticos = diagnosticos)
    }

    // ------------------------------------------------------------- lectura
}
