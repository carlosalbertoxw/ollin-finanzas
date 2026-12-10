package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento

/* La hoja Transferencias del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaTransferencias(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += fila(Celda.Texto("Movimientos internos por cuenta", Estilo.TITULO))
    filas += fila(
        Celda.Texto(
            "El neto global debe dar cero. Si no, falta una pata de alguna transferencia.",
            Estilo.TENUE
        )
    )
    filas += fila()
    filas += listOf(
        Celda.Texto("Cuenta", Estilo.ENCABEZADO),
        Celda.Texto("Entradas", Estilo.ENCABEZADO),
        Celda.Texto("Salidas", Estilo.ENCABEZADO),
        Celda.Texto("Neto", Estilo.ENCABEZADO)
    )

    val primera = filas.size + 1
    datos.cuentas.forEach { cuenta ->
        val f = filas.size + 1
        val entradas = totalTransferencia(cuenta.nombre, TipoMovimiento.TRANSFERENCIA_ENTRADA)
        val salidas = totalTransferencia(cuenta.nombre, TipoMovimiento.TRANSFERENCIA_SALIDA)
        filas += listOf(
            Celda.Texto(cuenta.nombre),
            Celda.Formula(
                "SUMIFS(${rango(colCantidad)},${rango(colCuenta)}," +
                    "${Ooxml.criterioLiteral("\$A$f")},${rango(colTipo)}," +
                    "\"${TipoMovimiento.TRANSFERENCIA_ENTRADA.etiqueta}\")",
                cache = centavosADouble(entradas),
                estilo = Estilo.DINERO
            ),
            Celda.Formula(
                "SUMIFS(${rango(colCantidad)},${rango(colCuenta)}," +
                    "${Ooxml.criterioLiteral("\$A$f")},${rango(colTipo)}," +
                    "\"${TipoMovimiento.TRANSFERENCIA_SALIDA.etiqueta}\")",
                cache = centavosADouble(salidas),
                estilo = Estilo.DINERO
            ),
            Celda.Formula(
                "B$f+C$f",
                cache = centavosADouble(entradas + salidas),
                estilo = Estilo.DINERO
            )
        )
    }
    val ultima = filas.size

    filas += listOf(
        Celda.Texto("Total", Estilo.NEGRITA),
        Celda.Formula(
            "SUM(B$primera:B$ultima)",
            cache = centavosADouble(
                totalTransferenciasGlobal(TipoMovimiento.TRANSFERENCIA_ENTRADA)
            ),
            estilo = Estilo.DINERO_TOTAL
        ),
        Celda.Formula(
            "SUM(C$primera:C$ultima)",
            cache = centavosADouble(
                totalTransferenciasGlobal(TipoMovimiento.TRANSFERENCIA_SALIDA)
            ),
            estilo = Estilo.DINERO_TOTAL
        ),
        Celda.Formula("SUM(D$primera:D$ultima)", cache = 0.0, estilo = Estilo.DINERO_TOTAL)
    )

    return Hoja(
        nombre = "Transferencias",
        filas = filas,
        anchos = listOf(
            AnchoColumna(1, 28.0),
            AnchoColumna(2, 16.0),
            AnchoColumna(3, 16.0),
            AnchoColumna(4, 16.0)
        )
    )
}

// --------------------------------------------------------- Compromisos
