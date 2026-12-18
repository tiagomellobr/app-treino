package br.com.tdm.treino.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.tdm.treino.data.Event
import br.com.tdm.treino.data.ImportResult
import br.com.tdm.treino.data.Repository
import br.com.tdm.treino.data.Training
import br.com.tdm.treino.data.TrainingType
import br.com.tdm.treino.data.TrainingWithType
import br.com.tdm.treino.domain.Analysis
import br.com.tdm.treino.domain.PmcDay
import br.com.tdm.treino.domain.PmcService
import br.com.tdm.treino.domain.SessionAnalysis
import br.com.tdm.treino.domain.TrainingAnalysisService
import br.com.tdm.treino.domain.TrainingSessionAnalysisService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DashboardState(
    val loaded: Boolean = false,
    val stats: PmcDay = PmcDay(LocalDate.now(), 0.0, 0.0, 0.0, 0.0),
    val dates: List<LocalDate> = emptyList(),
    val actual: List<PmcDay> = emptyList(),
    val projected: List<PmcDay> = emptyList(),
    val hasPlanned: Boolean = false,
    val events: List<Event> = emptyList(),
    val recent: List<TrainingWithType> = emptyList(),
    val analysis: Analysis = Analysis(hasData = false),
    val startDate: LocalDate = LocalDate.now(),
    val endDate: LocalDate = LocalDate.now(),
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    val types: StateFlow<List<TrainingType>> = repo.observeTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trainings: StateFlow<List<TrainingWithType>> = repo.observeTrainings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<Event>> = repo.observeEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    val dashboard: StateFlow<DashboardState> =
        combine(repo.observeTrainings(), repo.observeEvents()) { allTrainings, allEvents ->
            buildDashboard(allTrainings, allEvents)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())

    init {
        viewModelScope.launch { repo.seedIfEmpty() }
    }

    private fun buildDashboard(all: List<TrainingWithType>, allEvents: List<Event>): DashboardState {
        val today = LocalDate.now()
        val done = all.filter { !it.planned }
        // Overdue planned sessions never happened, so they are left out of the projection.
        val upcoming = all.filter { it.planned && it.date >= today }

        val latestFutureEvent = allEvents.filter { it.date >= today }.maxByOrNull { it.date }
        val horizon = upcoming.map { it.date } + listOfNotNull(latestFutureEvent?.date)
        val endDate = horizon.maxOrNull()?.plusDays(1) ?: today
        val startDate = endDate.minusDays(90)

        val pmc = PmcService.calculate(done, startDate, endDate)
        val projected = PmcService.calculate(done + upcoming, startDate, endDate)
        val overdue = all.count { it.planned && it.date < today }

        val analysis = TrainingAnalysisService.analyze(
            done = done,
            upcoming = upcoming,
            overdueCount = overdue,
            nextEvent = allEvents.filter { it.date >= today }.minByOrNull { it.date },
            today = today,
        )

        return DashboardState(
            loaded = true,
            stats = PmcService.currentStats(done),
            dates = pmc.map { it.date },
            actual = pmc,
            projected = projected,
            hasPlanned = upcoming.isNotEmpty(),
            events = allEvents.filter { it.date in startDate..endDate },
            recent = done.take(10),
            analysis = analysis,
            startDate = startDate,
            endDate = endDate,
        )
    }

    suspend fun sessionAnalysis(id: Long): Pair<TrainingWithType, SessionAnalysis>? {
        val training = repo.training(id) ?: return null
        val analysis = TrainingSessionAnalysisService.analyze(
            training,
            repo.allTrainings(),
            repo.allEvents(),
            LocalDate.now(),
        )
        return training to analysis
    }

    suspend fun training(id: Long) = repo.training(id)
    suspend fun type(id: Long) = repo.type(id)
    suspend fun event(id: Long) = repo.event(id)
    suspend fun trainingCountForType(id: Long) = repo.trainingCountForType(id)

    fun saveTraining(training: Training, onDone: () -> Unit = {}) = viewModelScope.launch {
        repo.saveTraining(training)
        _message.value = if (training.planned) "Treino planejado." else "Treino salvo."
        onDone()
    }

    fun deleteTraining(id: Long) = viewModelScope.launch {
        repo.deleteTraining(id)
        _message.value = "Treino removido."
    }

    fun markDone(id: Long) = viewModelScope.launch {
        repo.markDone(id)
        _message.value = "Treino marcado como realizado."
    }

    fun saveType(type: TrainingType, onDone: () -> Unit = {}) = viewModelScope.launch {
        repo.saveType(type)
        _message.value = "Tipo de treino salvo."
        onDone()
    }

    fun deleteType(type: TrainingType) = viewModelScope.launch {
        repo.deleteType(type)
        _message.value = "Tipo removido."
    }

    fun saveEvent(event: Event, onDone: () -> Unit = {}) = viewModelScope.launch {
        repo.saveEvent(event)
        _message.value = "Evento salvo."
        onDone()
    }

    fun deleteEvent(id: Long) = viewModelScope.launch {
        repo.deleteEvent(id)
        _message.value = "Evento removido."
    }

    suspend fun exportJson(): String = repo.exportJson()

    fun importJson(json: String, onDone: (ImportResult?) -> Unit) = viewModelScope.launch {
        try {
            val result = repo.importJson(json)
            _message.value = "Importados: ${result.trainings} treinos, " +
                "${result.types} tipos, ${result.events} eventos."
            onDone(result)
        } catch (e: IllegalArgumentException) {
            _message.value = e.message ?: "Falha ao importar."
            onDone(null)
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
