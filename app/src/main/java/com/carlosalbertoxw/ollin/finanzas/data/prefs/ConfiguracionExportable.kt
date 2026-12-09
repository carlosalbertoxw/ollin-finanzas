package com.carlosalbertoxw.ollin.finanzas.data.prefs

import com.carlosalbertoxw.ollin.finanzas.data.excel.EsquemaExportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.HojaExportable
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave

/**
 * Las preferencias de Ajustes que viajan en la hoja Configuracion del .xlsx,
 * como renglones `Ajuste | Valor`.
 *
 * Solo lo que es una eleccion de quien usa la app. **Nunca el candado** —ni
 * el modo, ni la huella del PIN, ni su sal, ni los intentos fallidos—: el
 * libro sale sin cifrar, y un candado que se restaura desde una hoja de
 * calculo se podria quitar editandola. Se pone a mano en cada telefono.
 * Tampoco lo que es estado y no eleccion: cuando se respaldo, que version se
 * aviso, el ultimo archivo abierto.
 *
 * Los valores se escriben como se leen en pantalla ("Oscuro", "Sí", "09:00")
 * para que la hoja se entienda sin manual, y se leen con la misma tolerancia
 * que el resto de la importacion: sin importar acentos ni mayusculas. Lo que
 * no se entiende se deja como estaba en vez de adivinarlo.
 */
object ConfiguracionExportable {

    const val TEMA = "Tema"
    const val COLOR_DINAMICO = "Color dinámico"
    const val SALDO_INICIAL = "Mostrar saldo inicial al capturar"
    const val TUTORIALES = "Mostrar tutoriales"
    const val HORA_AVISO = "Hora del aviso de compromisos"
    const val BUSCAR_ACTUALIZACIONES = "Buscar versiones nuevas"
    const val RECUERDA_RESPALDO = "Recordar el respaldo cada semana"
    const val ESQUEMA = "Esquema de exportación"
    const val HOJAS = "Hojas a exportar"
    const val CORREGIR = "Corregir al importar"
    const val REEMPLAZAR = "Reemplazar todo al importar"

    fun filas(a: Ajustes): List<Pair<String, String>> = listOf(
        TEMA to when (a.temaOscuro) {
            true -> "Oscuro"
            false -> "Claro"
            null -> "Sistema"
        },
        COLOR_DINAMICO to siNo(a.colorDinamico),
        SALDO_INICIAL to siNo(a.muestraSaldoInicial),
        TUTORIALES to siNo(a.muestraTutoriales),
        HORA_AVISO to "%02d:%02d".format(a.horaAviso, a.minutoAviso),
        BUSCAR_ACTUALIZACIONES to siNo(a.buscarActualizaciones),
        RECUERDA_RESPALDO to siNo(a.recuerdaRespaldo),
        ESQUEMA to a.esquema.etiqueta,
        HOJAS to HojaExportable.normaliza(a.hojas)
            .sortedBy { it.ordinal }
            .joinToString(", ") { it.titulo },
        CORREGIR to siNo(a.corregirAlImportar),
        REEMPLAZAR to siNo(a.reemplazarAlImportar)
    )

    private fun siNo(valor: Boolean) = if (valor) "Sí" else "No"

    internal fun leeSiNo(texto: String): Boolean? = when (texto.normalizaClave()) {
        "si", "verdadero", "true", "1", "encendido" -> true
        "no", "falso", "false", "0", "apagado" -> false
        else -> null
    }

    /** "Sistema" es nulo dentro de [Opcion]: no es lo mismo que no entenderlo. */
    internal fun leeTema(texto: String): Opcion<Boolean?>? = when (texto.normalizaClave()) {
        "sistema", "automatico", "el del sistema" -> Opcion(null)
        "oscuro" -> Opcion(true)
        "claro" -> Opcion(false)
        else -> null
    }

    /**
     * "09:00" como se exporta, o la fraccion de dia en que lo convierte Excel
     * si alguien edito la celda: 0.375 son las nueve.
     */
    internal fun leeHora(texto: String): Pair<Int, Int>? {
        Regex("""^(\d{1,2}):(\d{2})$""").find(texto.trim())?.let { m ->
            val hora = m.groupValues[1].toInt()
            val minuto = m.groupValues[2].toInt()
            return if (hora in 0..23 && minuto in 0..59) hora to minuto else null
        }
        val fraccion = texto.trim().toDoubleOrNull() ?: return null
        if (fraccion < 0.0 || fraccion >= 1.0) return null
        val minutos = Math.round(fraccion * 24 * 60).toInt().coerceAtMost(23 * 60 + 59)
        return minutos / 60 to minutos % 60
    }

