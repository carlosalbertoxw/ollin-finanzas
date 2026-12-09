package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.Compromiso
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.db.Movimiento
import com.carlosalbertoxw.ollin.finanzas.data.db.Presupuesto
import com.carlosalbertoxw.ollin.finanzas.data.db.TipoDeCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import java.time.LocalDate
import java.time.YearMonth

/** Fotografia completa de los datos en el momento de exportar. */
data class DatosExportacion(
    val cuentas: List<Cuenta>,
    val categorias: List<Categoria>,
    val movimientos: List<Movimiento>,
    val presupuestos: List<Presupuesto>,
    val compromisos: List<Compromiso>,
    val tiposDeCuenta: List<TipoDeCuenta> = emptyList(),
    /** Las reglas de categoria, la tabla de mapeo tal cual. */
    val reglas: List<MapeoDescripcion> = emptyList(),
    /** Los renglones de la hoja Configuracion, ya escritos como se leen. */
    val configuracion: List<Pair<String, String>> = emptyList()
) {
    val cuentaPorId: Map<Long, Cuenta> = cuentas.associateBy { it.id }
    private val tipoPorId: Map<Long, TipoDeCuenta> = tiposDeCuenta.associateBy { it.id }

    /**
     * El nombre del tipo propio de la cuenta. Si no tiene, el de su naturaleza,
     * que es el nombre con el que ese tipo nace.
     */
    fun nombreTipo(cuenta: Cuenta): String =
        cuenta.tipoDeCuentaId?.let { tipoPorId[it]?.nombre } ?: cuenta.tipo.etiqueta

    /**
     * Las cuentas agrupadas por su tipo propio, en el orden de los tipos. Las
     * que no tienen uno conocido se agrupan por su naturaleza, al final.
     */
    fun cuentasPorTipo(): List<Pair<String, List<Cuenta>>> {
        val grupos = tiposDeCuenta.sortedBy { it.orden }.map { tipo ->
            tipo.nombre to cuentas.filter { it.tipoDeCuentaId == tipo.id }
        }
        val sueltas = cuentas.filter {
            it.tipoDeCuentaId == null || it.tipoDeCuentaId !in tipoPorId
        }
            .groupBy { it.tipo.etiqueta }
            .toList()
        return (grupos + sueltas).filter { it.second.isNotEmpty() }
    }
    val categoriaPorId: Map<Long, Categoria> = categorias.associateBy { it.id }

    fun nombreCuenta(id: Long): String = cuentaPorId[id]?.nombre ?: "(cuenta eliminada)"

    fun nombreCategoria(id: Long?): String = id?.let { categoriaPorId[it]?.nombre } ?: ""

    /** Categorias hoja agrupadas bajo su padre, en el orden del catalogo. */
    fun agrupadasPorPadre(tipo: TipoCategoria): List<Pair<Categoria, List<Categoria>>> {
        val padres = categorias
            .filter { it.padreId == null && it.tipo == tipo }
            .sortedBy { it.orden }
        return padres.map { padre ->
            padre to categorias.filter { it.padreId == padre.id }.sortedBy { it.orden }
        }
    }

    /** Meses con actividad, en orden ascendente. Vacio si no hay movimientos. */
    val meses: List<YearMonth> by lazy {
        movimientos.map { YearMonth.from(it.fecha) }.distinct().sorted()
    }

    /** Numero de la ultima fila con datos en la hoja Registros (fila 1 = encabezado). */
    val ultimaFilaRegistros: Int get() = movimientos.size + 1

    val movimientosOrdenados: List<Movimiento> by lazy {
        movimientos.sortedWith(compareBy({ it.fecha }, { it.id }))
    }
}
