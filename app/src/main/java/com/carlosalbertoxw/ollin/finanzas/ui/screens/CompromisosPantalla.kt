package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.Compromiso
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.domain.model.Dinero
import com.carlosalbertoxw.ollin.finanzas.domain.model.Fechas
import com.carlosalbertoxw.ollin.finanzas.ui.components.EstadoVacio
import com.carlosalbertoxw.ollin.finanzas.ui.components.FilaDeslizable
import com.carlosalbertoxw.ollin.finanzas.ui.components.TarjetaCifra
import com.carlosalbertoxw.ollin.finanzas.ui.components.TextoDinero
import com.carlosalbertoxw.ollin.finanzas.ui.recuerdaPidePermisoDeAvisos
import com.carlosalbertoxw.ollin.finanzas.ui.recuerdaVm
import com.carlosalbertoxw.ollin.finanzas.ui.theme.LocalColoresOllin
import kotlinx.coroutines.launch
import java.time.LocalDate

internal fun proximoPago(c: Compromiso): LocalDate = c.proximoPago

private fun pendiente(c: Compromiso): Long = c.montoCentavos * (c.pagosRestantes ?: 0)

/**
 * Como termino un compromiso archivado: llego a su ultimo pago o se cerro sin
 * pagarlo. Sin totalPagos el plan era indefinido y solo un unico pudo haberlo
 * archivado, asi que uno es el minimo con el que se compara.
 */
private fun cierre(c: Compromiso): String =
    if (c.pagosRealizados >= (c.totalPagos ?: 1)) "Cumplido" else "Descartado"

/**
 * La tarjeta de un compromiso. La misma en la lista de pendientes y en el
 * archivo: lo que cambia es que solo los activos piden algo, y por eso solo
 * ellos muestran el renglon de la fecha y el boton de registrar.
 */
