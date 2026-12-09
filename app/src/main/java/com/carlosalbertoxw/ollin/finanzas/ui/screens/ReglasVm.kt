package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.domain.model.AlcanceRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.ClaveRegla
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Una regla con lo que la pantalla necesita para mostrarla sin otra consulta. */
data class RenglonRegla(
    val regla: MapeoDescripcion,
    val clave: ClaveRegla,
    /** Nula si la categoria se borro despues de escribir la regla. */
    val categoria: Categoria?,
    val padre: Categoria?
) {
    /** "Alimentos › Despensa", que es como se reconoce una categoria hija. */
    val ruta: String?
        get() = categoria?.let { c -> padre?.let { "${it.nombre} › ${c.nombre}" } ?: c.nombre }
}

class ReglasVm(private val repo: FinanzasRepositorio) : ViewModel() {

    val categorias: StateFlow<List<Categoria>> = repo.observaTodasLasCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val renglones: StateFlow<List<RenglonRegla>> = combine(
        repo.observaReglas(),
        repo.observaTodasLasCategorias()
    ) { reglas, categorias ->
        val porId = categorias.associateBy { it.id }
        reglas.map { regla ->
            val categoria = porId[regla.categoriaId]
            RenglonRegla(
                regla = regla,
                clave = ClaveRegla.lee(regla.clave),
                categoria = categoria,
                padre = categoria?.padreId?.let(porId::get)
            )
        }.sortedWith(compareBy({ it.clave.descripcion }, { it.clave.alcance }))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun guarda(regla: MapeoDescripcion, alLograr: () -> Unit, alFallar: (String) -> Unit) {
        viewModelScope.launch {
            val resultado = runCatching { repo.guardaRegla(regla) }
            val choque = resultado.getOrElse {
                alFallar("No se pudo guardar la regla. Inténtalo de nuevo.")
                return@launch
            }
            if (choque == null) {
                alLograr()
            } else {
                val clave = ClaveRegla.lee(choque.clave)
                val sentido = when (clave.alcance) {
                    AlcanceRegla.CUALQUIERA -> ""
                    AlcanceRegla.ENTRADAS -> " en las entradas"
                    AlcanceRegla.SALIDAS -> " en las salidas"
                }
                alFallar(
                    "Ya hay una regla para \"${clave.descripcion}\"$sentido. " +
                        "Edita esa en vez de crear otra."
                )
            }
        }
    }

    fun elimina(regla: MapeoDescripcion) {
        viewModelScope.launch { repo.eliminaRegla(regla) }
    }
}
