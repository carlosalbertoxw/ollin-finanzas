package com.carlosalbertoxw.ollin.finanzas

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.carlosalbertoxw.ollin.finanzas.data.db.MIGRACIONES
import com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * La migracion de la 1 a la 2 corrida de verdad, en la JVM.
 *
 * `MigracionesTest` hace lo mismo en un dispositivo y bloquea la publicacion,
 * pero no corre en cada PR. Esta si: arma una base de la version 1 tal como la
 * describe `1.json` —el mismo `CREATE` de cada tabla y la misma huella en
 * `room_master_table`—, le escribe un libro y la abre con la version actual.
 * Room corre la migracion y despues compara la base contra las entidades; si
 * el SQL dejara algo distinto, el primer acceso lanzaria la excepcion que en
 * el telefono cierra la app al abrirse.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MigracionDeTiposDeCuentaTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private val carpeta: File by lazy {
        val ruta = "schemas/com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase"
        listOf(File(ruta), File("app/$ruta")).first { it.isDirectory }
    }

    /** Una base en la version 1 con dos cuentas que ya tenian historia. */
    private fun creaBaseEnVersion1(nombre: String) {
        val archivo = app.getDatabasePath(nombre)
        archivo.parentFile?.mkdirs()
        archivo.delete()
        val base = JSONObject(File(carpeta, "1.json").readText()).getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(archivo, null)
        try {
            val entidades = base.getJSONArray("entities")
            for (i in 0 until entidades.length()) {
                val entidad = entidades.getJSONObject(i)
                val tabla = entidad.getString("tableName")
                db.execSQL(entidad.getString("createSql").replace("\${TABLE_NAME}", tabla))
                val indices = entidad.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(
                        indices.getJSONObject(j).getString("createSql")
                            .replace("\${TABLE_NAME}", tabla)
                    )
                }
            }
            val preparacion = base.getJSONArray("setupQueries")
            for (i in 0 until preparacion.length()) db.execSQL(preparacion.getString(i))

            db.execSQL(
                "INSERT INTO cuenta (id, nombre, tipo, medioPorDefecto, soloElectronico, " +
                    "limiteCentavos, incluirEnPatrimonio, archivada, orden) VALUES " +
                    "(1, 'Tarjeta Oro', 'CREDITO', 'ELECTRONICO', 1, 5000000, 1, 0, 0), " +
                    "(2, 'Cartera', 'EFECTIVO', 'EFECTIVO', 0, NULL, 1, 0, 1)"
            )
            db.execSQL(
                "INSERT INTO movimiento (fecha, importeCentavos, cuentaId, descripcion, medio, " +
                    "tipo, contraparte, creadoEn, actualizadoEn) VALUES " +
                    "(20000, -125000, 1, 'Despensa', 'ELECTRONICO', 'SALIDA', 'TERCERO', 0, 0)"
            )
            db.version = 1
        } finally {
            db.close()
        }
    }

    @Test
    fun `una base de la version 1 abre en la actual con sus cuentas intactas`() = runTest {
        val nombre = "migracion-1-a-2.db"
        creaBaseEnVersion1(nombre)

        val room = Room.databaseBuilder(app, OllinDatabase::class.java, nombre)
            .addMigrations(*MIGRACIONES)
            .allowMainThreadQueries()
            .build()
        try {
            // El primer acceso abre la base: migra y valida el esquema.
            val cuentas = room.cuentaDao().todas().associateBy { it.nombre }
            assertEquals(2, cuentas.size)
            val tarjeta = cuentas.getValue("Tarjeta Oro")
            assertEquals(TipoCuenta.CREDITO, tarjeta.tipo)
            assertEquals(5_000_000L, tarjeta.limiteCentavos)
            assertTrue(
                "Recien migrada, ninguna tiene tipo propio",
                cuentas.values.all {
                    it.tipoDeCuentaId ==
                        null
                }
            )
            assertEquals(1, room.movimientoDao().todos().size)

            // Lo que hace el arranque despues de migrar.
            val tipos = TiposDeCuenta(room.tipoDeCuentaDao(), room.cuentaDao())
            tipos.siembraSiHaceFalta()
            tipos.asignaFaltantes()

            val tipoPorId = room.tipoDeCuentaDao().todos().associateBy { it.id }
            assertEquals(TipoCuenta.entries.size, tipoPorId.size)
            val despues = room.cuentaDao().todas().associateBy { it.nombre }
            val tipoTarjeta = tipoPorId.getValue(despues.getValue("Tarjeta Oro").tipoDeCuentaId!!)
            assertEquals(TipoCuenta.CREDITO, tipoTarjeta.base)
            assertEquals(TipoCuenta.CREDITO.etiqueta, tipoTarjeta.nombre)
            val cartera = despues.getValue("Cartera")
            assertEquals(TipoCuenta.EFECTIVO, tipoPorId.getValue(cartera.tipoDeCuentaId!!).base)
            assertEquals(Medio.EFECTIVO, cartera.medioPorDefecto)
        } finally {
            room.close()
            app.deleteDatabase(nombre)
        }
    }
}
