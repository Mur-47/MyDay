package com.mur47.gunlukprogramim.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mur47.gunlukprogramim.R
import kotlinx.coroutines.flow.collectLatest

private val TABS = listOf(
    "Bugün" to R.drawable.ic_bugun, "Program" to R.drawable.ic_program, "Performans" to R.drawable.ic_performans,
)

@Composable
fun AppRoot(vm: AppViewModel, actions: PermissionActions) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalCategories provides categories) { AppContent(vm, actions) }
}

@Composable
private fun AppContent(vm: AppViewModel, actions: PermissionActions) {
    val appSettings by vm.settings.collectAsStateWithLifecycle()
    var categoriesOpen by rememberSaveable { mutableStateOf(false) }
    val now by vm.now.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val program by vm.program.collectAsStateWithLifecycle()
    val date by vm.selectedDate.collectAsStateWithLifecycle()
    val events by vm.calendarEvents.collectAsStateWithLifecycle()
    val postpone by vm.postpone.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()

    val update by vm.update.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskForm?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(vm::backup)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }

    LaunchedEffect(Unit) {
        vm.messages.collectLatest { message ->
            val result = snackbar.showSnackbar(
                message.text, actionLabel = if (message.undoOperation != null) "Geri al" else null,
                duration = if (message.undoOperation != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undoOperation?.let(vm::undo)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Zemin,
            topBar = {
                Row(Modifier.statusBarsPadding().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (tab == 0) "MyDay" else TABS[tab].first, Modifier.weight(1f),
                        style = if (tab == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        color = if (tab == 0) YaziSoluk else Yazi,
                    )
                    IconButton({ settings = true }, Modifier.size(52.dp)) {
                        Icon(painterResource(R.drawable.ic_ayarlar), "Ayarlar", tint = Yazi)
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Kart) {
                    TABS.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(painterResource(icon), null, Modifier.size(26.dp)) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium, color = if (tab == i) Camgobegi else YaziSoluk) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Camgobegi, unselectedIconColor = YaziSoluk, indicatorColor = KartUst,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (tab) {
                    0 -> TodayScreen(
                        date, now, tasks, events, appSettings.countdown, vm::selectDate,
                        onAdd = { editing = TaskForm.newOneOff(date, now) }, onEdit = { editing = TaskForm.of(it) }, onOpenProgram = { tab = 1 },
                        onChoose = vm::choose, onPostpone = vm::openPostpone, onClear = vm::clearChoice,
                        permissionCard = {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                UpdateCard(update, actions.update)
                                MissingPermission(permissions, actions)
                            }
                        },
                    )
                    1 -> ProgramScreen(program, now.dayOfWeek.value, { editing = TaskForm.of(it, date) }) { editing = TaskForm.newWeekly(it, date) }
                    2 -> PerformanceScreen(tasks.orEmpty(), now.toLocalDate())
                }
            }
        }

        if (settings) {
            BackHandler { settings = false }
            SettingsScreen(
                permissions, actions, appSettings, now.toLocalDate(), vm::setCountdown, vm::setDayEnd, { categoriesOpen = true },
                update, vm::checkUpdate,
                onBackup = { backup.launch("myday-yedek-${now.toLocalDate()}.json") },
                onRestore = { restore.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
                onClose = { settings = false },
            )
        }
        editing?.let { form ->
            BackHandler { editing = null }
            TaskEditScreen(
                form, now.toLocalDate(), program, tasks.orEmpty(),
                onSave = { result, done -> if (result.weekly) vm.saveProgram(result.toTemplates(), done) else vm.saveOneOff(result.toDayTask(), done) },
                onDelete = { if (form.weekly) vm.deleteProgram(form.id) else vm.deleteOneOff(form.id) },
                onCategories = { categoriesOpen = true }, onClose = { editing = null },
            )
        }
        if (categoriesOpen) {
            BackHandler { categoriesOpen = false }
            CategoriesScreen(vm::saveCategory, vm::deleteCategory) { categoriesOpen = false }
        }
        postpone?.let { state ->
            BackHandler { vm.closePostpone() }
            PostponeScreen(state, now.toLocalDate(), appSettings.dayEndMin, vm::editDraft, vm::confirmPostpone, vm::closePostpone)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp))
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null }, containerColor = Kart,
            title = { Text("Yedek geri yüklensin mi?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text("Uygulamadaki program ve geçmişin yerine yedektekiler gelir.", style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = { TextButton({ restoreUri = null; vm.restore(uri) }) { Text("Geri yükle", color = Camgobegi) } },
            dismissButton = { TextButton({ restoreUri = null }) { Text("Vazgeç", color = YaziSoluk) } },
        )
    }
}

@Composable
private fun MissingPermission(permissions: Permissions, actions: PermissionActions) {
    val prefs = LocalContext.current.getSharedPreferences("izin_kartlari", Context.MODE_PRIVATE)
    var dismissed by remember { mutableStateOf(prefs.getStringSet("kapatilan", emptySet()).orEmpty()) }
    fun dismiss(key: String) {
        dismissed = dismissed + key
        prefs.edit().putStringSet("kapatilan", dismissed).apply()
    }
    when {
        !permissions.notifications && "bildirim" !in dismissed -> PermissionCard(
            "Bildirimleri aç", "Görevden önce hatırlatayım, bitince \"Yaptın mı?\" diye sorayım.",
            actions.notifications,
        ) { dismiss("bildirim") }
        !permissions.exactAlarms && "alarm" !in dismissed -> PermissionCard(
            "Tam zamanında haber ver", "Açılan ekranda \"Alarm ve hatırlatıcı ayarlamaya izin ver\" seçeneğini aç.",
            actions.exactAlarms,
        ) { dismiss("alarm") }
        !permissions.calendar && "takvim" !in dismissed -> PermissionCard(
            "Takvim uyarısı (isteğe bağlı)",
            "Görev saatinle çakışan etkinlik varsa uyarırım. Takvimini yalnızca okurum, asla değiştirmem.",
            actions.calendar,
        ) { dismiss("takvim") }
    }
}
