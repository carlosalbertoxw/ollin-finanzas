package com.carlosalbertoxw.ollin.finanzas

import androidx.test.core.app.ApplicationProvider
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.db.Movimiento
import com.carlosalbertoxw.ollin.finanzas.data.db.TipoDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.excel.DatosExportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.EsquemaExportacion
import com.carlosalbertoxw.ollin.finanzas.data.excel.ExportadorExcel
import com.carlosalbertoxw.ollin.finanzas.data.excel.HojaExportable
import com.carlosalbertoxw.ollin.finanzas.data.excel.ImportadorExcel
import com.carlosalbertoxw.ollin.finanzas.data.excel.OpcionesImportacion
import com.carlosalbertoxw.ollin.finanzas.data.prefs.Ajustes
import com.carlosalbertoxw.ollin.finanzas.data.prefs.AjustesRepositorio
import com.carlosalbertoxw.ollin.finanzas.data.prefs.ConfiguracionExportable
import com.carlosalbertoxw.ollin.finanzas.data.prefs.aplicaConfiguracion
import com.carlosalbertoxw.ollin.finanzas.domain.model.Contraparte
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoMovimiento
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/**
 * Lo personalizable tiene que viajar en el respaldo: los tipos de cuenta
 * —tambien los que aun no tienen cuentas—, las reglas de categoria y los
 * ajustes. Aqui se exporta un libro con todo eso y se importa en una base vacia.
 */
class ConfiguracionEnExcelTest : BaseEnMemoria() {

    private fun libroCon(configuracion: List<Pair<String, String>> = emptyList()): ByteArray {
        val datos = DatosExportacion(
            cuentas = listOf(
                Cuenta(id = 1, nombre = "Nu", tipo = TipoCuenta.CREDITO_MSI, tipoDeCuentaId = 50)
            ),
            categorias = listOf(
                Categoria(id = 10, nombre = "Alimentos", tipo = TipoCategoria.GASTO),
                Categoria(id = 11, nombre = "Despensa", padreId = 10, tipo = TipoCategoria.GASTO),
                Categoria(id = 20, nombre = "Banco", tipo = TipoCategoria.GASTO),
                Categoria(id = 21, nombre = "Comisiones", padreId = 20, tipo = TipoCategoria.GASTO)
            ),
            // Un movimiento: un libro con Registros vacio no lee Diccionarios.
            movimientos = listOf(
                Movimiento(
                    id = 1,
                    fecha = LocalDate.of(2026, 1, 10),
                    importeCentavos = -10_000,
                    cuentaId = 1,
                    categoriaId = 11,
                    descripcion = "Super",
                    medio = Medio.ELECTRONICO,
                    tipo = TipoMovimiento.SALIDA,
                    contraparte = Contraparte.TERCERO
                )
            ),
            presupuestos = emptyList(),
            compromisos = emptyList(),
            tiposDeCuenta = listOf(
                TipoDeCuenta(
                    id = 50,
                    nombre = "Tarjetas",
                    base = TipoCuenta.CREDITO_MSI,
                    orden = 0
                ),
                // Sin una sola cuenta: Diccionarios no lo nombraria.
                TipoDeCuenta(id = 51, nombre = "Afore", base = TipoCuenta.INVERSION, orden = 1)
            ),
            reglas = listOf(
                MapeoDescripcion(clave = "super", categoriaId = 11, generadoPorSistema = false),
                MapeoDescripcion(clave = "intereses|SALIDA", categoriaId = 21),
                // Apunta a una categoria que ya no existe: no sale.
                MapeoDescripcion(clave = "huerfana", categoriaId = 99)
            ),
            configuracion = configuracion
        )
        val salida = ByteArrayOutputStream()
        ExportadorExcel(datos, EsquemaExportacion.EXTENDIDO, HojaExportable.MINIMA)
            .escribeEn(salida)
        return salida.toByteArray()
    }

    @Test
    fun `los tipos de cuenta vuelven todos, tambien los que no tienen cuentas`() = runTest {
        val resultado = ImportadorExcel(db).importa(libroCon().inputStream())

        val tipos = db.tipoDeCuentaDao().todos().associateBy { it.nombre }
        assertEquals(TipoCuenta.INVERSION, tipos.getValue("Afore").base)
        assertEquals(TipoCuenta.CREDITO_MSI, tipos.getValue("Tarjetas").base)
        assertTrue("Afore" in resultado.tiposDeCuentaCreados)
        val nu = cuentaDao.todas().single { it.nombre == "Nu" }
        assertEquals(tipos.getValue("Tarjetas").id, nu.tipoDeCuentaId)
    }

