package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import java.time.YearMonth
import kotlin.math.abs

/* La hoja Presupuesto del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaPresupuesto(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += fila(Celda.Texto("Presupuesto contra realidad", Estilo.TITULO))
    filas += fila(
        Celda.Texto(
            "Meta positiva. Real en valor absoluto. Desviacion negativa = te pasaste.",
            Estilo.TENUE
        )
    )
    filas += fila()

    if (datos.presupuestos.isEmpty()) {
        filas += fila(Celda.Texto("Todavía no hay metas capturadas.", Estilo.TENUE))
        filas += fila(
            Celda.Texto(
                "Defínelas en Ollin Finanzas, pestaña Presupuesto, y vuelve a exportar.",
                Estilo.TENUE
            )
        )
        return Hoja("Presupuesto", filas, listOf(AnchoColumna(1, 40.0)))
    }

    val porPeriodo = datos.presupuestos.groupBy { YearMonth.of(it.anio, it.mes) }.toSortedMap()

    porPeriodo.forEach { (ym, lista) ->
        filas += fila(Celda.Texto(ym.toString(), Estilo.SUBTITULO))
        filas += listOf(
            Celda.Texto("Categoria", Estilo.ENCABEZADO),
            Celda.Texto("Meta", Estilo.ENCABEZADO),
            Celda.Texto("Real", Estilo.ENCABEZADO),
            Celda.Texto("Desviacion", Estilo.ENCABEZADO),
            Celda.Texto("Avance", Estilo.ENCABEZADO)
        )
        lista.sortedByDescending { it.montoCentavos }.forEach { p ->
            val categoria = datos.categoriaPorId[p.categoriaId] ?: return@forEach
            val tipoMov = if (categoria.tipo == TipoCategoria.INGRESO) {
                TipoMovimiento.ENTRADA
            } else {
                TipoMovimiento.SALIDA
            }
            val real = abs(totalCategoriaMes(p.categoriaId, tipoMov, ym))
            val n = filas.size + 1
            filas += listOf(
                Celda.Texto(categoria.nombre),
                Celda.Numero(centavosADouble(p.montoCentavos), Estilo.DINERO),
                Celda.Formula(
                    "ABS(${sumifsMes("\$A$n", tipoMov, ym)})",
                    cache = centavosADouble(real),
                    estilo = Estilo.DINERO
                ),
                Celda.Formula(
                    "B$n-C$n",
                    cache = centavosADouble(p.montoCentavos - real),
                    estilo = if (p.montoCentavos - real < 0) {
                        Estilo.DINERO_NEGATIVO
                    } else {
                        Estilo.DINERO
                    }
                ),
                Celda.Formula(
                    "IF(B$n=0,0,C$n/B$n)",
                    cache = if (p.montoCentavos == 0L) {
                        0.0
                    } else {
                        real.toDouble() / p.montoCentavos
                    },
                    estilo = Estilo.PORCENTAJE
                )
            )
        }
        filas += fila()
    }

    return Hoja(
        nombre = "Presupuesto",
        filas = filas,
        anchos = listOf(
            AnchoColumna(1, 32.0),
            AnchoColumna(2, 14.0),
            AnchoColumna(3, 14.0),
            AnchoColumna(4, 14.0),
            AnchoColumna(5, 10.0)
        )
    )
}

// ------------------------------------------------------- Transferencias
