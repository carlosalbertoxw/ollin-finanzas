package com.carlosalbertoxw.ollin.finanzas.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carlosalbertoxw.ollin.finanzas.data.db.Categoria
import com.carlosalbertoxw.ollin.finanzas.data.db.Compromiso
import com.carlosalbertoxw.ollin.finanzas.data.db.Cuenta
import com.carlosalbertoxw.ollin.finanzas.domain.model.Dinero
import com.carlosalbertoxw.ollin.finanzas.domain.model.Fechas
import com.carlosalbertoxw.ollin.finanzas.domain.model.Periodicidad
import com.carlosalbertoxw.ollin.finanzas.ui.theme.LocalColoresOllin
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneOffset

/* El dialogo para crear o editar un compromiso de CompromisosPantalla. */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogoCompromiso(
    compromiso: Compromiso,
    cuentas: List<Cuenta>,
    categorias: List<Categoria>,
    alGuardar: (Compromiso) -> Unit,
    alCancelar: () -> Unit,
    alEliminar: (() -> Unit)?
) {
    var nombre by remember(compromiso.id) { mutableStateOf(compromiso.nombre) }
    var monto by remember(compromiso.id) {
        mutableStateOf(
            if (compromiso.montoCentavos > 0) Dinero.aTextoHoja(compromiso.montoCentavos) else ""
        )
    }
    var periodicidad by remember(compromiso.id) { mutableStateOf(compromiso.periodicidad) }
    var totalPagos by remember(compromiso.id) {
        mutableStateOf(compromiso.totalPagos?.toString() ?: "")
    }
    var cuentaId by remember(compromiso.id) { mutableStateOf(compromiso.cuentaId) }
    var categoriaId by remember(compromiso.id) { mutableStateOf(compromiso.categoriaId) }
    // Se pide el siguiente pago y no el primero: para una suscripcion que lleva
    // años corriendo, la fecha que el usuario tiene en la cabeza es la que sigue.
    var siguientePago by remember(compromiso.id) { mutableStateOf(proximoPago(compromiso)) }
    var muestraCalendario by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(if (compromiso.id == 0L) "Nuevo compromiso" else compromiso.nombre) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = monto,
                    onValueChange = { monto = it },
                    label = { Text("Monto de cada pago") },
                    prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                SelectorDesplegable(
                    etiqueta = "Cuenta que lo paga",
                    valor = cuentas.firstOrNull { it.id == cuentaId }?.nombre.orEmpty(),
                    opciones = cuentas.map { it.id to it.nombre },
                    alElegir = { cuentaId = it }
                )
                // Es lo que permite que "Pagar" abra la captura ya clasificada,
                // y de paso lo que ata el compromiso a su rubro del presupuesto.
                SelectorDesplegable(
                    etiqueta = "Categoría",
                    valor = categorias.firstOrNull { it.id == categoriaId }?.nombre.orEmpty(),
                    opciones = categorias.map { it.id to it.nombre },
                    alElegir = { categoriaId = it }
                )
                MenuEnum(
                    etiqueta = "Periodicidad",
                    valor = periodicidad.etiqueta,
                    opciones = Periodicidad.entries.map { it.etiqueta },
                    alElegir = { i -> periodicidad = Periodicidad.entries[i] }
                )
                OutlinedTextField(
                    value = Fechas.larga(siguientePago),
                    onValueChange = {},
                    label = {
                        Text(if (periodicidad.esUnico) "Fecha del pago" else "Siguiente pago")
                    },
                    readOnly = true,
                    supportingText = {
                        // El dia del mes solo significa algo si el paso son
                        // meses: un plan semanal cae en un dia distinto cada vez,
                        // y uno unico no cae una segunda vez en ningun dia.
                        Text(
                            if (periodicidad.esUnico || periodicidad.dias > 0) {
                                periodicidad.cada
                            } else {
                                "${periodicidad.cada} el día ${siguientePago.dayOfMonth}"
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = { muestraCalendario = true }) { Text("Cambiar") }
                    }
                )
                // Un compromiso unico no admite plazos: es exactamente un pago,
                // y preguntarlo solo abriria la puerta a contradecir la cadencia.
                if (!periodicidad.esUnico) {
                    // Va al final a proposito: un desplegable como ultimo campo abre
                    // su menu encima de los botones del dialogo.
                    OutlinedTextField(
                        value = totalPagos,
                        onValueChange = { totalPagos = it.filter(Char::isDigit) },
                        label = { Text("Número de pagos (vacío = indefinido)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                } else {
                    Text(
                        "Se paga una sola vez. Al cumplirlo o descartarlo pasa a Archivados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalColoresOllin.current.textoTenue
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    alGuardar(
                        compromiso.copy(
                            nombre = nombre.trim(),
                            montoCentavos = Dinero.parsea(monto)?.let { kotlin.math.abs(it) } ?: 0L,
                            periodicidad = periodicidad,
                            // La entidad ancla en el primer pago y cuenta hacia
                            // adelante, asi que se retrocede lo ya pagado y lo
                            // descartado. En un compromiso nuevo no hay nada que
                            // retroceder.
                            //
                            // Limitacion conocida de las cadencias en meses: si
                            // el dia elegido no existe en el mes del ancla (un 31
                            // retrocedido a febrero), retroceder lo recorta y el
                            // proximo pago cae unos dias antes del elegido. No hay
                            // ancla que lo evite: ninguna fecha de febrero mas un
                            // mes da un 31 de marzo. Resolverlo pide guardar el dia
                            // de pago aparte del ancla. Las cadencias en dias no
                            // tienen el problema: restar dias es exacto.
                            fechaPrimerPago = periodicidad.retrocede(
                                siguientePago,
                                (compromiso.pagosRealizados + compromiso.pagosDescartados).toLong()
                            ),
                            // Un unico es un plan de un solo pago, y es ese
                            // contador -- no un caso aparte -- lo que lo archiva
                            // al cumplirlo. Se cuenta sobre los pagos ya hechos
                            // para que convertir un plan viejo en unico deje
                            // exactamente uno por delante y no borre su historia.
                            totalPagos = if (periodicidad.esUnico) {
                                compromiso.pagosRealizados + 1
                            } else {
                                totalPagos.toIntOrNull()
                            },
                            cuentaId = cuentaId,
                            categoriaId = categoriaId
                        )
                    )
                },
                enabled = nombre.isNotBlank() && Dinero.parsea(monto) != null
            ) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                alEliminar?.let { TextButton(onClick = it) { Text("Eliminar") } }
                TextButton(onClick = alCancelar) { Text("Cancelar") }
            }
        }
    )

    if (muestraCalendario) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = siguientePago.atStartOfDay(ZoneOffset.UTC)
                .toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { muestraCalendario = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let {
                        siguientePago = Instant.ofEpochMilli(it)
                            .atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    muestraCalendario = false
                }) { Text("Listo") }
            },
            dismissButton = {
                TextButton(onClick = { muestraCalendario = false }) { Text("Cancelar") }
            }
        ) { DatePicker(state = estado) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuEnum(
    etiqueta: String,
    valor: String,
    opciones: List<String>,
    alElegir: (Int) -> Unit
) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = valor,
            onValueChange = {},
            readOnly = true,
            label = { Text(etiqueta) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(abierto) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEachIndexed { i, texto ->
                DropdownMenuItem(text = { Text(texto) }, onClick = {
                    alElegir(i)
                    abierto = false
                })
            }
        }
    }
}
