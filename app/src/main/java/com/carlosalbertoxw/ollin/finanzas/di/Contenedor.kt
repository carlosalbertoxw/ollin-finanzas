package com.carlosalbertoxw.ollin.finanzas.di

import android.content.Context
import com.carlosalbertoxw.ollin.finanzas.BuildConfig
import com.carlosalbertoxw.ollin.finanzas.data.actualizaciones.ComprobadorActualizaciones
import com.carlosalbertoxw.ollin.finanzas.data.actualizaciones.Version
import com.carlosalbertoxw.ollin.finanzas.data.db.OllinDatabase
import com.carlosalbertoxw.ollin.finanzas.data.db.Sembrador
import com.carlosalbertoxw.ollin.finanzas.data.db.TiposDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.notify.AvisoDeRespaldo
import com.carlosalbertoxw.ollin.finanzas.data.prefs.AjustesRepositorio
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.data.seguridad.ControlBloqueo
import com.carlosalbertoxw.ollin.finanzas.data.seguridad.LlaveDelPin
import com.carlosalbertoxw.ollin.finanzas.domain.usecase.ReparaDatos
import com.carlosalbertoxw.ollin.finanzas.domain.usecase.RevisaCalidad

/**
 * Inyeccion de dependencias a mano.
 *
 * Con un solo modulo y media docena de objetos compartidos, Hilt aportaria
 * anotaciones y tiempo de compilacion sin resolver ningun problema real.
 * Esto se lee de arriba a abajo y no tiene magia.
 */
class Contenedor(contexto: Context) {

    private val app = contexto.applicationContext

    val baseDeDatos: OllinDatabase by lazy { OllinDatabase.obten(app) }

    val repositorio: FinanzasRepositorio by lazy {
        FinanzasRepositorio(baseDeDatos, app.contentResolver)
    }

    val ajustes: AjustesRepositorio by lazy { AjustesRepositorio(app) }

    /**
     * La version que corre, de `BuildConfig` y no del `PackageManager`: sale del
     * CHANGELOG al compilar, asi que es la misma que anuncia el sitio y no hay
     * un segundo lugar del que pudiera diferir.
     */
    val version: Version? by lazy { Version.de(BuildConfig.VERSION_NAME) }

    val comprobadorActualizaciones: ComprobadorActualizaciones by lazy {
        ComprobadorActualizaciones(
            ajustes = ajustes,
            instalada = version,
            url = BuildConfig.URL_ACTUALIZACIONES,
            // Apagado en la compilacion para Play. Ver `ollin.canal`.
            activo = BuildConfig.AVISA_VERSIONES
        )
    }

    val controlBloqueo: ControlBloqueo by lazy {
        ControlBloqueo(
            preferencias = ajustes.ajustes,
            guardaFallos = ajustes::guardaFallosDePin,
            sello = LlaveDelPin,
            guardaHuella = ajustes::guardaHuellaPin
        )
    }

    val avisoDeRespaldo: AvisoDeRespaldo by lazy { AvisoDeRespaldo() }

    val revisaCalidad: RevisaCalidad by lazy { RevisaCalidad(repositorio) }

    val reparaDatos: ReparaDatos by lazy { ReparaDatos(repositorio) }

    val sembrador: Sembrador by lazy {
        Sembrador(
            baseDeDatos.cuentaDao(),
            baseDeDatos.categoriaDao(),
            baseDeDatos.mapeoDescripcionDao(),
            TiposDeCuenta(baseDeDatos.tipoDeCuentaDao(), baseDeDatos.cuentaDao())
        )
    }
}
