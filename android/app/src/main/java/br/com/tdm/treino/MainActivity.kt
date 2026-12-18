package br.com.tdm.treino

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.screens.DashboardScreen
import br.com.tdm.treino.ui.screens.EventFormScreen
import br.com.tdm.treino.ui.screens.EventListScreen
import br.com.tdm.treino.ui.screens.SettingsScreen
import br.com.tdm.treino.ui.screens.TrainingDetailScreen
import br.com.tdm.treino.ui.screens.TrainingFormScreen
import br.com.tdm.treino.ui.screens.TrainingListScreen
import br.com.tdm.treino.ui.screens.TypeFormScreen
import br.com.tdm.treino.ui.screens.TypeListScreen
import br.com.tdm.treino.ui.theme.TreinoTheme

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("dashboard", "PMC", Icons.Default.ShowChart),
    Tab("trainings", "Treinos", Icons.AutoMirrored.Filled.List),
    Tab("events", "Eventos", Icons.Default.DateRange),
    Tab("types", "Tipos", Icons.Default.Tune),
    Tab("settings", "Ajustes", Icons.Default.Settings),
)

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TreinoTheme {
                TreinoApp(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TreinoApp(vm: AppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    val isTab = tabs.any { it.route == route }
    val title = when {
        route == "dashboard" -> "Painel"
        route == "trainings" -> "Treinos"
        route == "events" -> "Eventos"
        route == "types" -> "Tipos de treino"
        route == "settings" -> "Ajustes"
        route?.startsWith("training/new") == true -> "Novo treino"
        route?.startsWith("training/edit") == true -> "Editar treino"
        route?.startsWith("training/") == true -> "Treino"
        route?.startsWith("type/") == true -> "Tipo de treino"
        route?.startsWith("event/") == true -> "Evento"
        else -> "Treino"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (!isTab) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            val target = when (route) {
                "trainings", "dashboard" -> "training/new"
                "types" -> "type/new"
                "events" -> "event/new"
                else -> null
            }
            if (target != null) {
                FloatingActionButton(onClick = { navController.navigate(target) }) {
                    Icon(Icons.Default.Add, "Adicionar")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            NavHost(navController, startDestination = "dashboard") {
                composable("dashboard") {
                    DashboardScreen(vm) { navController.navigate("training/$it") }
                }
                composable("trainings") {
                    TrainingListScreen(
                        vm,
                        onOpen = { navController.navigate("training/$it") },
                        onEdit = { navController.navigate("training/edit/$it") },
                    )
                }
                composable("events") {
                    EventListScreen(vm) { navController.navigate("event/$it") }
                }
                composable("types") {
                    TypeListScreen(vm) { navController.navigate("type/$it") }
                }
                composable("settings") { SettingsScreen(vm) }

                composable("training/new") {
                    TrainingFormScreen(vm, null) { navController.popBackStack() }
                }
                composable(
                    "training/edit/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    TrainingFormScreen(vm, entry.arguments?.getLong("id")) { navController.popBackStack() }
                }
                composable(
                    "training/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    TrainingDetailScreen(vm, entry.arguments?.getLong("id") ?: 0L) { id ->
                        navController.navigate("training/$id")
                    }
                }

                composable("type/new") {
                    TypeFormScreen(vm, null) { navController.popBackStack() }
                }
                composable(
                    "type/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    TypeFormScreen(vm, entry.arguments?.getLong("id")) { navController.popBackStack() }
                }

                composable("event/new") {
                    EventFormScreen(vm, null) { navController.popBackStack() }
                }
                composable(
                    "event/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    EventFormScreen(vm, entry.arguments?.getLong("id")) { navController.popBackStack() }
                }
            }
        }
    }
}