@Composable
private fun TarjetaCompromiso(
    c: Compromiso,
    categorias: List<Categoria>,
    alEditar: () -> Unit,
    alPagar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colores = LocalColoresOllin.current
    val fecha = proximoPago(c)
    val vencido = c.activo && fecha.isBefore(LocalDate.now())

    Card(
        modifier.fillMaxWidth().clickable(onClick = alEditar),
        colors = CardDefaults.cardColors(
            containerColor = if (c.activo) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(c.nombre, style = MaterialTheme.typography.titleSmall)
                    Text(
                        buildString {
                            append(c.periodicidad.etiqueta)
                            categorias.firstOrNull { it.id == c.categoriaId }?.let {
                                append("  ·  ${it.nombre}")
                            }
                            c.totalPagos?.let {
                                append("  ·  ${c.pagosRealizados}/$it pagos")
                            }
                            // En el archivo, saber que paso con el ultimo pago
                            // es justo lo que uno viene a consultar.
                            if (!c.activo) append("  ·  ${cierre(c)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colores.textoTenue
                    )
                }
                TextoDinero(-c.montoCentavos)
            }

            if (c.activo) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Un pago atrasado no se cae de la lista: se queda
                    // marcado hasta que se cumpla o se descarte.
                    Text(
                        (if (vencido) "Venció el " else "Próximo: ") + Fechas.corta(fecha) +
                            if (pendiente(c) > 0) {
                                "  ·  faltan ${Dinero.formateaCorto(pendiente(c))}"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (vencido) colores.alerta else colores.textoTenue,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = alPagar) { Text("Registrar") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompromisosPantalla(repo: FinanzasRepositorio, alPagar: (Long) -> Unit, alCerrar: () -> Unit) {
    val vm = recuerdaVm("compromisos") { CompromisosVm(repo) }
    val compromisos by vm.compromisos.collectAsStateWithLifecycle()
    val cuentas by vm.cuentas.collectAsStateWithLifecycle()
    val categorias by vm.categorias.collectAsStateWithLifecycle()
    val colores = LocalColoresOllin.current

    var editando by remember { mutableStateOf<Compromiso?>(null) }
    // Plegados de entrada: la pantalla es para ver que se debe, no que se pago.
    var abreArchivados by remember { mutableStateOf(false) }

    val avisos = remember { SnackbarHostState() }
    val alcance = rememberCoroutineScope()
    // Un compromiso guardado es un aviso que alguien quiere recibir: es el
    // momento de pedir el permiso, no al abrir la app. Si lo niega, el
    // compromiso se guarda igual y Ajustes dice que los avisos estan apagados.
    val pideAvisos = recuerdaPidePermisoDeAvisos()

    /** Cumplir y descartar se deshacen: son decisiones de un toque sobre datos reales. */
    fun avisa(texto: String, alDeshacer: () -> Unit) {
        alcance.launch {
            avisos.currentSnackbarData?.dismiss()
            val respuesta = avisos.showSnackbar(
                message = texto,
                actionLabel = "Deshacer",
                duration = SnackbarDuration.Short
            )
            if (respuesta == SnackbarResult.ActionPerformed) alDeshacer()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                // El titulo es la señal de que el boton cambio de lista, no de
                // que abrio una seccion mas: son dos vistas, no una sola
                // revuelta.
                title = { Text(if (abreArchivados) "Archivados" else "Compromisos") },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    // Cambia de lista entera en vez de desplegar una seccion
                    // al final: lo cerrado y lo pendiente se consultan en
                    // momentos distintos y mezclados no se leen. Vive en la
                    // barra para poder entrar al archivo tambien cuando esta
                    // vacio; colgado de la lista solo aparecia si ya habia algo
                    // dentro, y entonces nadie se enteraba de que existe.
                    IconToggleButton(
                        checked = abreArchivados,
                        onCheckedChange = { abreArchivados = it }
                    ) {
                        Icon(
                            Icons.Filled.Inventory2,
                            contentDescription = if (abreArchivados) {
                                "Ver pendientes"
                            } else {
                                "Ver archivados"
                            },
                            tint = if (abreArchivados) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                LocalContentColor.current
                            }
                        )
                    }
                    IconButton(onClick = {
                        // Lo que se da de alta nace pendiente: si el alta ocurre
                        // con el archivo en pantalla, se vuelve a la lista donde
                        // el compromiso nuevo si se va a ver.
                        abreArchivados = false
                        editando = Compromiso(
                            nombre = "",
                            cuentaId = cuentas.firstOrNull()?.id,
                            categoriaId = null,
                            montoCentavos = 0L,
                            fechaPrimerPago = LocalDate.now()
                        )
                    }) { Icon(Icons.Filled.Add, contentDescription = "Nuevo compromiso") }
                }
            )

            if (abreArchivados) {
                // Solo lo cerrado. Nada de cifras ni de deslizamientos: aqui ya
                // no hay ninguna decision que tomar, solo historial que mirar.
                if (compromisos.archivados.isEmpty()) {
                    EstadoVacio(
                        icono = Icons.Filled.Inventory2,
                        titulo = "Nada archivado todavía",
                        detalle = "Aquí van a caer los pagos únicos que cumplas o descartes " +
                            "y los planes a plazos que lleguen a su última mensualidad.",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(compromisos.archivados, key = { it.id }) { c ->
                            TarjetaCompromiso(
                                c = c,
                                categorias = categorias,
                                alEditar = { editando = c },
                                alPagar = { alPagar(c.id) },
                                modifier = Modifier.animateItem()
                            )
                        }

                        item {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Un compromiso archivado ya no suma en las cifras ni entra en " +
                                    "el recordatorio diario. Sigue siendo tuyo: se abre para " +
                                    "consultarlo o borrarlo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colores.textoTenue
                            )
                        }
                    }
                }
            } else if (compromisos.vacia) {
                EstadoVacio(
                    icono = Icons.Filled.EventRepeat,
                    titulo = "Sin compromisos",
                    detalle = "Registra tus meses sin intereses, suscripciones y gastos anuales " +
                        "para que dejen de llegar de sorpresa.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val totalPendiente = compromisos.activos.sumOf { pendiente(it) }
                // Todo lo que se repite al menos una vez al mes, llevado a lo
                // que pesa en un mes: dejar fuera lo semanal y lo quincenal
                // haria que la cifra subestimara justo la carga mas seguida.
                val mensualFijo = compromisos.activos
                    .filter { it.periodicidad.cabeEnUnMes }
                    .sumOf { it.periodicidad.equivalenteMensual(it.montoCentavos) }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TarjetaCifra(
                                "Comprometido a futuro",
                                -totalPendiente,
                                Modifier.weight(1f),
                                nota = "solo planes con fin"
                            )
                            TarjetaCifra(
                                "Carga fija mensual",
                                -mensualFijo,
                                Modifier.weight(1f),
                                nota = "suscripciones y MSI"
                            )
                        }
                    }

                    items(compromisos.activos, key = { it.id }) { c ->
                        FilaDeslizable(
                            habilitada = true,
                            // Cumplir cambia la fecha y con ella el lugar en la
                            // lista: animado se ve a donde se fue la tarjeta.
                            // Cuando el cumplimiento lo archiva, se ve irse.
                            modifier = Modifier.animateItem(),
                            alCumplir = {
                                vm.cumple(c.id)
                                avisa("${c.nombre}: pago cumplido") { vm.deshaceCumplimiento(c.id) }
                            },
                            alDescartar = {
                                vm.descarta(c.id)
                                avisa("${c.nombre}: pago descartado") { vm.deshaceDescarte(c.id) }
                            }
                        ) {
                            TarjetaCompromiso(
                                c = c,
                                categorias = categorias,
                                alEditar = { editando = c },
                                alPagar = { alPagar(c.id) }
                            )
                        }
                    }

                    // Que no quede nada pendiente es una noticia, no un hueco.
                    if (compromisos.activos.isEmpty()) {
                        item {
                            Text(
                                if (compromisos.archivados.size == 1) {
                                    "No queda ningún compromiso pendiente. El que ya cerraste " +
                                        "está en el archivo, con el botón de la caja."
                                } else {
                                    "No queda ningún compromiso pendiente. Los " +
                                        "${compromisos.archivados.size} que ya cerraste están " +
                                        "en el archivo, con el botón de la caja."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colores.textoTenue,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Desliza un compromiso a la derecha para darlo por cumplido o " +
                                "descartar ese pago. Nada avanza solo: hasta que decidas, " +
                                "sigue pendiente y Ollin Finanzas te lo recuerda una vez al " +
                                "día. Lo que ya no pide nada -- un pago único resuelto o un " +
                                "plan que llegó a su última mensualidad -- se archiva y deja " +
                                "de avisar; el botón de la caja, arriba, cambia a esa lista.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colores.textoTenue
                        )
                    }
                }
            }
        }

        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter))
    }

    editando?.let { c ->
        DialogoCompromiso(
            compromiso = c,
            cuentas = cuentas,
            categorias = categorias,
            alGuardar = {
                vm.guarda(it)
                editando = null
                if (it.activo) pideAvisos {}
            },
            alCancelar = { editando = null },
            alEliminar = if (c.id != 0L) {
                (
                    {
                        vm.elimina(c)
                        editando = null
                    }
                    )
            } else {
                null
            }
        )
    }
}
