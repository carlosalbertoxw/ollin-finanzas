package com.carlosalbertoxw.ollin.finanzas.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Agrega los tipos de cuenta propios: la tabla `tipo_cuenta` y, en cada
 * cuenta, el tipo en que se agrupa.
 *
 * Solo cambia la forma. Los seis tipos de fabrica y el de cada cuenta los pone
 * el arranque ([TiposDeCuenta.siembraSiHaceFalta] y
 * [TiposDeCuenta.asignaFaltantes]), que es el mismo camino de una instalacion
 * nueva: escribir aqui los nombres seria tener dos lugares que los declaran.
 * Mientras tanto la columna nueva queda nula y la pantalla de cuentas sabe
 * agruparlas por su naturaleza, que no cambia.
 *
 * La llave foranea se agrega con el `ALTER TABLE` y no reconstruyendo la
 * tabla: SQLite lo admite para una columna que nace nula, y reconstruir
 * `cuenta` obligaria a soltar y rehacer las llaves que la apuntan desde
 * `movimiento` y `compromiso`. Room compara la tabla real contra la que
 * generaria de las entidades; por eso el `CREATE` y el indice copian letra
 * por letra lo que dice `app/schemas/2.json`.
 */
private val TIPOS_DE_CUENTA_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tipo_cuenta` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`nombre` TEXT NOT NULL, " +
                "`base` TEXT NOT NULL, " +
                "`orden` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_tipo_cuenta_nombre` " +
                "ON `tipo_cuenta` (`nombre`)"
        )
        db.execSQL(
            "ALTER TABLE `cuenta` ADD COLUMN `tipoDeCuentaId` INTEGER " +
                "REFERENCES `tipo_cuenta`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_cuenta_tipoDeCuentaId` " +
                "ON `cuenta` (`tipoDeCuentaId`)"
        )
    }
}

/**
 * Las migraciones del esquema, en orden y sin huecos.
 *
 * Desde que la app esta en el telefono de alguien mas, cambiar una entidad
 * dejo de ser gratis: al otro lado hay un libro de finanzas que hay que
 * conservar, y Room se niega a abrir una base cuyo esquema no reconoce.
 *
 * El procedimiento completo esta en docs/modelo-de-datos.md. En corto:
 *
 * 1. Cambia las entidades.
 * 2. Sube [VERSION_BASE].
 * 3. Compila: KSP escribe `app/schemas/<N>.json`, que se versiona en git.
 * 4. Agrega aqui la migracion de N-1 a N, mirando el json nuevo contra el
 *    anterior para escribir el SQL exacto.
 *
 * ```kotlin
 * private val DE_1_A_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         db.execSQL("ALTER TABLE compromiso ADD COLUMN diaDePago INTEGER")
 *     }
 * }
 * ```
 *
 * [EsquemaDeBaseTest] revisa que la cadena llegue de 1 a [VERSION_BASE] sin
 * saltos y que cada version tenga su json exportado. Lo que no puede revisar
 * desde la JVM es si el SQL de la migracion es correcto: eso pide una prueba
 * instrumentada con `MigrationTestHelper`, tambien descrita en la doc.
 */
val MIGRACIONES: Array<Migration> = arrayOf(TIPOS_DE_CUENTA_1_2)
