package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.SaldoCuenta
import com.carlosalbertoxw.ollin.finanzas.data.db.TipoDeCuenta
import com.carlosalbertoxw.ollin.finanzas.data.repo.FinanzasRepositorio
import com.carlosalbertoxw.ollin.finanzas.domain.model.Dinero
import com.carlosalbertoxw.ollin.finanzas.domain.model.Medio
import com.carlosalbertoxw.ollin.finanzas.domain.model.TipoCuenta
import com.carlosalbertoxw.ollin.finanzas.ui.components.SeccionTitulo
import com.carlosalbertoxw.ollin.finanzas.ui.components.TextoDinero
import com.carlosalbertoxw.ollin.finanzas.ui.components.movimientos
import com.carlosalbertoxw.ollin.finanzas.ui.recuerdaVm
import com.carlosalbertoxw.ollin.finanzas.ui.theme.LocalColoresOllin
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuentasPantalla(repo: FinanzasRepositorio, alCerrar: () -> Unit) {
    val vm = recuerdaVm("cuentas") { CuentasVm(repo) }
    val saldos by vm.saldos.collectAsStateWithLifecycle()
    val cuentas by vm.cuentas.collectAsStateWithLifecycle()
    val tipos by vm.tipos.collectAsStateWithLifecycle()
    val colores = LocalColoresOllin.current

    var editando by remember { mutableStateOf<Cuenta?>(null) }
    var editandoTipo by remember { mutableStateOf<TipoDeCuenta?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }

    // Las cuentas sin tipo conocido solo existen un momento, entre la
    // migracion y el arranque que se los asigna. Mientras, van por naturaleza.
    val idsDeTipos = tipos.mapTo(HashSet()) { it.id }
    val sueltas = saldos.filter { it.tipoDeCuentaId == null || it.tipoDeCuentaId !in idsDeTipos }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Cuentas") },
            navigationIcon = {
                IconButton(onClick = alCerrar) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            actions = {
                IconButton(onClick = {
                    val inicial = tipos.firstOrNull { it.base == TipoCuenta.DEBITO }
                        ?: tipos.firstOrNull()
                    editando = Cuenta(
                        nombre = "",
                        tipo = inicial?.base ?: TipoCuenta.DEBITO,
                        orden = cuentas.size,
                        tipoDeCuentaId = inicial?.id
                    )
                }) { Icon(Icons.Filled.Add, contentDescription = "Nueva cuenta") }
            }
        )

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            // Todos los tipos, tambien los que aun no tienen cuentas: si no se
            // vieran no habria donde tocarlos para renombrarlos o borrarlos.
            val grupos = tipos.map { tipo ->
                Triple(tipo, tipo.nombre, saldos.filter { it.tipoDeCuentaId == tipo.id })
            } + sueltas.groupBy { it.tipo }.map { (base, delTipo) ->
                Triple(null, base.etiqueta, delTipo)
            }

            grupos.forEach { (tipo, nombre, delTipo) ->
                item(key = "cab-${tipo?.id ?: nombre}") {
                    val base = tipo?.base ?: delTipo.first().tipo
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = tipo != null) { editandoTipo = tipo }
                            .padding(vertical = 10.dp)
                    ) {
                        SeccionTitulo(nombre) {
                            TextoDinero(
                                delTipo.sumOf { it.saldoCentavos },
                                coloreado = base.esDeuda
                            )
                        }
                        // La naturaleza solo se dice cuando el nombre no la dice ya.
                        if (nombre != base.etiqueta) {
                            Text(
                                "Se comporta como ${base.etiqueta}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colores.textoTenue
                            )
                        }
                    }
                }

                if (delTipo.isEmpty()) {
                    item(key = "vacio-${tipo?.id ?: nombre}") {
                        Text(
                            "Sin cuentas",
                            style = MaterialTheme.typography.bodySmall,
                            color = colores.textoTenue,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }

                items(delTipo, key = { it.cuentaId }) { saldo ->
                    val cuenta = cuentas.firstOrNull { it.id == saldo.cuentaId }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { cuenta?.let { editando = it } }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(saldo.nombre, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                buildString {
                                    append(movimientos(saldo.movimientos))
                                    if (!saldo.incluirEnPatrimonio) {
                                        append("  ·  fuera del patrimonio")
                                    }
                                    if (cuenta?.archivada == true) append("  ·  archivada")
                                    saldo.limiteCentavos?.let {
                                        val uso = kotlin.math.abs(saldo.saldoCentavos) * 100.0 / it
                                        append("  ·  %.0f%% del límite".format(uso))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colores.textoTenue
                            )
                        }
                        TextoDinero(saldo.saldoCentavos, coloreado = saldo.saldoCentavos < 0)
                    }
                }
            }

            item {
                TextButton(
                    onClick = {
                        editandoTipo = TipoDeCuenta(nombre = "", base = TipoCuenta.DEBITO)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Nuevo tipo de cuenta") }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Toca el nombre de un tipo para renombrarlo o cambiar cómo se comporta. " +
                        "Cada tipo se comporta como uno de los seis de fábrica: de ahí sale si " +
                        "su saldo es liquidez, deuda o patrimonio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.textoTenue
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Las cuentas que se comportan como Activo (terreno, cripto, bienes) hacen " +
                        "que comprar patrimonio deje de verse como gasto: el dinero sale de una " +
                        "cuenta y entra a otra, en vez de desaparecer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.textoTenue
                )
            }
        }
    }

    editandoTipo?.let { tipo ->
        DialogoTipoDeCuenta(
            tipo = tipo,
            cuentasDelTipo = saldos.count { it.tipoDeCuentaId == tipo.id && tipo.id != 0L },
            alGuardar = { propuesta ->
                vm.guardaTipo(
                    tipo = propuesta,
                    alLograr = { editandoTipo = null },
                    alFallar = { aviso = it }
                )
            },
            alEliminar = {
                vm.eliminaTipo(tipo, alLograr = { editandoTipo = null }, alFallar = { aviso = it })
            },
            alCancelar = { editandoTipo = null }
        )
    }

    editando?.let { cuenta ->
        DialogoCuenta(
            cuenta = cuenta,
            tipos = tipos,
            // El dialogo se cierra hasta que el guardado pasa: si el nombre choca,
            // se queda abierto con todo lo capturado para corregir solo eso.
            alGuardar = { propuesta ->
                vm.guarda(
                    cuenta = propuesta,
                    alLograr = { editando = null },
                    alFallar = { aviso = it }
                )
            },
            alEliminar = {
                vm.elimina(cuenta)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoCuenta(
    cuenta: Cuenta,
    tipos: List<TipoDeCuenta>,
    alGuardar: (Cuenta) -> Unit,
    alEliminar: () -> Unit,
    alCancelar: () -> Unit
) {
    var nombre by remember(cuenta.id) { mutableStateOf(cuenta.nombre) }
    var tipoDeCuentaId by remember(cuenta.id) { mutableStateOf(cuenta.tipoDeCuentaId) }
    val tipoElegido = tipos.firstOrNull { it.id == tipoDeCuentaId }
    // La naturaleza la dicta el tipo elegido. Sin tipo todavia —la lista aun no
    // llega—, la que ya traia la cuenta.
    val tipo = tipoElegido?.base ?: cuenta.tipo
    var limite by remember(cuenta.id) {
        mutableStateOf(cuenta.limiteCentavos?.let { Dinero.aTextoHoja(it) } ?: "")
    }
    var enPatrimonio by remember(cuenta.id) { mutableStateOf(cuenta.incluirEnPatrimonio) }
    var soloElectronico by remember(cuenta.id) { mutableStateOf(cuenta.soloElectronico) }
    var medio by remember(cuenta.id) { mutableStateOf(cuenta.medioPorDefecto) }
    var abierto by remember { mutableStateOf(false) }

    // El efectivo no admite discusion, y una cuenta solo electronica tampoco:
    // en esos dos casos el medio lo dicta la cuenta y no se ofrece elegirlo.
    val medioEfectivo = tipo == TipoCuenta.EFECTIVO
    val medioFinal = when {
        medioEfectivo -> Medio.EFECTIVO
        soloElectronico -> Medio.ELECTRONICO
        else -> medio
    }

    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(if (cuenta.id == 0L) "Nueva cuenta" else "Editar cuenta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )

                ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
                    OutlinedTextField(
                        value = tipoElegido?.nombre ?: tipo.etiqueta,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tipo") },
                        supportingText = { Text(tipo.comportamiento) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(abierto) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = abierto,
                        onDismissRequest = { abierto = false }
                    ) {
                        tipos.forEach { opcion ->
                            DropdownMenuItem(
                                text = { Text(opcion.nombre) },
                                onClick = {
                                    // Al cambiar de naturaleza se propone el valor
                                    // habitual; una tarjeta nace solo electronica
                                    // y un prestamo no. Se puede corregir abajo.
                                    if (opcion.base != tipo) {
                                        soloElectronico = opcion.base == TipoCuenta.CREDITO ||
                                            opcion.base == TipoCuenta.CREDITO_MSI
                                    }
                                    tipoDeCuentaId = opcion.id
                                    abierto = false
                                }
                            )
                        }
                    }
                }

                if (tipo.esDeuda) {
                    OutlinedTextField(
                        value = limite,
                        onValueChange = { limite = it },
                        label = { Text("Límite de crédito (opcional)") },
                        prefix = { Text("$") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }

                if (!medioEfectivo) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Solo electrónica", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Enciéndelo para una tarjeta, por la que nunca pasa dinero en " +
                                    "mano. Apágalo para un préstamo o una cuenta por la que sí " +
                                    "recibes efectivo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalColoresOllin.current.textoTenue
                            )
                        }
                        Switch(
                            checked = soloElectronico,
                            onCheckedChange = { soloElectronico = it }
                        )
                    }

                    if (!soloElectronico) {
                        Text("Medio habitual", style = MaterialTheme.typography.bodyMedium)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            Medio.entries.forEachIndexed { i, opcion ->
                                SegmentedButton(
                                    selected = medio == opcion,
                                    onClick = { medio = opcion },
                                    shape = SegmentedButtonDefaults.itemShape(i, Medio.entries.size)
                                ) { Text(opcion.etiqueta) }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cuenta a mi nombre", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Apágalo para el dinero que administras pero no es tuyo. Sigue " +
                                "registrando sus movimientos, pero deja de sumar a tu " +
                                "patrimonio, tu liquidez y tu colchón.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalColoresOllin.current.textoTenue
                        )
                    }
                    Switch(
                        checked = enPatrimonio,
                        onCheckedChange = { enPatrimonio = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    alGuardar(
                        cuenta.copy(
                            nombre = nombre.trim(),
                            tipo = tipo,
                            tipoDeCuentaId = tipoDeCuentaId,
                            medioPorDefecto = medioFinal,
                            limiteCentavos = Dinero.parsea(limite)?.let { kotlin.math.abs(it) },
                            incluirEnPatrimonio = enPatrimonio,
                            soloElectronico = !medioEfectivo && soloElectronico
                        )
                    )
                },
                enabled = nombre.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (cuenta.id != 0L) {
                    TextButton(onClick = alEliminar) { Text("Eliminar") }
                }
                TextButton(onClick = alCancelar) { Text("Cancelar") }
            }
        }
    )
}

/**
 * Crear, renombrar o borrar un tipo de cuenta, y elegir con cual de los seis
 * de fabrica se comporta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoTipoDeCuenta(
    tipo: TipoDeCuenta,
    cuentasDelTipo: Int,
    alGuardar: (TipoDeCuenta) -> Unit,
    alEliminar: () -> Unit,
    alCancelar: () -> Unit
) {
    var nombre by remember(tipo.id) { mutableStateOf(tipo.nombre) }
    var base by remember(tipo.id) { mutableStateOf(tipo.base) }
    var abierto by remember { mutableStateOf(false) }
    val tenue = LocalColoresOllin.current.textoTenue

    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(if (tipo.id == 0L) "Nuevo tipo de cuenta" else "Editar tipo de cuenta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )

                ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
                    OutlinedTextField(
                        value = base.etiqueta,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Se comporta como") },
                        supportingText = { Text(base.comportamiento) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(abierto) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = abierto,
                        onDismissRequest = { abierto = false }
                    ) {
                        TipoCuenta.entries.forEach { opcion ->
                            DropdownMenuItem(
                                text = { Text(opcion.etiqueta) },
                                onClick = {
                                    base = opcion
                                    abierto = false
                                }
                            )
                        }
                    }
                }

                if (cuentasDelTipo > 0 && base != tipo.base) {
                    Text(
                        (if (cuentasDelTipo == 1) "Su cuenta" else "Sus $cuentasDelTipo cuentas") +
                            " también pasarán a comportarse así, y su saldo se contará de " +
                            "otra forma en el tablero y el balance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalColoresOllin.current.alerta
                    )
                }

                if (tipo.id != 0L && cuentasDelTipo > 0) {
                    Text(
                        "Para borrarlo, primero mueve sus cuentas a otro tipo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tenue
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { alGuardar(tipo.copy(nombre = nombre.trim(), base = base)) },
                enabled = nombre.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (tipo.id != 0L && cuentasDelTipo == 0) {
                    TextButton(onClick = alEliminar) { Text("Eliminar") }
                }
                TextButton(onClick = alCancelar) { Text("Cancelar") }
            }
        }
    )
}
