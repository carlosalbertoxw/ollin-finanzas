package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.ClaveRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.Contraparte
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento

/* Diccionarios, Tipos de cuenta, Reglas y Configuracion del libro que arma ExportadorExcel. */

internal fun ExportadorExcel.hojaDiccionarios(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += listOf(
        Celda.Texto("Cuentas", Estilo.ENCABEZADO),
        Celda.Texto("Naturaleza", Estilo.ENCABEZADO),
        Celda.Texto("Categorias", Estilo.ENCABEZADO),
        Celda.Texto("Grupo", Estilo.ENCABEZADO),
        Celda.Texto("Medio", Estilo.ENCABEZADO),
        Celda.Texto("Contraparte", Estilo.ENCABEZADO),
        Celda.Texto("Tipo", Estilo.ENCABEZADO),
        // Al final y no junto a Naturaleza: las validaciones de Registros
        // apuntan a las columnas A, C y G, y meterla en medio las correria.
        Celda.Texto("Tipo de cuenta", Estilo.ENCABEZADO)
    )

    val cuentas = datos.cuentas
    val categorias = datos.categorias.filter { it.padreId != null }
        .ifEmpty { datos.categorias }
    val medios = Medio.entries
    val contrapartes = Contraparte.entries
    val tipos = TipoMovimiento.entries

    val total = maxOf(cuentas.size, categorias.size, medios.size, contrapartes.size, tipos.size)
    for (i in 0 until total) {
        filas += listOf(
            Celda.Texto(cuentas.getOrNull(i)?.nombre.orEmpty()),
            Celda.Texto(cuentas.getOrNull(i)?.tipo?.etiqueta.orEmpty()),
            Celda.Texto(categorias.getOrNull(i)?.nombre.orEmpty()),
            Celda.Texto(
                categorias.getOrNull(i)?.let { hija ->
                    datos.categoriaPorId[hija.padreId]?.nombre.orEmpty()
                }.orEmpty()
            ),
            Celda.Texto(medios.getOrNull(i)?.etiqueta.orEmpty()),
            Celda.Texto(
                contrapartes.getOrNull(i)?.let { "${it.codigo} - ${it.etiqueta}" }.orEmpty()
            ),
            Celda.Texto(tipos.getOrNull(i)?.etiqueta.orEmpty()),
            Celda.Texto(cuentas.getOrNull(i)?.let(datos::nombreTipo).orEmpty())
        )
    }

    return Hoja(
        nombre = "Diccionarios",
        filas = filas,
        anchos = (1..8).map { AnchoColumna(it, 24.0) },
        congelarTrasFila = 1
    )
}

// ------------------------------------------------------ Tipos de cuenta

/**
 * Todos los tipos, tambien los que aun no tienen cuentas: Diccionarios solo
 * nombra el tipo de cada cuenta, y uno vacio no saldria por ahi.
 */
internal fun ExportadorExcel.hojaTiposDeCuenta(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += listOf("Tipo", "Se comporta como", "Orden")
        .map { Celda.Texto(it, Estilo.ENCABEZADO) }
    datos.tiposDeCuenta.sortedBy { it.orden }.forEach { tipo ->
        filas += listOf(
            Celda.Texto(tipo.nombre),
            Celda.Texto(tipo.base.etiqueta),
            Celda.Numero(tipo.orden.toDouble(), Estilo.ENTERO)
        )
    }
    return Hoja(
        nombre = "Tipos de cuenta",
        filas = filas,
        anchos = listOf(AnchoColumna(1, 26.0), AnchoColumna(2, 24.0), AnchoColumna(3, 9.0)),
        congelarTrasFila = 1
    )
}

// --------------------------------------------------------------- Reglas

/**
 * La categoria va con su grupo: dos rubros pueden tener una hija con el
 * mismo nombre, y solo los dos juntos dicen cual es.
 */
internal fun ExportadorExcel.hojaReglas(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += listOf("Descripcion", "Aplica a", "Categoria", "Grupo", "De fabrica")
        .map { Celda.Texto(it, Estilo.ENCABEZADO) }
    datos.reglas
        .mapNotNull { regla ->
            datos.categoriaPorId[regla.categoriaId]?.let { regla to it }
        }
        .sortedBy { (regla, _) -> regla.clave }
        .forEach { (regla, categoria) ->
            val clave = ClaveRegla.lee(regla.clave)
            filas += listOf(
                Celda.Texto(clave.descripcion),
                Celda.Texto(clave.alcance.etiqueta),
                Celda.Texto(categoria.nombre),
                Celda.Texto(datos.nombreCategoria(categoria.padreId)),
                Celda.Texto(if (regla.generadoPorSistema) "Sí" else "No")
            )
        }
    return Hoja(
        nombre = "Reglas",
        filas = filas,
        anchos = listOf(
            AnchoColumna(1, 30.0),
            AnchoColumna(2, 12.0),
            AnchoColumna(3, 24.0),
            AnchoColumna(4, 22.0),
            AnchoColumna(5, 12.0)
        ),
        congelarTrasFila = 1
    )
}

// -------------------------------------------------------- Configuracion

internal fun ExportadorExcel.hojaConfiguracion(): Hoja {
    val filas = mutableListOf<List<Celda>>()
    filas += listOf("Ajuste", "Valor").map { Celda.Texto(it, Estilo.ENCABEZADO) }
    datos.configuracion.forEach { (ajuste, valor) ->
        filas += listOf(Celda.Texto(ajuste), Celda.Texto(valor))
    }
    return Hoja(
        nombre = "Configuracion",
        filas = filas,
        anchos = listOf(AnchoColumna(1, 36.0), AnchoColumna(2, 40.0)),
        congelarTrasFila = 1
    )
}

// -------------------------------------------------------------- Balance
