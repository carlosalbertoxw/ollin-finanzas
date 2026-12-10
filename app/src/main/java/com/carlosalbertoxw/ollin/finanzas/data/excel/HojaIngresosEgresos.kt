package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import java.time.YearMonth
import kotlin.math.abs

/* La hoja Ingresos y egresos del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaIngresosEgresos(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += fila(Celda.Texto("Ingresos y egresos por mes", Estilo.TITULO))
    filas += fila(
        Celda.Texto(
            if (esquema == EsquemaExportacion.EXTENDIDO) {
                "Agrupado por categoría. Las compras de patrimonio van aparte: no son gasto."
            } else {
                "Agrupado por descripción: el modo compacto no exporta categoría."
            },
            Estilo.TENUE
        )
    )
    filas += fila()

    if (esquema == EsquemaExportacion.EXTENDIDO) {
        bloquePorCategoria(filas, TipoCategoria.GASTO, TipoMovimiento.SALIDA, "Gastos")
        filas += fila()
        bloquePorCategoria(
            filas,
            TipoCategoria.PATRIMONIO,
            TipoMovimiento.SALIDA,
            "Compra de patrimonio (no es gasto)"
        )
        filas += fila()
        bloquePorCategoria(filas, TipoCategoria.INGRESO, TipoMovimiento.ENTRADA, "Ingresos")
    } else {
        bloquePorDescripcion(filas, TipoMovimiento.SALIDA, "Egresos")
        filas += fila()
        bloquePorDescripcion(filas, TipoMovimiento.ENTRADA, "Ingresos")
    }

    filas += fila()
    bloqueFlujoNeto(filas)

    return Hoja(
        nombre = "Ingresos - Egresos",
        filas = filas,
        anchos = listOf(
            AnchoColumna(1, 34.0)
        ) + (2..(meses.size + 2)).map { AnchoColumna(it, 14.0) },
        congelarTrasFila = 0
    )
}

private fun ExportadorExcel.encabezadoMeses(etiquetaPrimera: String): List<Celda> =
    listOf(Celda.Texto(etiquetaPrimera, Estilo.ENCABEZADO)) +
        meses.map { Celda.Texto(it.toString(), Estilo.ENCABEZADO) } +
        Celda.Texto("Total", Estilo.ENCABEZADO)

private fun ExportadorExcel.bloquePorCategoria(
    filas: MutableList<List<Celda>>,
    tipoCategoria: TipoCategoria,
    tipoMovimiento: TipoMovimiento,
    titulo: String
) {
    filas += fila(Celda.Texto(titulo, Estilo.SUBTITULO))
    filas += encabezadoMeses("Categoria")

    val grupos = datos.agrupadasPorPadre(tipoCategoria)
    val filasHijas = mutableListOf<Int>()

    grupos.forEach { (padre, hijas) ->
        if (hijas.isEmpty()) return@forEach
        filas += fila(Celda.Texto(padre.nombre, Estilo.NEGRITA))
        hijas.forEach { hija ->
            val numeroFila = filas.size + 1
            filasHijas += numeroFila
            filas += renglonCategoria(hija, tipoMovimiento, numeroFila)
        }
    }

    // Total del bloque: suma solo las filas hoja, sin duplicar los padres.
    val totalFila = mutableListOf<Celda>(Celda.Texto("Total $titulo", Estilo.NEGRITA))
    meses.forEachIndexed { i, ym ->
        val letra = Ooxml.letraColumna(i + 2)
        val expr = if (filasHijas.isEmpty()) {
            "0"
        } else {
            filasHijas.joinToString("+") { "$letra$it" }
        }
        totalFila += Celda.Formula(
            expr,
            cache = centavosADouble(
                datos.categorias.filter { it.tipo == tipoCategoria && it.padreId != null }
                    .sumOf { totalCategoriaMes(it.id, tipoMovimiento, ym) }
            ),
            estilo = Estilo.DINERO_TOTAL
        )
    }
    val letraTotal = Ooxml.letraColumna(meses.size + 2)
    totalFila += Celda.Formula(
        if (filasHijas.isEmpty()) "0" else filasHijas.joinToString("+") { "$letraTotal$it" },
        cache = centavosADouble(
            datos.categorias.filter { it.tipo == tipoCategoria && it.padreId != null }
                .sumOf { cat -> meses.sumOf { totalCategoriaMes(cat.id, tipoMovimiento, it) } }
        ),
        estilo = Estilo.DINERO_TOTAL
    )
    filas += totalFila
}

/**
 * Un renglon de categoria. Necesita saber en que fila va a caer porque las
 * formulas SUMIFS toman el nombre de la categoria de su propia celda A,
 * asi el usuario puede renombrarla en la hoja y el calculo la sigue.
 */