    internal fun leeEsquema(texto: String): EsquemaExportacion? {
        val clave = texto.normalizaClave()
        return EsquemaExportacion.entries.firstOrNull {
            it.etiqueta.normalizaClave() == clave || it.name.normalizaClave() == clave
        }
    }

    /** Las que no se reconocen se ignoran; si no se reconoce ninguna, nada. */
    internal fun leeHojas(texto: String): Set<HojaExportable>? {
        val elegidas = texto.split(',', ';').mapNotNull { parte ->
            val clave = parte.normalizaClave()
            HojaExportable.entries.firstOrNull {
                it.titulo.normalizaClave() == clave || it.name.normalizaClave() == clave
            }
        }.toSet()
        return elegidas.takeIf { it.isNotEmpty() }
    }
}

/** Un valor que puede ser nulo a proposito, para distinguirlo de "no se entendio". */
data class Opcion<T>(val valor: T)

/**
 * Lo que la hoja Configuracion cambio: los ajustes que se aplicaron, por su
 * nombre en la hoja, y la hora del aviso si vino, para reprogramarlo.
 */
data class ConfiguracionAplicada(
    val ajustes: List<String> = emptyList(),
    val horaDeAviso: Pair<Int, Int>? = null
)

/**
 * Aplica lo que trajo la hoja Configuracion. Cada renglon se busca por su
 * nombre sin importar acentos ni mayusculas; uno que no se reconoce, o cuyo
 * valor no se entiende, se salta y lo demas se aplica igual.
 */
suspend fun AjustesRepositorio.aplicaConfiguracion(
    valores: Map<String, String>
): ConfiguracionAplicada {
    val nombres = ConfiguracionExportable
    val porClave = valores.mapKeys { it.key.normalizaClave() }
    fun valor(nombre: String): String? = porClave[nombre.normalizaClave()]

    val aplicados = mutableListOf<String>()
    var hora: Pair<Int, Int>? = null

    valor(nombres.TEMA)?.let(nombres::leeTema)?.let {
        guardaTema(it.valor)
        aplicados += nombres.TEMA
    }
    valor(nombres.COLOR_DINAMICO)?.let(nombres::leeSiNo)?.let {
        guardaColorDinamico(it)
        aplicados += nombres.COLOR_DINAMICO
    }
    valor(nombres.SALDO_INICIAL)?.let(nombres::leeSiNo)?.let {
        guardaMuestraSaldoInicial(it)
        aplicados += nombres.SALDO_INICIAL
    }
    valor(nombres.TUTORIALES)?.let(nombres::leeSiNo)?.let {
        guardaMuestraTutoriales(it)
        aplicados += nombres.TUTORIALES
    }
    valor(nombres.HORA_AVISO)?.let(nombres::leeHora)?.let { (h, m) ->
        guardaHoraDeAviso(h, m)
        hora = h to m
        aplicados += nombres.HORA_AVISO
    }
    valor(nombres.BUSCAR_ACTUALIZACIONES)?.let(nombres::leeSiNo)?.let {
        guardaBuscarActualizaciones(it)
        aplicados += nombres.BUSCAR_ACTUALIZACIONES
    }
    valor(nombres.RECUERDA_RESPALDO)?.let(nombres::leeSiNo)?.let {
        guardaRecuerdaRespaldo(it, System.currentTimeMillis())
        aplicados += nombres.RECUERDA_RESPALDO
    }
    valor(nombres.ESQUEMA)?.let(nombres::leeEsquema)?.let {
        guardaEsquema(it)
        aplicados += nombres.ESQUEMA
    }
    valor(nombres.HOJAS)?.let(nombres::leeHojas)?.let {
        guardaHojas(it)
        aplicados += nombres.HOJAS
    }
    valor(nombres.CORREGIR)?.let(nombres::leeSiNo)?.let {
        guardaCorregir(it)
        aplicados += nombres.CORREGIR
    }
    valor(nombres.REEMPLAZAR)?.let(nombres::leeSiNo)?.let {
        guardaReemplazar(it)
        aplicados += nombres.REEMPLAZAR
    }
    return ConfiguracionAplicada(aplicados, hora)
}
