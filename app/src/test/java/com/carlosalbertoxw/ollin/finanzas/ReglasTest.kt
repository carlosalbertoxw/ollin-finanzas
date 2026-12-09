package com.carlosalbertoxw.ollin.finanzas

import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.domain.model.AlcanceRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.ClaveRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import com.carlosalbertoxw.ollin.finanzas.domain.model.categoriaPara
import com.carlosalbertoxw.ollin.finanzas.domain.usecase.ClaveHallazgo
import com.carlosalbertoxw.ollin.finanzas.domain.usecase.ReparaDatos
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Las reglas de autocategorizar: como se lee su clave, en que orden se
 * resuelven y que el repositorio no deje que una pise a otra sin avisar.
 */
class ReglasTest : BaseEnMemoria() {

    @Test
    fun `la clave se lee y se arma por partes`() {
        assertEquals(
            ClaveRegla("intereses", AlcanceRegla.SALIDAS),
            ClaveRegla.lee("intereses|SALIDA")
        )
        assertEquals(ClaveRegla("super", AlcanceRegla.CUALQUIERA), ClaveRegla.lee("super"))
        assertEquals("cafe|ENTRADA", ClaveRegla.de("  Café ", AlcanceRegla.ENTRADAS).clave)
        // Un sufijo que nadie escribe en la app se queda como parte del texto.
        assertEquals(
            ClaveRegla("a|b", AlcanceRegla.CUALQUIERA),
            ClaveRegla.lee("a|b")
        )
    }

    @Test
    fun `primero manda la regla de ese sentido y luego la general`() {
        val reglas = mapOf("intereses" to 1L, "intereses|SALIDA" to 2L)

        assertEquals(2L, reglas.categoriaPara("Intereses", TipoMovimiento.SALIDA))
        assertEquals(1L, reglas.categoriaPara("intereses", TipoMovimiento.ENTRADA))
        assertNull(reglas.categoriaPara("   ", TipoMovimiento.SALIDA))
    }

    @Test
    fun `una regla con clave repetida no se guarda y devuelve la que existe`() = runTest {
        val despensa = nuevaCategoria("Despensa")
        val otra = nuevaCategoria("Otra")
        nuevoMapeo("super", despensa)

        val choque = repositorio.guardaRegla(MapeoDescripcion(clave = "super", categoriaId = otra))

        assertEquals(despensa, choque?.categoriaId)
        assertEquals(despensa, mapeoDao.porClave("super")?.categoriaId)
    }

    @Test
    fun `corregir una regla de fabrica la vuelve tuya`() = runTest {
        val despensa = nuevaCategoria("Despensa")
        val antojos = nuevaCategoria("Antojos")
        nuevoMapeo("super", despensa)
        val regla = mapeoDao.porClave("super")!!

        assertNull(repositorio.guardaRegla(regla.copy(categoriaId = antojos)))

        val guardada = mapeoDao.porClave("super")!!
        assertEquals(antojos, guardada.categoriaId)
        assertFalse(guardada.generadoPorSistema)
    }

    @Test
    fun `reparar usa la regla del sentido del movimiento`() = runTest {
        val cuenta = nuevaCuenta("Banco", TipoCuenta.DEBITO)
        val rendimientos = nuevaCategoria("Rendimientos", TipoCategoria.INGRESO)
        val comisiones = nuevaCategoria("Comisiones")
        nuevoMapeo("intereses", rendimientos)
        nuevoMapeo("intereses|SALIDA", comisiones)
        val cobro = nuevoMovimiento(cuenta, -1_500, TipoMovimiento.SALIDA, "Intereses")
        val pago = nuevoMovimiento(cuenta, 8_000, TipoMovimiento.ENTRADA, "Intereses")

        assertEquals(2, ReparaDatos(repositorio).repara(ClaveHallazgo.SIN_CATEGORIA))

        assertEquals(comisiones, movimientoDao.porId(cobro)?.categoriaId)
        assertEquals(rendimientos, movimientoDao.porId(pago)?.categoriaId)
    }
}
