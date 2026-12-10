package com.carlosalbertoxw.ollin.finanzas.data.excel

import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.Contraparte
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs

/*
 * La hoja Registros, de la celda a la fila: que columna es cual, como se lee
 * cada celda y que se corrige al leer --tipos que contradicen al signo del
 * importe, transferencias a medias--. Nada de aqui toca la base: lo escribe
 * ImportadorExcel, dentro de su transaccion.
 */

private val SINONIMOS: Map<String, List<String>> = mapOf(
    "fecha" to listOf("fecha", "date", "dia"),
    "cantidad" to listOf("cantidad", "importe", "monto", "amount"),
    "cuenta" to listOf("cuenta", "account"),
    "categoria" to listOf("categoria", "category", "rubro"),
    "descripcion" to listOf("descripcion", "concepto", "detalle", "description"),
    "medio" to listOf("medio", "forma de pago", "metodo"),
    "contraparte" to listOf("contraparte", "persona"),
    "tipo" to listOf("tipo", "type", "movimiento"),
    "nota" to listOf("nota", "notas", "comentario"),
    "compromiso" to listOf("compromiso")
)

/** Fila intermedia: ya interpretada pero todavia sin ids de base. */
internal data class FilaCruda(
    val numeroFila: Int,
    val fecha: LocalDate,
    val importeCentavos: Long,
    val cuenta: String,
    val categoria: String?,
    val descripcion: String,
    val medio: Medio,
    val tipo: TipoMovimiento,
    val contraparteArchivo: Contraparte?,
    val nota: String?
)

/** La hoja buena es la que trae, al menos, Fecha + Cantidad + Cuenta. */
internal fun eligeHojaDeDatos(libro: LibroLeido): HojaLeida? {
    val preferida = libro.hoja("Registros")
    if (preferida != null && mapaColumnas(preferida).esUtilizable()) return preferida
    return libro.hojas.firstOrNull { mapaColumnas(it).esUtilizable() }
}

private class MapaColumnas(private val indices: Map<String, Int>) {
    operator fun get(clave: String): Int? = indices[clave]
    fun esUtilizable(): Boolean = indices.containsKey(
        "fecha"
    ) && indices.containsKey("cantidad") && indices.containsKey("cuenta")
}

private fun mapaColumnas(hoja: HojaLeida): MapaColumnas {
    val encabezado = hoja.filas.firstOrNull() ?: return MapaColumnas(emptyMap())
    val indices = mutableMapOf<String, Int>()
    encabezado.forEachIndexed { i, celda ->
        val texto = celda.comoTexto()?.normalizaClave() ?: return@forEachIndexed
        SINONIMOS.forEach { (clave, alias) ->
            if (!indices.containsKey(clave) && alias.any { it == texto }) indices[clave] = i
        }
    }
    return MapaColumnas(indices)
}

internal class Lectura(val filas: List<FilaCruda>, val omitidos: Int)

/**
 * Interpreta cada renglon con las columnas que se reconocieron. Uno sin
 * fecha, cantidad o cuenta no se puede ubicar en el libro: se omite y se
 * dice en que renglon estaba.
 */
internal fun leeRenglones(hoja: HojaLeida, diagnosticos: MutableList<Diagnostico>): Lectura {
    val columnas = mapaColumnas(hoja)
    val crudas = mutableListOf<FilaCruda>()
    var omitidos = 0

    hoja.filas.drop(1).forEachIndexed { indice, fila ->
        val numeroFila = indice + 2
        if (fila.all { it.estaVacia }) return@forEachIndexed

        fun celda(clave: String): CeldaLeida? = columnas[clave]?.let { fila.getOrNull(it) }

        val fecha = celda("fecha")?.let(::leeFecha)
        val importe = celda("cantidad")?.let(::leeImporte)
        val cuenta = celda("cuenta")?.comoTexto()?.trim()

        if (fecha == null || importe == null || cuenta.isNullOrBlank()) {
            omitidos++
            diagnosticos += Diagnostico(
                Severidad.AVISO,
                "Renglon incompleto (falta fecha, cantidad o cuenta). Se omitio.",
                numeroFila
            )
            return@forEachIndexed
        }

        val descripcion = celda("descripcion")?.comoTexto()?.trim().orEmpty()
        val tipo = celda("tipo")?.comoTexto()?.let(TipoMovimiento::desdeEtiqueta)
            ?: infiereTipo(importe, descripcion)

        crudas += FilaCruda(
            numeroFila = numeroFila,
            fecha = fecha,
            importeCentavos = importe,
            cuenta = cuenta,
            categoria = celda("categoria")?.comoTexto()?.trim()?.ifBlank { null },
            descripcion = descripcion.ifBlank { "(sin descripcion)" },
            medio = celda("medio")?.comoTexto()?.let(Medio::desdeEtiqueta) ?: Medio.ELECTRONICO,
            tipo = tipo,
            contraparteArchivo = celda("contraparte")?.let(::leeContraparte),
            nota = celda("nota")?.comoTexto()?.trim()?.ifBlank { null }
        )
    }
    return Lectura(crudas, omitidos)
}

