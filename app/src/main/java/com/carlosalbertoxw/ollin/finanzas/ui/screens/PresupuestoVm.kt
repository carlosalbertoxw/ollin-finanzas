package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carlosalbertoxw.ollin.finanzas.data.db.Presupuesto
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.domain.model.Dinero
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.abs

data class RenglonMeta(
    val categoriaId: Long,
    val nombre: String,
    val metaCentavos: Long,
    val realCentavos: Long
) {
    val avance: Double
        get() = if (metaCentavos <= 0L) 0.0 else abs(realCentavos).toDouble() / metaCentavos
}
class PresupuestoVm(private val repo: FinanzasRepositorio) : ViewModel() {

    private val _mes = MutableStateFlow(YearMonth.now())
    val mes: StateFlow<YearMonth> = _mes

    @OptIn(ExperimentalCoroutinesApi::class)
    private val metasDelMes =
        _mes.flatMapLatest { repo.observaPresupuestos(it.year, it.monthValue) }

    private val recalcula = MutableStateFlow(0)

    val renglones: StateFlow<List<RenglonMeta>> =
        combine(
            metasDelMes,
            repo.observaCategorias(),
            _mes,
            recalcula
        ) { metas, categorias, mes, _ ->
            val porCategoria = metas.associateBy { it.categoriaId }
            categorias
                .filter { it.padreId != null && it.tipo == TipoCategoria.GASTO }
                .map { categoria ->
                    RenglonMeta(
                        categoriaId = categoria.id,
                        nombre = categoria.nombre,
                        metaCentavos = porCategoria[categoria.id]?.montoCentavos ?: 0L,
                        realCentavos = repo.totalCategoriaEnPeriodo(categoria.id, mes.toString())
                    )
                }
                // Primero lo que tiene meta, luego lo que gastaste sin tenerla.
                .sortedWith(
                    compareByDescending<RenglonMeta> { it.metaCentavos > 0L }
                        .thenByDescending { abs(it.realCentavos) }
                )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cambiaMes(delta: Long) {
        _mes.value = _mes.value.plusMonths(delta)
    }

    fun guardaMeta(categoriaId: Long, texto: String) {
        val centavos = Dinero.parsea(texto)?.let { abs(it) } ?: 0L
        val mes = _mes.value
        viewModelScope.launch {
            if (centavos == 0L) {
                repo.eliminaPresupuesto(categoriaId, mes.year, mes.monthValue)
            } else {
                repo.guardaPresupuesto(
                    Presupuesto(
                        categoriaId = categoriaId,
                        anio = mes.year,
                        mes = mes.monthValue,
                        montoCentavos = centavos
                    )
                )
            }
            recalcula.value++
        }
    }

    fun copiaDelMesAnterior(alTerminar: (Int) -> Unit) {
        val destino = _mes.value
        val origen = destino.minusMonths(1)
        viewModelScope.launch {
            val n = repo.copiaPresupuesto(
                origen.year,
                origen.monthValue,
                destino.year,
                destino.monthValue
            )
            recalcula.value++
            alTerminar(n)
        }
    }
}
