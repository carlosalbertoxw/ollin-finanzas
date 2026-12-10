package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Movimiento
import com.carlosalbertoxw.ollin.finanzas.domain.model.Contraparte
import com.carlosalbertoxw.ollin.finanzas.domain.model.Dinero
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import java.io.OutputStream
import java.time.YearMonth
import kotlin.math.abs

/**
 * Convierte los datos de Ollin Finanzas en un libro de Excel.
 *
 * Las hojas de analisis llevan formulas reales (SUMIFS) apuntando a Registros,
 * ademas del valor ya calculado como cache. Asi la hoja se ve correcta al
 * abrirla en cualquier visor y sigue viva si editas un movimiento a mano.
 */
class ExportadorExcel(
    internal val datos: DatosExportacion,
    internal val esquema: EsquemaExportacion,
    seleccion: Set<HojaExportable>
) {

    private val hojasElegidas = HojaExportable.normaliza(seleccion)

    // Referencias a columnas de Registros, resueltas segun el esquema.
    private val colFecha = Ooxml.letraColumna(esquema.columnaFecha)
    internal val colCantidad = Ooxml.letraColumna(esquema.columnaCantidad)
    internal val colCuenta = Ooxml.letraColumna(esquema.columnaCuenta)
    private val colGrupo = Ooxml.letraColumna(esquema.columnaAgrupacion)
    internal val colTipo = Ooxml.letraColumna(esquema.columnaTipo)

    private val ultimaFila = maxOf(datos.ultimaFilaRegistros, 2)
    internal val meses = datos.meses

    fun escribeEn(salida: OutputStream) {
        val hojas = buildList {
            // El orden de las pestañas sigue el de lectura natural: primero el
            // analisis, luego el detalle, y los catalogos al final.
            if (HojaExportable.BALANCE in hojasElegidas) add(hojaBalance())
            if (HojaExportable.INGRESOS_EGRESOS in hojasElegidas) add(hojaIngresosEgresos())
            if (HojaExportable.PRESUPUESTO in hojasElegidas) add(hojaPresupuesto())
            if (HojaExportable.TRANSFERENCIAS in hojasElegidas) add(hojaTransferencias())
            if (HojaExportable.COMPROMISOS in hojasElegidas) add(hojaCompromisos())
            add(hojaRegistros())
            if (HojaExportable.DICCIONARIOS in hojasElegidas) add(hojaDiccionarios())
            if (HojaExportable.TIPOS_DE_CUENTA in hojasElegidas) add(hojaTiposDeCuenta())
            if (HojaExportable.REGLAS in hojasElegidas) add(hojaReglas())
            if (HojaExportable.CONFIGURACION in hojasElegidas) add(hojaConfiguracion())
        }
        XlsxEscritor(hojas).escribeEn(salida)
    }

    // ------------------------------------------------------------ Registros

    private fun hojaRegistros(): Hoja {
        val columnas = esquema.columnas
        val filas = mutableListOf<List<Celda>>()
        filas += columnas.map { Celda.Texto(it, Estilo.ENCABEZADO) }

        datos.movimientosOrdenados.forEach { m ->
            filas += when (esquema) {
                EsquemaExportacion.EXTENDIDO -> filaExtendida(m)
                EsquemaExportacion.COMPACTO -> filaCompacta(m)
            }
        }

        val rango = "A1:${Ooxml.letraColumna(columnas.size)}$ultimaFila"
        val incluyeDiccionarios = HojaExportable.DICCIONARIOS in hojasElegidas

        return Hoja(
            nombre = "Registros",
            filas = filas,
            anchos = anchosRegistros(),
            congelarTrasFila = 1,
            validaciones = if (incluyeDiccionarios) validacionesRegistros() else emptyList(),
            // Tabla de Excel de verdad: el filtro y el formato crecen solos al
            // agregar renglones a mano.
            tabla = TablaExcel(
                nombre = "tblRegistros",
                rango = rango,
                encabezados = columnas
            )
        )
    }

    private fun filaExtendida(m: Movimiento): List<Celda> {
        val ym = YearMonth.from(m.fecha)
        val compromiso = m.compromisoId?.let { id -> datos.compromisos.firstOrNull { it.id == id } }
        return listOf(
            Celda.Fecha(m.fecha),
            Celda.Numero(Dinero.aDoubleParaHoja(m.importeCentavos), Estilo.DINERO),
            Celda.Texto(datos.nombreCuenta(m.cuentaId)),
            Celda.Texto(datos.nombreCategoria(m.categoriaId)),
            Celda.Texto(m.descripcion),
            Celda.Texto(m.medio.etiqueta),
            Celda.Texto(if (m.contraparte == Contraparte.PROPIA) "Propia" else "Tercero"),
            Celda.Texto(m.tipo.etiqueta),
            Celda.Texto(ym.toString()),
            Celda.Numero(ym.year.toDouble(), Estilo.ENTERO),
            Celda.Texto(m.nota.orEmpty()),
            Celda.Texto(compromiso?.nombre.orEmpty())
        )
    }

    private fun filaCompacta(m: Movimiento): List<Celda> = listOf(
        Celda.Fecha(m.fecha),
        Celda.Numero(Dinero.aDoubleParaHoja(m.importeCentavos), Estilo.DINERO),
        Celda.Texto(datos.nombreCuenta(m.cuentaId)),
        Celda.Texto(m.descripcion),
        Celda.Texto(m.medio.etiqueta),
        Celda.Numero(m.contraparte.codigo.toDouble(), Estilo.ENTERO),
        Celda.Texto(m.tipo.etiqueta),
        Celda.Numero(m.fecha.monthValue.toDouble(), Estilo.ENTERO)
    )

    private fun anchosRegistros(): List<AnchoColumna> = when (esquema) {
        EsquemaExportacion.EXTENDIDO -> listOf(
            AnchoColumna(1, 12.0), AnchoColumna(2, 14.0), AnchoColumna(3, 22.0),
            AnchoColumna(4, 22.0), AnchoColumna(5, 28.0), AnchoColumna(6, 12.0),
            AnchoColumna(7, 12.0), AnchoColumna(8, 20.0), AnchoColumna(9, 10.0),
            AnchoColumna(10, 8.0), AnchoColumna(11, 30.0), AnchoColumna(12, 20.0)
        )

        EsquemaExportacion.COMPACTO -> listOf(
            AnchoColumna(1, 12.0),
            AnchoColumna(2, 14.0),
            AnchoColumna(3, 22.0),
            AnchoColumna(4, 28.0),
            AnchoColumna(5, 12.0),
            AnchoColumna(6, 12.0),
            AnchoColumna(7, 20.0),
            AnchoColumna(8, 7.0)
        )
    }

    private fun validacionesRegistros(): List<ValidacionLista> {
        val fin = maxOf(ultimaFila, 2000)
        val lista = mutableListOf<ValidacionLista>()
        val cuentas = datos.cuentas.size + 1
        lista += ValidacionLista(
            "${colCuenta}2:${colCuenta}$fin",
            Ooxml.refHoja("Diccionarios", "\$A\$2:\$A\$$cuentas")
        )
        if (esquema == EsquemaExportacion.EXTENDIDO) {
            // Solo las categorias hoja, que son las que se capturan.
            val cats = datos.categorias.count { it.padreId != null } + 1
            lista += ValidacionLista(
                "${colGrupo}2:${colGrupo}$fin",
                Ooxml.refHoja("Diccionarios", "\$C\$2:\$C\$$cats")
            )
        }
        // El rango se deriva de los tipos que existen. Fijarlo a mano dejaba
        // fuera del desplegable a cualquier tipo agregado despues.
        val tipos = TipoMovimiento.entries.size + 1
        lista += ValidacionLista(
            "${colTipo}2:${colTipo}$fin",
            Ooxml.refHoja("Diccionarios", "\$G\$2:\$G\$$tipos")
        )
        return lista
    }

    // --------------------------------------------------------- Diccionarios

    internal fun fila(vararg celdas: Celda): List<Celda> = celdas.toList()

    internal fun renglonValor(etiqueta: String, centavos: Long): List<Celda> = listOf(
        Celda.Texto(etiqueta),
        Celda.Numero(
            centavosADouble(centavos),
            if (centavos < 0) Estilo.DINERO_NEGATIVO else Estilo.DINERO
        )
    )

    internal fun rango(columna: String): String =
        Ooxml.refHoja("Registros", "\$$columna\$2:\$$columna\$$ultimaFila")

    /** SUMIFS por grupo + tipo + mes, con criterios de fecha independientes del idioma. */
    internal fun sumifsMes(criterioGrupo: String, tipo: TipoMovimiento, ym: YearMonth): String =
        "SUMIFS(${rango(colCantidad)}," +
            "${rango(colGrupo)},${Ooxml.criterioLiteral(criterioGrupo)}," +
            "${rango(colTipo)},\"${tipo.etiqueta}\"," +
            "${rango(colFecha)},\">=\"&DATE(${ym.year},${ym.monthValue},1)," +
            "${rango(colFecha)},\"<=\"&DATE(${ym.year},${ym.monthValue},${ym.lengthOfMonth()}))"

    internal fun centavosADouble(centavos: Long): Double = Dinero.aDoubleParaHoja(centavos)

    internal fun saldoDe(nombreCuenta: String): Long =
        datos.movimientos.filter { datos.nombreCuenta(it.cuentaId) == nombreCuenta }
            .sumOf { it.importeCentavos }

    internal fun totalCategoriaMes(categoriaId: Long, tipo: TipoMovimiento, ym: YearMonth): Long =
        datos.movimientos
            .filter {
                it.categoriaId == categoriaId && it.tipo == tipo && YearMonth.from(it.fecha) == ym
            }
            .sumOf { it.importeCentavos }

    internal fun totalTipoMes(tipo: TipoMovimiento, ym: YearMonth): Long =
        datos.movimientos.filter { it.tipo == tipo && YearMonth.from(it.fecha) == ym }
            .sumOf { it.importeCentavos }

    internal fun gastoConsumoMes(ym: YearMonth): Long = datos.movimientos.filter {
        it.tipo == TipoMovimiento.SALIDA &&
            YearMonth.from(it.fecha) == ym &&
            datos.categoriaPorId[it.categoriaId]?.tipo != TipoCategoria.PATRIMONIO
    }.sumOf { it.importeCentavos }

    internal fun compraPatrimonioMes(ym: YearMonth): Long = datos.movimientos.filter {
        it.tipo == TipoMovimiento.SALIDA &&
            YearMonth.from(it.fecha) == ym &&
            datos.categoriaPorId[it.categoriaId]?.tipo == TipoCategoria.PATRIMONIO
    }.sumOf { it.importeCentavos }

    internal fun gastoConsumoMensualPromedio(): Long {
        if (meses.isEmpty()) return 0L
        // El ultimo mes suele estar incompleto; se descarta si hay historial suficiente.
        val considerados = if (meses.size > 1) meses.dropLast(1) else meses
        val total = considerados.sumOf { abs(gastoConsumoMes(it)) }
        return total / considerados.size
    }

    internal fun totalTransferencia(nombreCuenta: String, tipo: TipoMovimiento): Long =
        datos.movimientos
            .filter { datos.nombreCuenta(it.cuentaId) == nombreCuenta && it.tipo == tipo }
            .sumOf { it.importeCentavos }

    internal fun totalTransferenciasGlobal(tipo: TipoMovimiento): Long =
        datos.movimientos.filter { it.tipo == tipo }.sumOf { it.importeCentavos }
}
