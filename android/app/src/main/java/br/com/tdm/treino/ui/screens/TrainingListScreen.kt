package br.com.tdm.treino.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import br.com.tdm.treino.data.TrainingWithType
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.domain.Tone
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.theme.parseHexColor
import java.time.LocalDate

private enum class Filter(val label: String) { ALL("Todos"), DONE("Realizados"), PLANNED("Planejados") }

@Composable
fun TrainingListScreen(
    vm: AppViewModel,
    onOpen: (Long) -> Unit,
    onEdit: (Long) -> Unit,
) {
    val all by vm.trainings.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(Filter.ALL) }
    var confirmDelete by remember { mutableStateOf<TrainingWithType?>(null) }
    val today = LocalDate.now()

    val list = when (filter) {
        Filter.ALL -> all
        Filter.DONE -> all.filter { !it.planned }
        Filter.PLANNED -> all.filter { it.planned }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Filter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f.label) },
                )
            }
        }

        if (list.isEmpty()) {
            EmptyState("Nenhum treino aqui ainda. Toque em + para registrar.")
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(list, key = { it.id }) { t ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(t.id) },
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(width = 4.dp, height = 44.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(parseHexColor(t.typeColor))
                        )
                        Column(
                            Modifier
                                .padding(start = 10.dp)
                                .weight(1f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    t.typeName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (t.planned) {
                                    Box(Modifier.padding(start = 6.dp)) {
                                        ToneChip(
                                            if (t.date < today) "Atrasado" else "Planejado",
                                            if (t.date < today) Tone.WARN else Tone.INFO,
                                        )
                                    }
                                }
                            }
                            Text(
                                "${Fmt.date(t.date)} · ${Fmt.duration(t.durationMinutes)}" +
                                    if (t.distanceMeters > 0) " · ${Fmt.distance(t.distanceMeters)}" else "",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                "${Fmt.num(t.tss, 0)} TSS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                        if (t.planned && t.date <= today) {
                            IconButton(onClick = { vm.markDone(t.id) }) {
                                Icon(Icons.Default.Check, "Marcar como realizado")
                            }
                        }
                        IconButton(onClick = { onEdit(t.id) }) {
                            Icon(Icons.Default.Edit, "Editar")
                        }
                        IconButton(onClick = { confirmDelete = t }) {
                            Icon(Icons.Default.Delete, "Excluir")
                        }
                    }
                }
            }
            item { Box(Modifier.height(72.dp)) }
        }
    }

    confirmDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Excluir treino?") },
            text = { Text("${t.typeName} em ${Fmt.date(t.date)} será removido permanentemente.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTraining(t.id)
                    confirmDelete = null
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") }
            },
        )
    }
}
