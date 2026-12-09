package com.carlosalbertoxw.ollin.finanzas.data.db

import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave

/**
 * La regla de los tipos de cuenta: toda cuenta tiene uno, y el tipo y la
 * cuenta dicen la misma base.
 *
 * La usan el arranque, el repositorio y la importacion, que son los tres
 * caminos por los que nace una cuenta. Antes de que existieran los tipos
 * propios, cada uno ponia la naturaleza a su manera; ahora los tres piden el
 * tipo aqui y nadie inventa uno por su lado.
 */
class TiposDeCuenta(private val tipos: TipoDeCuentaDao, private val cuentas: CuentaDao) {

    /**
     * Crea los seis de fabrica, uno por naturaleza y con su mismo nombre, si la
     * tabla esta vacia: en una instalacion nueva y en la primera vez que abre
     * una base que viene de la version 1.
     */
    suspend fun siembraSiHaceFalta() {
        if (tipos.todos().isNotEmpty()) return
        TipoCuenta.entries.forEachIndexed { orden, base ->
            tipos.inserta(TipoDeCuenta(nombre = base.etiqueta, base = base, orden = orden))
        }
    }

    /**
     * Le da a cada cuenta sin tipo el primero de su naturaleza. Asi entran las
     * cuentas que trajo la migracion de la version 1, sin que cambie como se
     * comportan.
     */
    suspend fun asignaFaltantes() {
        cuentas.sinTipoDeCuenta().forEach { cuenta ->
            cuentas.actualiza(cuenta.copy(tipoDeCuentaId = paraBase(cuenta.tipo).id))
        }
    }

    /**
     * El primer tipo, por orden, que se comporta como [base]. Si ya no queda
     * ninguno —los borraste todos—, se crea uno con el nombre de la naturaleza:
     * una cuenta que la necesita no puede quedarse sin donde agruparse.
     */
    suspend fun paraBase(base: TipoCuenta): TipoDeCuenta =
        tipos.todos().firstOrNull { it.base == base } ?: crea(base.etiqueta, base)

    /**
     * El tipo que se llama [nombre], sin importar acentos ni mayusculas. Si no
     * existe se crea con [base]. Si existe, manda el que ya tienes: su base es
     * la que vale, aunque el archivo dijera otra.
     */
    suspend fun paraNombre(nombre: String, base: TipoCuenta): TipoDeCuenta {
        val clave = nombre.normalizaClave()
        return tipos.todos().firstOrNull { it.nombre.normalizaClave() == clave }
            ?: crea(nombre.trim(), base)
    }

    /**
     * Un renglon de la hoja Tipos de cuenta: actualiza el tipo que se llama
     * asi o, si no existe y trae con que comportarse, lo crea. El nombre del
     * que ya existe no se toca: es la llave con que se emparejan libro y base.
     * Devuelve el tipo creado, o nulo si no creo ninguno.
     */
    suspend fun aplica(nombre: String, base: TipoCuenta?, orden: Int?): TipoDeCuenta? {
        val clave = nombre.normalizaClave()
        val existente = tipos.todos().firstOrNull { it.nombre.normalizaClave() == clave }
        if (existente == null) {
            return base?.let { crea(nombre.trim(), it, orden) }
        }
        val actualizado = existente.copy(
            base = base ?: existente.base,
            orden = orden ?: existente.orden
        )
        if (actualizado != existente) {
            tipos.actualiza(actualizado)
            if (actualizado.base != existente.base) cambiaBase(existente.id, actualizado.base)
        }
        return null
    }

    /**
     * Le pasa a las cuentas de un tipo su base nueva. Si es efectivo, ademas
     * capturan en efectivo y dejan de ser solo electronicas: un tipo y sus
     * cuentas no pueden comportarse distinto.
     */
    suspend fun cambiaBase(tipoId: Long, base: TipoCuenta) {
        cuentas.cambiaBaseDelTipo(tipoId, base)
        if (base == TipoCuenta.EFECTIVO) cuentas.fijaMedioDelTipo(tipoId, Medio.EFECTIVO)
    }

    private suspend fun crea(nombre: String, base: TipoCuenta, orden: Int? = null): TipoDeCuenta {
        val ocupados = tipos.todos().mapTo(HashSet()) { it.nombre.normalizaClave() }
        // El nombre de la naturaleza puede estar tomado por un tipo al que le
        // cambiaste la base. El indice unico no admite dos iguales.
        val libre = generateSequence(1) { it + 1 }
            .map { n -> if (n == 1) nombre else "$nombre ($n)" }
            .first { it.normalizaClave() !in ocupados }
        val nuevo = TipoDeCuenta(
            nombre = libre,
            base = base,
            orden = orden ?: tipos.siguienteOrden()
        )
        return nuevo.copy(id = tipos.inserta(nuevo))
    }
}
