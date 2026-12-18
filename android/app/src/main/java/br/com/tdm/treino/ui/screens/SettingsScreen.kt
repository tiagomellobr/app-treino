package br.com.tdm.treino.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trainings by vm.trainings.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()

    var pendingImport by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = vm.exportJson()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
            }
            status = "Backup exportado."
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }
            if (text.isNullOrBlank()) {
                status = "Não foi possível ler o arquivo."
            } else {
                pendingImport = text
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                SectionTitle("Seus dados")
                Text(
                    "${trainings.size} treinos · ${types.size} tipos · ${events.size} eventos",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Tudo fica salvo apenas neste aparelho, sem conta e sem internet.",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                SectionTitle("Backup")
                Text(
                    "Exporte um arquivo JSON para guardar ou transferir para outro aparelho. " +
                        "O mesmo formato é gerado pelo app web com `php bin/console app:export-json`.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = { exportLauncher.launch("treino-${LocalDate.now()}.json") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) { Text("Exportar JSON") }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                ) { Text("Importar JSON") }
                Text(
                    "A importação substitui todos os dados atuais do aplicativo.",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                SectionTitle("Como o TSS é calculado")
                Text(
                    "TSS = (minutos × IF²) ÷ 60 × 100\n" +
                        "CTL (fitness): média exponencial de 42 dias\n" +
                        "ATL (fadiga): média exponencial de 7 dias\n" +
                        "TSB (forma) = CTL de ontem − ATL de ontem",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        status?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }

    pendingImport?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Substituir todos os dados?") },
            text = {
                Text(
                    "A importação apaga os ${trainings.size} treinos, ${types.size} tipos e " +
                        "${events.size} eventos atuais e grava o conteúdo do arquivo no lugar."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.importJson(json) { result ->
                        status = result?.let {
                            "Importado: ${it.trainings} treinos, ${it.types} tipos, ${it.events} eventos." +
                                if (it.skipped > 0) " ${it.skipped} treino(s) sem tipo foram ignorados." else ""
                        } ?: "Falha ao importar."
                    }
                    pendingImport = null
                }) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancelar") } },
        )
    }
}