internal class Alineado(val filas: List<FilaCruda>, val corregidos: Int)

/**
 * El signo del importe manda sobre el Tipo escrito: si se contradicen, se
 * voltea el tipo y el importe no se toca. Los internos (saldo inicial,
 * ajuste de valor) aceptan cualquier signo.
 */
internal fun alineaTipos(
    filas: List<FilaCruda>,
    opciones: OpcionesImportacion,
    diagnosticos: MutableList<Diagnostico>
): Alineado {
    if (!opciones.corregirTipoSegunSigno) return Alineado(filas, 0)
    var corregidos = 0
    val alineadas = filas.map { fila ->
        val esperado = fila.tipo.signoEsperado
        if (esperado == 0 || fila.importeCentavos == 0L) return@map fila
        val real = if (fila.importeCentavos > 0) 1 else -1
        if (real == esperado) return@map fila

        val nuevo = when (fila.tipo) {
            TipoMovimiento.TRANSFERENCIA_ENTRADA -> TipoMovimiento.TRANSFERENCIA_SALIDA

            TipoMovimiento.TRANSFERENCIA_SALIDA -> TipoMovimiento.TRANSFERENCIA_ENTRADA

            TipoMovimiento.ENTRADA -> TipoMovimiento.SALIDA

            TipoMovimiento.SALIDA -> TipoMovimiento.ENTRADA

            // Los internos aceptan cualquier signo: revaluar sube, depreciar baja.
            TipoMovimiento.BALANCE_INICIAL, TipoMovimiento.AJUSTE_VALOR -> fila.tipo
        }
        corregidos++
        diagnosticos += Diagnostico(
            Severidad.AVISO,
            "El tipo decia \"${fila.tipo.etiqueta}\" pero el importe es " +
                "${if (real > 0) "positivo" else "negativo"}. " +
                "Se corrigio a \"${nuevo.etiqueta}\"; el importe no se tocó.",
            fila.numeroFila
        )
        fila.copy(tipo = nuevo)
    }
    return Alineado(alineadas, corregidos)
}

internal class Emparejado(
    /** numeroFila -> grupo de transferencia que comparten las dos patas. */
    val grupos: Map<Int, String>,
    val emparejadas: Int,
    val huerfanas: Int
)

/**
 * Junta cada salida de transferencia con una entrada de la misma fecha e
 * importe. Primero exige ademas la misma descripcion y despues la afloja,
 * para que una pareja floja no le gane el lugar a una exacta.
 */
internal fun emparejaTransferencias(
    filas: List<FilaCruda>,
    opciones: OpcionesImportacion,
    diagnosticos: MutableList<Diagnostico>
): Emparejado {
    if (!opciones.emparejarTransferencias) return Emparejado(emptyMap(), 0, 0)

    val grupos = HashMap<Int, String>()
    var emparejadas = 0
    val salidas = filas.filter { it.tipo == TipoMovimiento.TRANSFERENCIA_SALIDA }
        .toMutableList()
    val entradas = filas.filter { it.tipo == TipoMovimiento.TRANSFERENCIA_ENTRADA }
        .toMutableList()

    listOf(true, false).forEach { exigeDescripcion ->
        val iterador = salidas.iterator()
        while (iterador.hasNext()) {
            val salida = iterador.next()
            val pareja = entradas.firstOrNull { entrada ->
                entrada.fecha == salida.fecha &&
                    abs(entrada.importeCentavos) == abs(salida.importeCentavos) &&
                    (!exigeDescripcion || entrada.descripcion == salida.descripcion)
            } ?: continue
            val uuid = UUID.randomUUID().toString()
            grupos[salida.numeroFila] = uuid
            grupos[pareja.numeroFila] = uuid
            entradas.remove(pareja)
            iterador.remove()
            emparejadas++
        }
    }

    val huerfanas = salidas.size + entradas.size
    if (huerfanas > 0) {
        diagnosticos += Diagnostico(
            Severidad.AVISO,
            "Quedaron $huerfanas patas de transferencia sin pareja. " +
                "Suelen ser movimientos que salen de una cuenta que no está registrada."
        )
    }
    return Emparejado(grupos, emparejadas, huerfanas)
}

