package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria

/* La hoja Compromisos del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaCompromisos(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += fila(Celda.Texto("Compromisos por venir", Estilo.TITULO))
    filas += fila(
        Celda.Texto("Lo que ya está comprometido y todavía no se ha pagado.", Estilo.TENUE)
    )
    filas += fila()

    if (datos.compromisos.isEmpty()) {
        filas += fila(Celda.Texto("Sin compromisos registrados.", Estilo.TENUE))
        return Hoja("Compromisos", filas, listOf(AnchoColumna(1, 40.0)))
    }

    // La categoria viaja aunque no se vea en la vigilancia del mes: es lo
    // unico que dice a que rubro pertenece el pago, y sin ella el
    // compromiso vuelve de la importacion sin clasificar.
    filas += listOf(
        Celda.Texto("Compromiso", Estilo.ENCABEZADO),
        Celda.Texto("Cuenta", Estilo.ENCABEZADO),
        Celda.Texto("Categoria", Estilo.ENCABEZADO),
        Celda.Texto("Monto", Estilo.ENCABEZADO),
        Celda.Texto("Periodicidad", Estilo.ENCABEZADO),
        Celda.Texto("Proximo pago", Estilo.ENCABEZADO),
        Celda.Texto("Pagos restantes", Estilo.ENCABEZADO),
        Celda.Texto("Saldo pendiente", Estilo.ENCABEZADO)
    )

    val primera = filas.size + 1
    datos.compromisos.sortedBy { it.proximoPago }.forEach { c ->
        val restantes = c.pagosRestantes
        val proximo = c.proximoPago
        filas += listOf(
            Celda.Texto(c.nombre),
            Celda.Texto(c.cuentaId?.let { datos.nombreCuenta(it) }.orEmpty()),
            Celda.Texto(datos.nombreCategoria(c.categoriaId)),
            Celda.Numero(centavosADouble(c.montoCentavos), Estilo.DINERO),
            Celda.Texto(c.periodicidad.etiqueta),
            Celda.Fecha(proximo),
            if (restantes != null) {
                Celda.Numero(restantes.toDouble(), Estilo.ENTERO)
            } else {
                Celda.Texto("indefinido", Estilo.TENUE)
            },
            if (restantes != null) {
                Celda.Numero(centavosADouble(c.montoCentavos * restantes), Estilo.DINERO)
            } else {
                Celda.Texto("-", Estilo.TENUE)
            }
        )
    }
    val ultima = filas.size
    filas += listOf(
        Celda.Texto("Total comprometido", Estilo.NEGRITA),
        Celda.Vacia,
        Celda.Vacia,
        Celda.Vacia,
        Celda.Vacia,
        Celda.Vacia,
        Celda.Vacia,
        Celda.Formula(
            "SUM(H$primera:H$ultima)",
            cache = centavosADouble(
                datos.compromisos.sumOf { c -> c.montoCentavos * (c.pagosRestantes ?: 0) }
            ),
            estilo = Estilo.DINERO_TOTAL
        )
    )

    return Hoja(
        nombre = "Compromisos",
        filas = filas,
        anchos = listOf(
            AnchoColumna(1, 28.0),
            AnchoColumna(2, 22.0),
            AnchoColumna(3, 22.0),
            AnchoColumna(4, 14.0),
            AnchoColumna(5, 14.0),
            AnchoColumna(6, 14.0),
            AnchoColumna(7, 14.0),
            AnchoColumna(8, 16.0)
        )
    )
}

// ------------------------------------------------------------- utiles
