package com.mur47.gunlukprogramim.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mur47.gunlukprogramim.App
import com.mur47.gunlukprogramim.core.BackupException
import com.mur47.gunlukprogramim.core.AppSettings
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.Countdown
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.Move
import com.mur47.gunlukprogramim.core.MoveKind
import com.mur47.gunlukprogramim.core.MoveRequest
import com.mur47.gunlukprogramim.core.PlanResult
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.toMin
import com.mur47.gunlukprogramim.data.CalendarEvent
import com.mur47.gunlukprogramim.data.conflicting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime

data class Draft(val task: DayTask, val date: LocalDate? = null, val startMin: Int? = null)

data class PostponeState(
    val drafts: List<Draft>,
    val result: PlanResult? = null,
    /** Yeni yerinde takvim etkinliğiyle çakışan görevler. */
    val conflicts: Map<Long, List<CalendarEvent>> = emptyMap(),
)

data class UiMessage(val text: String, val undoOperation: Long? = null)

data class Permissions(val notifications: Boolean, val exactAlarms: Boolean, val calendar: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val repo = app.repository

    val now: StateFlow<LocalDateTime> = flow {
        while (true) { emit(app.clock().withSecond(0).withNano(0)); delay(5_000) }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), app.clock().withSecond(0).withNano(0))

    /** Null: henüz yüklenmedi. */
    val tasks: StateFlow<List<DayTask>?> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val program: StateFlow<List<TemplateTask>> = repo.program.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<Category>> = repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val settings: StateFlow<AppSettings> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val selectedDate = MutableStateFlow(app.clock().toLocalDate())
    val postpone = MutableStateFlow<PostponeState?>(null)
    val permissions = MutableStateFlow(readPermissions())
    private val refresh = MutableStateFlow(0)

    val calendarEvents: StateFlow<List<CalendarEvent>> = combine(selectedDate, refresh) { d, _ -> d }
        .mapLatest { app.calendar.events(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val messageChannel = Channel<UiMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    private var lastToday = app.clock().toLocalDate()
    private var planJob: Job? = null

    init {
        viewModelScope.launch { repo.ensureDays() }
        viewModelScope.launch {
            now.collect {
                val today = it.toLocalDate()
                if (today != lastToday) {
                    if (selectedDate.value == lastToday) selectedDate.value = today
                    lastToday = today
                    repo.ensureDays()
                }
            }
        }
    }

    /** Uygulama öne geldiğinde: izinler ve takvim ayarlardan değişmiş olabilir. */
    fun onResume() {
        permissions.value = readPermissions()
        refresh.update { it + 1 }
        viewModelScope.launch { repo.ensureDays(); app.syncAlarms() }
        viewModelScope.launch { app.updater.check() }
    }

    private fun readPermissions() =
        Permissions(app.notifier.allowed(), app.scheduler.canBeExact(), app.calendar.hasPermission())

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
        viewModelScope.launch { repo.ensureDay(date) }
    }

    private fun say(text: String, undo: Long? = null) { messageChannel.trySend(UiMessage(text, undo)) }

    fun choose(task: DayTask, status: Status) {
        viewModelScope.launch { repo.setStatus(task.id, status)?.let { say(it) } }
    }

    /** Seçimi (ve ertelemeyse tüm kaydırmayı) geri alır. */
    fun clearChoice(task: DayTask) {
        viewModelScope.launch {
            val error = if (task.status == Status.ERTELENDI) repo.undoFor(task.id) else repo.setStatus(task.id, Status.BEKLIYOR)
            say(error ?: if (task.status == Status.ERTELENDI) "Erteleme geri alındı." else "Seçim geri alındı.")
        }
    }

    fun undo(operationId: Long) {
        viewModelScope.launch { say(repo.undo(operationId) ?: "Erteleme geri alındı.") }
    }

    // --- Erteleme ---

    fun openPostpone(task: DayTask) {
        val now = app.clock()
        val today = now.toLocalDate()
        var date = maxOf(task.date, today)
        var start = task.startMin
        if (date == today) {
            val soon = (now.toLocalTime().toMin() + 14) / 5 * 5
            start = maxOf(if (task.date == today) task.startMin + 30 else task.startMin, soon)
        } else if (date == task.date) start += 30
        if (start + task.durationMin > settings.value.dayEndMin) { date = date.plusDays(1); start = task.startMin }
        postpone.value = PostponeState(listOf(Draft(task, date, start)))
        replan()
    }

    fun openPostpone(taskId: Long) {
        viewModelScope.launch {
            app.notifier.cancel(taskId)
            val task = repo.task(taskId) ?: return@launch
            selectDate(task.date)
            if (task.status != Status.ERTELENDI) openPostpone(task)
        }
    }

    fun openTask(taskId: Long) {
        viewModelScope.launch { repo.task(taskId)?.let { selectDate(it.date) } }
    }

    fun closePostpone() { planJob?.cancel(); postpone.value = null }

    fun editDraft(index: Int, date: LocalDate?, startMin: Int?) {
        val state = postpone.value ?: return
        // Sonraki cevaplar bu seçime bağlıydı; değişince yeniden sorulur.
        postpone.value = PostponeState(
            state.drafts.take(index) + state.drafts[index].copy(date = date, startMin = startMin),
        )
        replan()
    }

    private fun requests(drafts: List<Draft>) = drafts
        .takeWhile { it.date != null && it.startMin != null }
        .map { MoveRequest(it.task.id, it.date!!, it.startMin!!) }

    private fun replan() {
        planJob?.cancel()
        planJob = viewModelScope.launch {
            val state = postpone.value ?: return@launch
            val requests = requests(state.drafts)
            if (requests.isEmpty()) return@launch
            val result = repo.plan(state.drafts[0].task.id, requests)
            val drafts = if (result is PlanResult.NeedsNewTime && state.drafts.size == requests.size) {
                state.drafts + Draft(result.task)
            } else state.drafts
            postpone.value = PostponeState(drafts, result, conflicts(result.moves))
        }
    }

    private suspend fun conflicts(moves: List<Move>): Map<Long, List<CalendarEvent>> {
        val events = moves.map { it.newDate }.distinct().associateWith { app.calendar.events(it) }
        return moves.associate { m ->
            m.task.id to events.getValue(m.newDate).conflicting(m.newDate, m.newStart, m.task.durationMin)
        }.filterValues { it.isNotEmpty() }
    }

    fun confirmPostpone() {
        val state = postpone.value ?: return
        val shown = (state.result as? PlanResult.Ready)?.moves ?: return
        viewModelScope.launch {
            // Ekran açıkken bildirimden seçim yapılmış ya da saat geçmiş olabilir: onaylanan plan hâlâ geçerli mi?
            val fresh = repo.plan(state.drafts[0].task.id, requests(state.drafts))
            fun signature(m: List<Move>) = m.map { listOf(it.task.id, it.newDate, it.newStart, it.kind) }
            if (fresh !is PlanResult.Ready || signature(fresh.moves) != signature(shown)) {
                postpone.value = state.copy(result = fresh, conflicts = conflicts(fresh.moves))
                say("Plan değişti, yeni saatleri kontrol et.")
                return@launch
            }
            postpone.value = null
            val op = repo.applyPlan(fresh.moves)
            val others = fresh.moves.count { it.kind == MoveKind.KAYDI }
            say(if (others == 0) "Görev ertelendi." else "Görev ertelendi, $others görev kaydı.", op)
        }
    }

    // --- Program ---

    fun saveProgram(tasks: List<TemplateTask>, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repo.saveProgram(tasks)) }
    }

    fun saveOneOff(task: DayTask, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val error = repo.saveOneOff(task)
            if (error == null) selectDate(task.date)
            onResult(error)
        }
    }

    fun deleteOneOff(id: Long) {
        viewModelScope.launch { repo.deleteOneOff(id); say("Görev silindi.") }
    }

    // --- Güncelleme ---

    val update get() = app.updater.state

    /** İndirme, ekran döndürülse ya da kapansa da sürsün diye uygulama kapsamında çalışır. */
    fun installUpdate() { app.scope.launch { app.updater.downloadAndInstall() } }

    fun checkUpdate() {
        viewModelScope.launch {
            say(
                when (app.updater.check(force = true)) {
                    true -> "Yeni sürüm var."
                    false -> "Uygulama güncel."
                    null -> "Güncelleme denetlenemedi. İnternet bağlantını kontrol et."
                },
            )
        }
    }

    // --- Kategoriler ve ayarlar ---

    fun saveCategory(category: Category, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repo.saveCategory(category)) }
    }

    fun deleteCategory(key: String, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repo.deleteCategory(key)) }
    }

    fun setCountdown(countdown: Countdown?) { viewModelScope.launch { repo.setCountdown(countdown) } }
    fun setDayEnd(min: Int) { viewModelScope.launch { repo.setDayEnd(min) } }

    fun deleteProgram(id: Long) {
        viewModelScope.launch { repo.deleteProgram(id); say("Görev programdan silindi.") }
    }

    // --- Yedek ---

    fun backup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = repo.exportJson()
                withContext(Dispatchers.IO) {
                    val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                    out.bufferedWriter().use { it.write(text) }
                }
                say("Yedek kaydedildi.")
            } catch (e: IOException) {
                say("Yedek kaydedilemedi.")
            } catch (e: SecurityException) {
                say("Yedek kaydedilemedi: dosyaya erişim yok.")
            }
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: throw IOException()
                    input.bufferedReader().use { it.readText() }
                }
                repo.importJson(text)
                say("Yedek geri yüklendi.")
            } catch (e: BackupException) {
                say(e.message ?: "Yedek dosyası bozuk.")
            } catch (e: IOException) {
                say("Dosya okunamadı.")
            } catch (e: SecurityException) {
                say("Dosyaya erişim yok.")
            }
        }
    }
}
