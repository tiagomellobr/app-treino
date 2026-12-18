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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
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
import br.com.tdm.treino.data.TrainingType
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.domain.TrainingSessionAnalysisService
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.ColorPicker
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.theme.parseHexColor
import kotlin.math.round

@Composable
fun TypeListScreen(vm: AppViewModel, onEdit: (Long) -> Unit) {
    val types by vm.types.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<TrainingType?>(null) }

    if (types.isEmpty()) {
        EmptyState("Nenhum tipo cadastrado. Toque em + para criar.")
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(types, key = { it.id }) { type ->
            val color = parseHexColor(type.color)
            val zone = TrainingSessionAnalysisService.intensityZone(type.intensityFactor)
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(width = 4.dp, height = 48.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(color)
                    )
                    Column(
                        Modifier
                            .padding(start = 10.dp)
                            .weight(1f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                type.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(Modifier.padding(start = 6.dp)) { ToneChip(zone.label, zone.tone) }
                        }
                        Text(
                            "IF ${Fmt.num(type.intensityFactor, 2)} · ${Fmt.num(
                                br.com.tdm.treino.data.Training.calculateTss(60, type.intensityFactor), 0,
                            )} TSS por hora",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        type.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = { onEdit(type.id) }) { Icon(Icons.Default.Edit, "Editar") }
                    IconButton(onClick = { confirmDelete = type }) { Icon(Icons.Default.Delete, "Excluir") }
                }
            }
        }
        item { Box(Modifier.height(72.dp)) }
    }

    confirmDelete?.let { type ->
        var count by remember(type.id) { mutableStateOf<Int?>(null) }
        LaunchedEffect(type.id) { count = vm.trainingCountForType(type.id) }

        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Excluir \"${type.name}\"?") },
            text = {
                Text(
                    when (val c = count) {
                        null -> "Verificando treinos vinculados…"
                        0 -> "O tipo será removido permanentemente."
                        else -> "Este tipo tem $c treino(s) registrado(s). " +
                            "Excluir o tipo apaga também esses treinos."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = count != null,
                    onClick = {
                        vm.deleteType(type)
                        confirmDelete = null
                    },
                ) { Text(if ((count ?: 0) > 0) "Excluir tudo" else "Excluir") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun TypeFormScreen(vm: AppViewModel, typeId: Long?, onSaved: () -> Unit) {
    var loaded by remember { mutableStateOf(typeId == null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#3B82F6") }
    var intensity by remember { mutableStateOf(1.0f) }
    var createdAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(typeId) {
        if (typeId != null) {
            vm.type(typeId)?.let {
                name = it.name
                description = it.description.orEmpty()
                color = it.color
                intensity = it.intensityFactor.toFloat()
                createdAt = it.createdAt
            }
            loaded = true
        }
    }
    if (!loaded) return

    val zone = TrainingSessionAnalysisService.intensityZone(intensity.toDouble())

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
            label = { Text("Nome") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Descrição") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Intensity Factor: ${Fmt.num(intensity.toDouble(), 2)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(Modifier.padding(start = 8.dp)) { ToneChip(zone.label, zone.tone) }
            }
            Slider(
                value = intensity,
                onValueChange = { intensity = (round(it * 100) / 100f) },
                valueRange = 0.5f..1.5f,
                steps = 99,
            )
            Text(zone.text, style = MaterialTheme.typography.labelSmall)
            Text(
                "Uma hora deste treino vale ${Fmt.num(
                    br.com.tdm.treino.data.Training.calculateTss(60, intensity.toDouble()), 0,
                )} TSS.",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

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
                    error = "Informe o nome do tipo."
                    return@Button
                }
                vm.saveType(
                    TrainingType(
                        id = typeId ?: 0L,
                        name = name.trim(),
                        description = description.ifBlank { null },
                        color = color,
                        intensityFactor = intensity.toDouble(),
                        createdAt = createdAt,
                    ),
                ) { onSaved() }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (typeId == null) "Criar tipo" else "Salvar alterações")
        }

        if (typeId != null) {
            Text(
                "Alterar o IF recalcula o TSS de todos os treinos deste tipo.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Box(Modifier.padding(bottom = 40.dp))
    }
}
