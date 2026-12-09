package com.carlosalbertoxw.ollin.finanzas

import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.TipoDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Los tipos de cuenta propios agrupan con el nombre que quieras, pero cada
 * cuenta tiene que comportarse como la base de su tipo: de eso dependen la
 * liquidez, la deuda y el patrimonio. Aqui se prueba que ningun camino los
 * deje diciendo cosas distintas.
 */
class TiposDeCuentaTest : BaseEnMemoria() {

    private val tipoDao get() = db.tipoDeCuentaDao()
    private val reglas get() = TiposDeCuenta(tipoDao, cuentaDao)

    @Test
    fun `la siembra crea uno por naturaleza y solo una vez`() = runTest {
        reglas.siembraSiHaceFalta()
        reglas.siembraSiHaceFalta()

        val tipos = tipoDao.todos()
        assertEquals(TipoCuenta.entries.size, tipos.size)
        assertEquals(TipoCuenta.entries.toList(), tipos.map { it.base })
        assertEquals(TipoCuenta.entries.map { it.etiqueta }, tipos.map { it.nombre })
    }

    @Test
    fun `una cuenta sin tipo recibe el primero de su naturaleza`() = runTest {
        reglas.siembraSiHaceFalta()
        val id = nuevaCuenta("Tarjeta Oro", TipoCuenta.CREDITO)

        reglas.asignaFaltantes()

        val cuenta = cuentaDao.porId(id)!!
        assertEquals(TipoCuenta.CREDITO, tipoDao.porId(cuenta.tipoDeCuentaId!!)!!.base)
    }

    @Test
    fun `si ya no queda tipo de esa naturaleza se crea uno con nombre libre`() = runTest {
        // Alguien renombro "Efectivo" a otra cosa y le cambio la base.
        tipoDao.inserta(TipoDeCuenta(nombre = "Efectivo", base = TipoCuenta.DEBITO))

        val creado = reglas.paraBase(TipoCuenta.EFECTIVO)

        assertEquals(TipoCuenta.EFECTIVO, creado.base)
        assertEquals("Efectivo (2)", creado.nombre)
    }

    @Test
    fun `guardar una cuenta le da la naturaleza de su tipo`() = runTest {
        val tarjetas = tipoDao.inserta(
            TipoDeCuenta(nombre = "Tarjetas", base = TipoCuenta.CREDITO_MSI)
        )

        // La pantalla manda DEBITO por descuido; el tipo elegido es el que vale.
        val id = repositorio.guardaCuenta(
            Cuenta(nombre = "Nu", tipo = TipoCuenta.DEBITO, tipoDeCuentaId = tarjetas)
        )

        assertEquals(TipoCuenta.CREDITO_MSI, cuentaDao.porId(id)!!.tipo)
    }

    @Test
    fun `guardar una cuenta sin tipo la agrupa en el de su naturaleza`() = runTest {
        val id = repositorio.guardaCuenta(Cuenta(nombre = "Afore", tipo = TipoCuenta.INVERSION))

        val cuenta = cuentaDao.porId(id)!!
        assertNotNull(cuenta.tipoDeCuentaId)
        assertEquals(TipoCuenta.INVERSION, tipoDao.porId(cuenta.tipoDeCuentaId!!)!!.base)
    }

    @Test
    fun `un nombre repetido no se guarda y dice cual estorba`() = runTest {
        tipoDao.inserta(TipoDeCuenta(nombre = "Tarjetas", base = TipoCuenta.CREDITO))

        val choque = repositorio.guardaTipoDeCuenta(
            TipoDeCuenta(nombre = "tarjetas", base = TipoCuenta.DEBITO)
        )

        assertEquals("Tarjetas", choque?.nombre)
        assertEquals(1, tipoDao.todos().size)
    }

    @Test
    fun `cambiar la base de un tipo se la cambia a sus cuentas`() = runTest {
        val id = tipoDao.inserta(TipoDeCuenta(nombre = "Caja chica", base = TipoCuenta.DEBITO))
        val cuenta = repositorio.guardaCuenta(
            Cuenta(
                nombre = "Sobre",
                tipo = TipoCuenta.DEBITO,
                medioPorDefecto = Medio.ELECTRONICO,
                soloElectronico = true,
                tipoDeCuentaId = id
            )
        )

        assertNull(
            repositorio.guardaTipoDeCuenta(
                TipoDeCuenta(id = id, nombre = "Caja chica", base = TipoCuenta.EFECTIVO)
            )
        )

        val despues = cuentaDao.porId(cuenta)!!
        assertEquals(TipoCuenta.EFECTIVO, despues.tipo)
        assertEquals("El efectivo captura en efectivo", Medio.EFECTIVO, despues.medioPorDefecto)
        assertFalse(despues.soloElectronico)
    }

    @Test
    fun `solo se borra un tipo sin cuentas`() = runTest {
        val usado = tipoDao.inserta(TipoDeCuenta(nombre = "Tarjetas", base = TipoCuenta.CREDITO))
        val vacio = tipoDao.inserta(TipoDeCuenta(nombre = "Viejo", base = TipoCuenta.DEBITO))
        repositorio.guardaCuenta(
            Cuenta(nombre = "Oro", tipo = TipoCuenta.CREDITO, tipoDeCuentaId = usado)
        )

        assertFalse(repositorio.eliminaTipoDeCuenta(tipoDao.porId(usado)!!))
        assertTrue(repositorio.eliminaTipoDeCuenta(tipoDao.porId(vacio)!!))
        assertEquals(listOf("Tarjetas"), tipoDao.todos().map { it.nombre })
    }
}
