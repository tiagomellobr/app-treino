package br.com.tdm.treino.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.tdm.treino.data.Training
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.domain.TrainingSessionAnalysisService
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.Dot
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.theme.parseHexColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingFormScreen(
    vm: AppViewModel,
    trainingId: Long?,
    onSaved: () -> Unit,
) {
    val types by vm.types.collectAsStateWithLifecycle()

    var loaded by remember { mutableStateOf(trainingId == null) }
    var typeId by remember { mutableStateOf(0L) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var duration by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf(false) }
    var createdAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var typeMenuOpen by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(trainingId) {
        if (trainingId != null) {
            vm.training(trainingId)?.let { t ->
                typeId = t.trainingTypeId
                date = t.date
                duration = t.durationMinutes.toString()
                distance = if (t.distanceMeters > 0) t.distanceMeters.toString() else ""
                notes = t.notes.orEmpty()
                planned = t.planned
            }
            loaded = true
        }
    }
    LaunchedEffect(types) {
        if (typeId == 0L && types.isNotEmpty() && trainingId == null) typeId = types.first().id
    }

    if (types.isEmpty()) {
        EmptyState("Cadastre um tipo de treino antes de registrar sessões.")
        return
    }
    if (!loaded) return

    val selectedType = types.firstOrNull { it.id == typeId }
    val durationMin = duration.toIntOrNull() ?: 0
    val previewTss = Training.calculateTss(durationMin, selectedType?.intensityFactor ?: 1.0)
    val previewPace = TrainingSessionAnalysisService.pace(distance.toIntOrNull() ?: 0, durationMin)

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExposedDropdownMenuBox(
            expanded = typeMenuOpen,
            onExpandedChange = { typeMenuOpen = it },
        ) {
            OutlinedTextField(
                value = selectedType?.name ?: "Selecione",
                onValueChange = {},
                readOnly = true,
                label = { Text("Tipo de treino") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeMenuOpen) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = typeMenuOpen,
                onDismissRequest = { typeMenuOpen = false },
            ) {
                types.forEach { t ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(parseHexColor(t.color), 10.dp)
                                Text("  ${t.name}  (IF ${Fmt.num(t.intensityFactor, 2)})")
                            }
                        },
                        onClick = {
                            typeId = t.id
                            typeMenuOpen = false
                        },
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { showDatePicker = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Data: ${Fmt.date(date)}")
        }

        OutlinedTextField(
            value = duration,
            onValueChange = { duration = it.filter(Char::isDigit) },
            label = { Text("Duração (minutos)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = distance,
            onValueChange = { distance = it.filter(Char::isDigit) },
            label = { Text("Distância (metros) — opcional") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Treino planejado", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Só entra na projeção até ser marcado como realizado.",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Switch(checked = planned, onCheckedChange = { planned = it })
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notas") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "TSS: ${Fmt.num(previewTss, 1)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    selectedType?.let {
                        Box(Modifier.padding(start = 8.dp)) {
                            val zone = TrainingSessionAnalysisService.intensityZone(it.intensityFactor)
                            ToneChip(zone.label, zone.tone)
                        }
                    }
                }
                Text(
                    "(${durationMin} min × IF ${Fmt.num(selectedType?.intensityFactor ?: 1.0, 2)}² ÷ 60) × 100",
                    style = MaterialTheme.typography.labelSmall,
                )
                previewPace?.let {
                    Text("Ritmo: ${it.display}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (durationMin <= 0) {
                    error = "Informe a duração em minutos."
                    return@Button
                }
                if (typeId == 0L) {
                    error = "Selecione o tipo de treino."
                    return@Button
                }
                vm.saveTraining(
                    Training(
                        id = trainingId ?: 0L,
                        trainingTypeId = typeId,
                        date = date,
                        durationMinutes = durationMin,
                        distanceMeters = distance.toIntOrNull() ?: 0,
                        notes = notes.ifBlank { null },
                        planned = planned,
                        createdAt = createdAt,
                    ),
                ) { onSaved() }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (trainingId == null) "Registrar treino" else "Salvar alterações")
        }

        Box(Modifier.padding(bottom = 40.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