    @Test
    fun `un tipo que ya existe toma la base del libro y se la pasa a sus cuentas`() = runTest {
        val tipo = db.tipoDeCuentaDao().inserta(
            TipoDeCuenta(nombre = "Afore", base = TipoCuenta.DEBITO)
        )
        repositorio.guardaCuenta(
            Cuenta(nombre = "Afore XXI", tipo = TipoCuenta.DEBITO, tipoDeCuentaId = tipo)
        )

        // Sin reemplazar: la cuenta no esta en el libro y si no, se iria.
        ImportadorExcel(db).importa(
            libroCon().inputStream(),
            OpcionesImportacion(reemplazarTodo = false)
        )

        assertEquals(TipoCuenta.INVERSION, db.tipoDeCuentaDao().porId(tipo)!!.base)
        assertEquals(
            TipoCuenta.INVERSION,
            cuentaDao.todas().single { it.nombre == "Afore XXI" }.tipo
        )
    }

    @Test
    fun `las reglas vuelven con su sentido y su categoria`() = runTest {
        val resultado = ImportadorExcel(db).importa(libroCon().inputStream())

        val categorias = categoriaDao.todas().associateBy { it.nombre }
        val reglas = mapeoDao.todos().associateBy { it.clave }
        assertEquals(categorias.getValue("Despensa").id, reglas.getValue("super").categoriaId)
        assertFalse("Era tuya y sigue siendo tuya", reglas.getValue("super").generadoPorSistema)
        assertEquals(
            categorias.getValue("Comisiones").id,
            reglas.getValue("intereses|SALIDA").categoriaId
        )
        assertTrue("La huerfana no salio", "huerfana" !in reglas)
        assertTrue(resultado.reglasImportadas >= 2)
    }

    @Test
    fun `una regla del libro corrige la que ya tenias con esa descripcion`() = runTest {
        val otra = nuevaCategoria("Antojos")
        nuevoMapeo("super", otra)

        ImportadorExcel(db).importa(libroCon().inputStream())

        val despensa = categoriaDao.todas().single { it.nombre == "Despensa" }
        assertEquals(despensa.id, mapeoDao.porClave("super")!!.categoriaId)
    }

    @Test
    fun `la configuracion sale como se lee y vuelve igual`() = runTest {
        val prefs = AjustesRepositorio(ApplicationProvider.getApplicationContext())
        val propios = Ajustes(
            temaOscuro = true,
            colorDinamico = true,
            muestraTutoriales = false,
            horaAviso = 7,
            minutoAviso = 30,
            esquema = EsquemaExportacion.COMPACTO
        )
        val filas = ConfiguracionExportable.filas(propios)
        assertTrue(ConfiguracionExportable.TEMA to "Oscuro" in filas)
        assertTrue(ConfiguracionExportable.HORA_AVISO to "07:30" in filas)
        // El candado no viaja: nada de bloqueo, PIN ni huella en la hoja.
        assertTrue(
            filas.none { (ajuste, _) ->
                listOf("pin", "bloqueo", "candado", "huella").any { it in ajuste.lowercase() }
            }
        )

        val resultado = ImportadorExcel(db).importa(libroCon(filas).inputStream())
        try {
            val aplicada = prefs.aplicaConfiguracion(resultado.configuracion)

            assertEquals(filas.size, aplicada.ajustes.size)
            assertEquals(7 to 30, aplicada.horaDeAviso)
            val leidos = prefs.ajustes.first()
            assertEquals(true, leidos.temaOscuro)
            assertTrue(leidos.colorDinamico)
            assertFalse(leidos.muestraTutoriales)
            assertEquals(EsquemaExportacion.COMPACTO, leidos.esquema)
        } finally {
            // El almacen de preferencias es uno por proceso: se deja como estaba.
            prefs.aplicaConfiguracion(ConfiguracionExportable.filas(Ajustes()).toMap())
        }
    }

    @Test
    fun `lo que no se entiende se deja como estaba`() = runTest {
        val prefs = AjustesRepositorio(ApplicationProvider.getApplicationContext())

        val aplicada = prefs.aplicaConfiguracion(
            mapOf(
                "tema" to "morado",
                "hora del aviso de compromisos" to "25:00",
                "Un ajuste que no existe" to "Sí"
            )
        )

        assertTrue(aplicada.ajustes.isEmpty())
        assertEquals(null, aplicada.horaDeAviso)
    }
}