internal fun tipoSegunUso(tipos: List<TipoMovimiento>?): TipoCategoria = when {
    tipos.isNullOrEmpty() -> TipoCategoria.GASTO
    tipos.all { it == TipoMovimiento.ENTRADA } -> TipoCategoria.INGRESO
    tipos.all { it.esTransferencia || it.esInterno } -> TipoCategoria.TRASPASO
    else -> TipoCategoria.GASTO
}

private fun leeFecha(celda: CeldaLeida): LocalDate? = LectorCatalogos.fecha(celda)

private fun leeImporte(celda: CeldaLeida): Long? = LectorCatalogos.centavos(celda)

private fun leeContraparte(celda: CeldaLeida): Contraparte? {
    celda.numero?.let { return Contraparte.desdeCodigo(it.toInt()) }
    val texto = celda.texto?.normalizaClave() ?: return null
    return when {
        texto.startsWith(
            "1"
        ) || texto.contains("propia") || texto.contains("mis cuentas") -> Contraparte.PROPIA

        texto.startsWith("2") || texto.contains("tercero") -> Contraparte.TERCERO

        else -> null
    }
}

// ------------------------------------------------------------ inferencia

private fun infiereTipo(importeCentavos: Long, descripcion: String): TipoMovimiento {
    val clave = descripcion.normalizaClave()
    if (clave.contains("balance inicial") || clave.contains("saldo inicial")) {
        return TipoMovimiento.BALANCE_INICIAL
    }
    // Sin columna Tipo, una revaluacion se reconoce por como la escribiste.
    if (clave.contains("ajuste de valor") || clave.contains("revaluacion") ||
        clave.contains("depreciacion") || clave.contains("plusvalia")
    ) {
        return TipoMovimiento.AJUSTE_VALOR
    }
    val esTraspaso = clave.contains("transferencia") || clave.contains("traspaso") ||
        clave.contains("pago tarjeta") || clave.contains("pago de tarjeta")
    return when {
        esTraspaso && importeCentavos >= 0 -> TipoMovimiento.TRANSFERENCIA_ENTRADA
        esTraspaso -> TipoMovimiento.TRANSFERENCIA_SALIDA
        importeCentavos >= 0 -> TipoMovimiento.ENTRADA
        else -> TipoMovimiento.SALIDA
    }
}

internal fun infiereTipoCuenta(nombre: String): TipoCuenta {
    val clave = nombre.normalizaClave()
    return when {
        clave.contains("msi") || clave.contains("meses sin") -> TipoCuenta.CREDITO_MSI

        // "Prestamo a Juan" es dinero tuyo que va a volver: una cuenta por
        // cobrar, no una deuda. Va antes del caso general, que si es deuda.
        // El espacio final evita que "Prestamo Afirme" caiga aqui.
        clave.contains("prestamo a ") || clave.contains("prestamo para ") ||
            clave.contains("por cobrar") -> TipoCuenta.ACTIVO

        clave.contains("tarjeta") || clave.contains("credito") ||
            clave.contains("prestamo") || clave.contains("hipoteca") ||
            clave.contains("financiamiento") -> TipoCuenta.CREDITO

        clave.contains(
            "cartera"
        ) || clave.contains("efectivo") || clave.contains("caja") -> TipoCuenta.EFECTIVO

        clave.contains(
            "terreno"
        ) || clave.contains("cripto") || clave.contains("inmueble") -> TipoCuenta.ACTIVO

        else -> TipoCuenta.DEBITO
    }
}

/**
 * Solo lo que parece tarjeta queda atado al medio electronico. Un prestamo
 * familiar comparte tipo con la tarjeta pero si recibe dinero en mano, y
 * atarlo haria que la revision marcara como error un dato correcto.
 */
internal fun infiereSoloElectronico(nombre: String, tipo: TipoCuenta): Boolean {
    if (!tipo.esDeuda) return false
    val clave = nombre.normalizaClave()
    return clave.contains("tarjeta") || clave.contains("msi") || clave.contains("meses sin")
}

internal fun tipoCategoriaPara(tipo: TipoMovimiento): TipoCategoria = when (tipo) {
    TipoMovimiento.ENTRADA -> TipoCategoria.INGRESO
    TipoMovimiento.SALIDA -> TipoCategoria.GASTO
    else -> TipoCategoria.TRASPASO
}

/**
 * La contraparte se deduce del tipo, no se pregunta: un traspaso entre tus
 * cuentas es propio y un ingreso o gasto involucra a alguien mas.
 */
internal fun derivaContraparte(tipo: TipoMovimiento): Contraparte =
    // Un traspaso o un saldo de apertura mueve dinero tuyo de un lado a otro.
    // Una entrada o una salida, por definicion, cruza contra alguien mas.
    if (tipo.esTransferencia || tipo.esInterno) {
        Contraparte.PROPIA
    } else {
        Contraparte.TERCERO
    }
