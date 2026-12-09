package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.MapeoDescripcion
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.domain.model.AlcanceRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.ClaveRegla
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCategoria
import com.carlosalbertoxw.ollin.finanzas.domain.model.normalizaClave
import com.carlosalbertoxw.ollin.finanzas.ui.recuerdaVm
import com.carlosalbertoxw.ollin.finanzas.ui.theme.LocalColoresOllin

/**
 * Las reglas de autocategorizar: que descripcion cae en que categoria.
 *
 * Antes vivian solo por dentro: las sembraba la app al instalarse y se iban
 * sumando cada vez que elegias una categoria, sin forma de verlas ni de quitar
 * la que se aprendio mal. Aqui se ven todas y se escriben a mano.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReglasPantalla(repo: FinanzasRepositorio, alCerrar: () -> Unit) {
    val vm = recuerdaVm("reglas") { ReglasVm(repo) }
    val renglones by vm.renglones.collectAsStateWithLifecycle()
    val categorias by vm.categorias.collectAsStateWithLifecycle()
    val colores = LocalColoresOllin.current

    var busqueda by remember { mutableStateOf("") }
    var editando by remember { mutableStateOf<MapeoDescripcion?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }

    val filtro = busqueda.normalizaClave()
    val visibles = if (filtro.isEmpty()) {
        renglones
    } else {
        renglones.filter {
            it.clave.descripcion.contains(filtro) ||
                it.ruta?.normalizaClave()?.contains(filtro) == true
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Reglas de categoría") },
            navigationIcon = {
                IconButton(onClick = alCerrar) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            actions = {
                IconButton(onClick = {
                    editando = MapeoDescripcion(clave = "", categoriaId = 0L)
                }) { Icon(Icons.Filled.Add, contentDescription = "Nueva regla") }
            }
        )

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item(key = "intro") {
                Text(
                    "Si la descripción de un movimiento coincide con una regla, la categoría " +
                        "se elige sola: al capturar, al importar un .xlsx y al reparar desde " +
                        "Salud de los datos. Las que eliges al capturar se agregan aquí solas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.textoTenue
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = busqueda,
                    onValueChange = { busqueda = it },
                    label = { Text("Buscar") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }

            if (visibles.isEmpty()) {
                item(key = "vacio") {
                    Text(
                        if (renglones.isEmpty()) {
                            "Todavía no hay reglas. Toca + para escribir la primera."
                        } else {
                            "Ninguna regla coincide con la búsqueda."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.textoTenue,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }

            items(visibles, key = { it.regla.id }) { renglon ->
                RenglonReglaVista(renglon) { editando = renglon.regla }
            }
        }
    }

    editando?.let { regla ->
        DialogoRegla(
            regla = regla,
            categorias = categorias,
            alGuardar = { propuesta ->
                // Se cierra hasta que el guardado pasa: si la clave choca, se
                // queda abierto con lo escrito para corregir solo eso.
                vm.guarda(propuesta, alLograr = { editando = null }, alFallar = { aviso = it })
            },
            alEliminar = {
                vm.elimina(regla)
                editando = null
            },
            alCancelar = { editando = null }
        )
    }

    aviso?.let { mensaje ->
        AlertDialog(
            onDismissRequest = { aviso = null },
            title = { Text("No se pudo guardar") },
            text = { Text(mensaje) },
            confirmButton = { TextButton(onClick = { aviso = null }) { Text("Entendido") } }
        )
    }
}

@Composable
private fun RenglonReglaVista(renglon: RenglonRegla, alTocar: () -> Unit) {
    val colores = LocalColoresOllin.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(renglon.clave.descripcion, style = MaterialTheme.typography.bodyLarge)
            val detalle = buildList {
                add(renglon.ruta ?: "Su categoría ya no existe")
                when (renglon.clave.alcance) {
                    AlcanceRegla.CUALQUIERA -> Unit
                    AlcanceRegla.ENTRADAS -> add("solo entradas")
                    AlcanceRegla.SALIDAS -> add("solo salidas")
                }
                if (renglon.regla.generadoPorSistema) add("de fábrica")
            }.joinToString("  ·  ")
            Text(
                detalle,
                style = MaterialTheme.typography.bodySmall,
                color = if (renglon.categoria == null) colores.alerta else colores.textoTenue
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoRegla(
    regla: MapeoDescripcion,
    categorias: List<Categoria>,
    alGuardar: (MapeoDescripcion) -> Unit,
    alEliminar: () -> Unit,
    alCancelar: () -> Unit
) {
    val inicial = remember(regla.id) { ClaveRegla.lee(regla.clave) }
    var descripcion by remember(regla.id) { mutableStateOf(inicial.descripcion) }
    var alcance by remember(regla.id) { mutableStateOf(inicial.alcance) }
    var categoriaId by remember(regla.id) {
        mutableStateOf(regla.categoriaId.takeIf { it != 0L })
    }

    // Solo las hijas: son las que se capturan. Se agrupan por naturaleza y
    // rubro para que el desplegable se lea igual que la pantalla de categorias.
    val porId = categorias.associateBy { it.id }
    val opciones = categorias
        .filter { it.padreId != null && (!it.archivada || it.id == categoriaId) }
        .sortedWith(
            compareBy<Categoria>(
                { TipoCategoria.entries.indexOf(it.tipo) },
                { porId[it.padreId]?.orden ?: 0 },
                { it.orden }
            )
        )
        .map { c -> c.id to (porId[c.padreId]?.let { "${it.nombre} › ${c.nombre}" } ?: c.nombre) }

    val clave = ClaveRegla.de(descripcion, alcance)

    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(if (regla.id == 0L) "Nueva regla" else "Editar regla") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = descripcion,
                    onValueChange = { descripcion = it },
                    label = { Text("Descripción") },
                    supportingText = {
                        Text(
                            "Tiene que coincidir completa. No importan los acentos ni las " +
                                "mayúsculas."
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Aplica a", style = MaterialTheme.typography.bodyMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AlcanceRegla.entries.forEachIndexed { i, opcion ->
                        SegmentedButton(
                            selected = alcance == opcion,
                            onClick = { alcance = opcion },
                            shape = SegmentedButtonDefaults.itemShape(
                                i,
                                AlcanceRegla.entries.size
                            )
                        ) { Text(opcion.etiqueta) }
                    }
                }

                SelectorDesplegable(
                    etiqueta = "Categoría",
                    valor = opciones.firstOrNull { it.first == categoriaId }?.second.orEmpty(),
                    opciones = opciones,
                    alElegir = { categoriaId = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val elegida = categoriaId ?: return@TextButton
                    alGuardar(regla.copy(clave = clave.clave, categoriaId = elegida))
                },
                enabled = clave.descripcion.isNotEmpty() && categoriaId != null
            ) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (regla.id != 0L) {
                    TextButton(onClick = alEliminar) { Text("Eliminar") }
                }
                TextButton(onClick = alCancelar) { Text("Cancelar") }
            }
        }
    )
}
