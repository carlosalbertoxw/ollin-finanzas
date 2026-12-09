package com.carlosalbertoxw.ollin.finanzas.domain.model

/**
 * A que movimientos aplica una regla de autocategorizar.
 *
 * Casi todas valen para los dos sentidos, pero hay descripciones que cambian de
 * significado con la direccion: "intereses" es un rendimiento cuando entra y
 * una comision del banco cuando sale. Por eso una regla puede atarse a uno.
 */
enum class AlcanceRegla(val etiqueta: String, val tipo: TipoMovimiento?) {
    CUALQUIERA("Ambas", null),
    ENTRADAS("Entradas", TipoMovimiento.ENTRADA),
    SALIDAS("Salidas", TipoMovimiento.SALIDA)
}

/**
 * La clave de `mapeo_descripcion` leida por partes.
 *
 * En la tabla es un solo texto: la descripcion normalizada, y si la regla solo
 * aplica en un sentido, un sufijo `|ENTRADA` o `|SALIDA`. Asi la busqueda sigue
 * siendo una consulta exacta por indice unico, y la pantalla de reglas puede
 * mostrar y editar las dos mitades por separado.
 */
data class ClaveRegla(val descripcion: String, val alcance: AlcanceRegla) {

    val clave: String
        get() = alcance.tipo?.let { "$descripcion|${it.name}" } ?: descripcion

    companion object {
        fun de(descripcion: String, alcance: AlcanceRegla): ClaveRegla =
            ClaveRegla(descripcion.normalizaClave(), alcance)

        /**
         * Un sufijo que no se reconoce se lee como parte de la descripcion: es
         * lo que habria buscado la importacion, asi que mostrarlo tal cual es
         * mostrar lo que de verdad hace.
         */
        fun lee(clave: String): ClaveRegla {
            val corte = clave.lastIndexOf('|')
            if (corte < 0) return ClaveRegla(clave, AlcanceRegla.CUALQUIERA)
            val sufijo = clave.substring(corte + 1)
            val alcance = AlcanceRegla.entries.firstOrNull { it.tipo?.name == sufijo }
                ?: return ClaveRegla(clave, AlcanceRegla.CUALQUIERA)
            return ClaveRegla(clave.substring(0, corte), alcance)
        }
    }
}

/**
 * La categoria que las reglas le dan a una descripcion: primero la que esta
 * atada a ese sentido, luego la que vale para los dos. Es el mismo orden en que
 * resuelve la importacion, la captura y la reparacion de Salud de los datos.
 */
fun Map<String, Long>.categoriaPara(descripcion: String, tipo: TipoMovimiento): Long? {
    val base = descripcion.normalizaClave()
    if (base.isEmpty()) return null
    return this["$base|${tipo.name}"] ?: this[base]
}
