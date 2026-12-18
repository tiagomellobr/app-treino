package br.com.tdm.treino.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.tdm.treino.data.Event
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.domain.Tone
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.ColorPicker
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.theme.parseHexColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
fun EventListScreen(vm: AppViewModel, onEdit: (Long) -> Unit) {
    val events by vm.events.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<Event?>(null) }
    val today = LocalDate.now()

    if (events.isEmpty()) {
        EmptyState("Nenhum evento cadastrado. Toque em + para criar sua próxima prova.")
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(events, key = { it.id }) { event ->
            val days = ChronoUnit.DAYS.between(today, event.date).toInt()
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(width = 4.dp, height = 44.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(parseHexColor(event.color))
                    )
                    Column(
                        Modifier
                            .padding(start = 10.dp)
                            .weight(1f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                event.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(Modifier.padding(start = 6.dp)) {
                                ToneChip(
                                    when {
                                        days < 0 -> "Passado"
                                        days == 0 -> "Hoje"
                                        else -> "faltam $days d"
                                    },
                                    if (days < 0) Tone.NEUTRAL else if (days <= 14) Tone.WARN else Tone.INFO,
                                )
                            }
                        }
                        Text(Fmt.date(event.date), style = MaterialTheme.typography.labelMedium)
                        event.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = { onEdit(event.id) }) { Icon(Icons.Default.Edit, "Editar") }
                    IconButton(onClick = { confirmDelete = event }) { Icon(Icons.Default.Delete, "Excluir") }
                }
            }
        }
        item { Box(Modifier.height(72.dp)) }
    }

    confirmDelete?.let { event ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Excluir \"${event.name}\"?") },
            text = { Text("O evento será removido permanentemente.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteEvent(event.id)
                    confirmDelete = null
                }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventFormScreen(vm: AppViewModel, eventId: Long?, onSaved: () -> Unit) {
    var loaded by remember { mutableStateOf(eventId == null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#F59E0B") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var createdAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(eventId) {
        if (eventId != null) {
            vm.event(eventId)?.let {
                name = it.name
                description = it.description.orEmpty()
                color = it.color
                date = it.date
                createdAt = it.createdAt
            }
            loaded = true
        }
    }
    if (!loaded) return

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nome do evento") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Data: ${Fmt.date(date)}")
        }
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Descrição") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Column {
            Text("Cor", style = MaterialTheme.typography.bodyMedium)
            ColorPicker(color, { color = it })
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (name.isBlank()) {
                    error = "Informe o nome do evento."
                    return@Button
                }
                vm.saveEvent(
                    Event(
                        id = eventId ?: 0L,
                        name = name.trim(),
                        date = date,
                        description = description.ifBlank { null },
                        color = color,
                        createdAt = createdAt,
                    ),
                ) { onSaved() }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (eventId == null) "Criar evento" else "Salvar alterações")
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
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