private fun ExportadorExcel.renglonCategoria(
    categoria: Categoria,
    tipo: TipoMovimiento,
    numeroFila: Int
): List<Celda> {
    // Sin sangria: el texto de esta celda es el criterio literal del SUMIFS,
    // y "   Gasolina" no coincidiria con "Gasolina" en la columna Categoria.
    val fila = mutableListOf<Celda>(Celda.Texto(categoria.nombre))
    meses.forEach { ym ->
        fila += Celda.Formula(
            sumifsMes(criterioGrupo = "\$A$numeroFila", tipo = tipo, ym = ym),
            cache = centavosADouble(totalCategoriaMes(categoria.id, tipo, ym)),
            estilo = Estilo.DINERO
        )
    }
    val ultimaColumnaMes = Ooxml.letraColumna(meses.size + 1)
    fila += Celda.Formula(
        "SUM(B$numeroFila:$ultimaColumnaMes$numeroFila)",
        cache = centavosADouble(meses.sumOf { totalCategoriaMes(categoria.id, tipo, it) }),
        estilo = Estilo.DINERO_TOTAL
    )
    return fila
}

private fun ExportadorExcel.bloquePorDescripcion(
    filas: MutableList<List<Celda>>,
    tipo: TipoMovimiento,
    titulo: String
) {
    filas += fila(Celda.Texto(titulo, Estilo.SUBTITULO))
    filas += encabezadoMeses("Descripcion")

    val descripciones = datos.movimientos
        .filter { it.tipo == tipo }
        .groupBy { it.descripcion }
        .mapValues { (_, lista) -> lista.sumOf { it.importeCentavos } }
        .entries.sortedBy { abs(it.value) * -1 }

    descripciones.forEach { (descripcion, _) ->
        val fila = mutableListOf<Celda>(Celda.Texto(descripcion))
        meses.forEach { ym ->
            val valor = datos.movimientos
                .filter {
                    it.tipo == tipo &&
                        it.descripcion == descripcion &&
                        YearMonth.from(it.fecha) == ym
                }
                .sumOf { it.importeCentavos }
            fila += Celda.Numero(centavosADouble(valor), Estilo.DINERO)
        }
        fila += Celda.Numero(
            centavosADouble(
                datos.movimientos.filter { it.tipo == tipo && it.descripcion == descripcion }
                    .sumOf { it.importeCentavos }
            ),
            Estilo.DINERO_TOTAL
        )
        filas += fila
    }
}

private fun ExportadorExcel.bloqueFlujoNeto(filas: MutableList<List<Celda>>) {
    filas += fila(Celda.Texto("Flujo del mes", Estilo.SUBTITULO))
    filas += encabezadoMeses("Concepto")

    val ingresos = meses.map { totalTipoMes(TipoMovimiento.ENTRADA, it) }
    val consumo = meses.map { gastoConsumoMes(it) }
    val patrimonio = meses.map { compraPatrimonioMes(it) }

    filas += renglonSerie("Ingresos", ingresos)
    filas += renglonSerie("Gasto de consumo", consumo)
    filas += renglonSerie("Compra de patrimonio", patrimonio)
    filas += renglonSerie(
        "Neto (ingresos - consumo)",
        ingresos.indices.map { ingresos[it] + consumo[it] }
    )

    val tasas = ingresos.indices.map {
        if (ingresos[it] <= 0L) {
            0.0
        } else {
            (ingresos[it] + consumo[it]).toDouble() / ingresos[it]
        }
    }
    val filaTasa = mutableListOf<Celda>(Celda.Texto("Tasa de ahorro", Estilo.NEGRITA))
    tasas.forEach { filaTasa += Celda.Numero(it, Estilo.PORCENTAJE) }
    val tasaGlobal = ingresos.sum().let {
        if (it <= 0L) 0.0 else (it + consumo.sum()).toDouble() / it
    }
    filaTasa += Celda.Numero(tasaGlobal, Estilo.PORCENTAJE_TOTAL)
    filas += filaTasa
}

private fun ExportadorExcel.renglonSerie(etiqueta: String, valores: List<Long>): List<Celda> {
    val fila = mutableListOf<Celda>(Celda.Texto(etiqueta, Estilo.NEGRITA))
    valores.forEach { fila += Celda.Numero(centavosADouble(it), Estilo.DINERO) }
    fila += Celda.Numero(centavosADouble(valores.sum()), Estilo.DINERO_TOTAL)
    return fila
}

// --------------------------------------------------------- Presupuesto
