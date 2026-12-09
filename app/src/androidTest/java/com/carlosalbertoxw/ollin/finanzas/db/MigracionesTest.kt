package com.carlosalbertoxw.ollin.finanzas.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carlosalbertoxw.ollin.finanzas.data.db.MIGRACIONES
import com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase
import com.carlosalbertoxw.ollin.finanzas.data.db.VERSION_BASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Corre las migraciones de verdad contra los esquemas exportados.
 *
 * `EsquemaDeBaseTest` comprueba en la JVM que la cadena no tenga huecos; esta
 * comprueba que el SQL funcione. Son cosas distintas: una migracion puede
 * existir, estar bien encadenada y aun asi dejar una columna con el tipo
 * equivocado o sin su indice, y entonces Room se niega a abrir la base **en el
 * telefono de quien actualizo**, que es el peor sitio para enterarse.
 *
 * MigrationTestHelper compara la base resultante contra el `N.json` que KSP
 * exporto de las entidades, asi que valida el resultado, no la intencion.
 *
 * Necesita un telefono o un emulador: la validacion usa el SQLite del sistema.
 * Va sin cifrar a proposito --el helper abre con el SQLite normal, no con
 * SQLCipher--, y da igual: el cifrado envuelve el archivo entero y las
 * migraciones ven el mismo esquema con llave o sin ella.
 *
 * Existio antes que la primera migracion para que esa no llegara sin prueba.
 *
 * **Al agregar una migracion**, se agrega aqui una prueba propia que ademas
 * escriba un renglon antes de migrar y lo vuelva a leer despues. La cadena de
 * abajo demuestra que el esquema llega entero; solo un dato real demuestra que
 * el libro sobrevive al viaje. La de la 1 a la 2 tiene ademas su gemela en la
 * JVM, `MigracionDeTiposDeCuentaTest`, que corre en cada PR.
 */
@RunWith(AndroidJUnit4::class)
class MigracionesTest {

    @get:Rule
    val ayudante = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        OllinDatabase::class.java
    )

    /**
     * De la primera version a la actual, de un tiron: el camino de quien
     * instalo Ollin el primer dia y actualiza hoy, saltandose las intermedias.
     */
    @Test
    fun laBaseMigraDeLaPrimeraVersionALaActual() {
        ayudante.createDatabase(NOMBRE, 1).close()

        ayudante.runMigrationsAndValidate(
            NOMBRE,
            VERSION_BASE,
            /* validateDroppedTables = */
            true,
            *MIGRACIONES
        ).close()
    }

    /**
     * Y version por version, que es el camino de quien actualiza siempre.
     *
     * No es el mismo recorrido: encadenar los pasos de uno en uno puede fallar
     * donde el salto largo no falla, cuando una migracion deshace algo que la
     * siguiente da por hecho.
     */
    @Test
    fun cadaSaltoIntermedioDejaLaBaseValida() {
        for (version in 1 until VERSION_BASE) {
            ayudante.createDatabase(NOMBRE, version).close()
            ayudante.runMigrationsAndValidate(NOMBRE, version + 1, true, *MIGRACIONES).close()
        }
    }

    /**
     * La 2 agrega los tipos de cuenta propios. Una cuenta de la 1 tiene que
     * llegar con todo lo suyo y sin tipo propio todavia: el arranque se lo da.
     */
    @Test
    fun deLaUnoALaDosLasCuentasConservanSuNaturaleza() {
        ayudante.createDatabase(NOMBRE, 1).use { db ->
            db.execSQL(
                "INSERT INTO cuenta (id, nombre, tipo, medioPorDefecto, soloElectronico, " +
                    "limiteCentavos, incluirEnPatrimonio, archivada, orden) VALUES " +
                    "(1, 'Tarjeta Oro', 'CREDITO', 'ELECTRONICO', 1, 5000000, 1, 0, 0)"
            )
        }

        ayudante.runMigrationsAndValidate(NOMBRE, 2, true, *MIGRACIONES).use { db ->
            db.query("SELECT tipo, limiteCentavos, tipoDeCuentaId FROM cuenta").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("CREDITO", c.getString(0))
                assertEquals(5_000_000L, c.getLong(1))
                assertTrue("Sin tipo propio hasta el arranque", c.isNull(2))
            }
            db.query("SELECT COUNT(*) FROM tipo_cuenta").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("La migracion no siembra: lo hace el arranque", 0, c.getInt(0))
            }
        }
    }

    private companion object {
        const val NOMBRE = "migraciones-prueba.db"
    }
}
