package com.carlosalbertoxw.ollin.finanzas.data.excel

/* La hoja Balance del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaBalance(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += fila(Celda.Texto("Balance por cuenta", Estilo.TITULO))
    filas += fila(
        Celda.Texto("Saldo vivo = suma de todos los movimientos de la cuenta.", Estilo.TENUE)
    )
    filas += fila()

    var totalLiquido = 0L
    var totalDeuda = 0L
    var totalNoLiquido = 0L

    // Por tipo propio, con el nombre que les pusiste. Los totales de abajo
    // siguen saliendo de la naturaleza de cada cuenta, que es la que dice
    // si su saldo es liquidez o deuda.
    datos.cuentasPorTipo().forEach { (nombreTipo, delTipo) ->
        filas += listOf(
            Celda.Texto(nombreTipo, Estilo.SUBTITULO),
            Celda.Texto("Saldo", Estilo.SUBTITULO),
            Celda.Texto("Movs.", Estilo.SUBTITULO)
        )
        val primeraFilaGrupo = filas.size + 1

        delTipo.forEach { cuenta ->
            val saldo = saldoDe(cuenta.nombre)
            when {
                cuenta.tipo.esDeuda -> totalDeuda += saldo
                cuenta.tipo.esLiquida -> totalLiquido += saldo
                else -> totalNoLiquido += saldo
            }
            filas += listOf(
                Celda.Texto(cuenta.nombre),
                Celda.Formula(
                    "SUMIFS(${rango(colCantidad)},${rango(colCuenta)}," +
                        "${Ooxml.criterioLiteral("\$A${filas.size + 1}")})",
                    cache = centavosADouble(saldo),
                    estilo = if (saldo < 0) Estilo.DINERO_NEGATIVO else Estilo.DINERO
                ),
                Celda.Formula(
                    "COUNTIFS(${rango(colCuenta)}," +
                        "${Ooxml.criterioLiteral("\$A${filas.size + 1}")})",
                    cache = datos.movimientos.count {
                        datos.nombreCuenta(it.cuentaId) == cuenta.nombre
                    }.toDouble(),
                    estilo = Estilo.ENTERO
                )
            )
        }

        val ultimaFilaGrupo = filas.size
        filas += listOf(
            Celda.Texto("Subtotal $nombreTipo", Estilo.NEGRITA),
            Celda.Formula(
                "SUM(B$primeraFilaGrupo:B$ultimaFilaGrupo)",
                cache = centavosADouble(delTipo.sumOf { saldoDe(it.nombre) }),
                estilo = Estilo.DINERO_TOTAL
            )
        )
        filas += fila()
    }

    val patrimonio = totalLiquido + totalDeuda + totalNoLiquido
    val gastoMensual = gastoConsumoMensualPromedio()

    filas += fila(Celda.Texto("Resumen", Estilo.TITULO))
    filas += renglonValor("Liquidez (efectivo + banco + inversion)", totalLiquido)
    filas += renglonValor("Deuda de tarjetas", totalDeuda)
    filas += renglonValor("Patrimonio no liquido", totalNoLiquido)
    filas += listOf(
        Celda.Texto("Patrimonio neto", Estilo.NEGRITA),
        Celda.Numero(centavosADouble(patrimonio), Estilo.DINERO_TOTAL)
    )
    filas += fila()
    filas += listOf(
        Celda.Texto("Gasto de consumo mensual promedio", Estilo.NEGRITA),
        Celda.Numero(centavosADouble(gastoMensual), Estilo.DINERO)
    )
    filas += listOf(
        Celda.Texto("Meses de fondo de emergencia cubiertos", Estilo.NEGRITA),
        Celda.Numero(
            if (gastoMensual > 0) totalLiquido.toDouble() / gastoMensual else 0.0,
            Estilo.NORMAL
        )
    )
    filas += fila(
        Celda.Texto(
            "Solo cuenta la liquidez; el patrimonio no líquido no paga la despensa.",
            Estilo.TENUE
        )
    )

    return Hoja(
        nombre = "Balance",
        filas = filas,
        anchos = listOf(AnchoColumna(1, 40.0), AnchoColumna(2, 18.0), AnchoColumna(3, 10.0))
    )
}

// ---------------------------------------------------- Ingresos - Egresos
