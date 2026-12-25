package com.mur47.gunlukprogramim.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.R
import com.mur47.gunlukprogramim.core.Countdown
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.Stats
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.daysUntil
import com.mur47.gunlukprogramim.core.epochMinute
import com.mur47.gunlukprogramim.core.formatDuration
import com.mur47.gunlukprogramim.core.formatMin
import com.mur47.gunlukprogramim.core.formatRange
import com.mur47.gunlukprogramim.core.toMin
import com.mur47.gunlukprogramim.data.CalendarEvent
import com.mur47.gunlukprogramim.data.conflicting
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun TodayScreen(
    date: LocalDate,
    now: LocalDateTime,
    tasks: List<DayTask>?,
    events: List<CalendarEvent>,
    countdown: Countdown?,
    onDate: (LocalDate) -> Unit,
    onAdd: () -> Unit,
    onEdit: (DayTask) -> Unit,
    onOpenProgram: () -> Unit,
    onChoose: (DayTask, Status) -> Unit,
    onPostpone: (DayTask) -> Unit,
    onClear: (DayTask) -> Unit,
    permissionCard: @Composable () -> Unit = {},
) {
    val today = now.toLocalDate()
    val dayTasks = tasks.orEmpty().filter { it.date == date }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { DayHeader(date, today, dayTasks, countdown, onDate) }
        item { permissionCard() }
        if (tasks != null && dayTasks.isEmpty()) {
            item {
                Panel {
                    Text("Bu gün için görev yok.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Her hafta tekrarlayan işlerini Program sekmesine, tek seferlikleri doğrudan bu güne ekle.",
                        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                    )
                    SoftButton("Haftalık programı kur", onOpenProgram, Modifier.fillMaxWidth())
                }
            }
        }
        items(dayTasks, key = { it.id }) { task ->
            TaskCard(
                task = task,
                active = task.status == Status.BEKLIYOR &&
                    epochMinute(today, now.toLocalTime().toMin()) in task.startEpochMin until task.endEpochMin,
                today = today,
                conflicts = if (task.status == Status.BEKLIYOR) events.conflicting(task) else emptyList(),
                overlaps = dayTasks.firstOrNull {
                    it.id != task.id && task.status == Status.BEKLIYOR && it.status == Status.BEKLIYOR &&
                        it.startMin < task.endMin && it.endMin > task.startMin
                },
                onChoose = onChoose, onPostpone = onPostpone, onClear = onClear, onEdit = onEdit,
                modifier = Modifier.animateItem(),
            )
        }
        if (tasks != null && date >= today) {
            item { SoftButton("Görev veya hatırlatıcı ekle", onAdd, Modifier.fillMaxWidth(), rememberVectorPainter(Icons.Filled.Add), Camgobegi) }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, today: LocalDate, tasks: List<DayTask>, countdown: Countdown?, onDate: (LocalDate) -> Unit) {
    val completion = Stats.completion(tasks, date, date)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onDate(date.minusDays(1)) }, Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Önceki gün", Modifier.size(32.dp), tint = Yazi)
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = date != today, onClickLabel = "Bugüne dön") { onDate(today) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val relative = relativeDay(date, today)
                Text(relative ?: date.long(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    when {
                        relative == null -> "Bugüne dön"
                        date == today -> date.long()
                        else -> "${date.long()} · Bugüne dön"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (date == today) YaziSoluk else Camgobegi, textAlign = TextAlign.Center,
                )
            }
            IconButton({ onDate(date.plusDays(1)) }, Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Sonraki gün", Modifier.size(32.dp), tint = Yazi)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProgressRing(completion, Modifier.size(160.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        if (completion.total == 0) "Görev yok" else "${completion.done}/${completion.total} görev yapıldı",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val left = tasks.filter { it.status == Status.BEKLIYOR }.sumOf { it.durationMin }
                    if (left > 0) {
                        Text("${formatDuration(left)} kaldı", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                    }
                }
                if (countdown != null) CountdownView(countdown, today)
            }
        }
    }
}

@Composable
private fun CountdownView(countdown: Countdown, today: LocalDate) {
    val days = daysUntil(today, countdown.date)
    Column {
        Text("${countdown.name} · ${countdown.date.dayAndYear()}", style = MaterialTheme.typography.labelMedium, color = YaziSoluk)
        Text(
            when {
                days > 0 -> "$days gün kaldı"
                days == 0L -> "Bugün"
                else -> "Geçti"
            },
            style = MaterialTheme.typography.titleLarge, color = Camgobegi,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: DayTask, active: Boolean, today: LocalDate, conflicts: List<CalendarEvent>, overlaps: DayTask?,
    onChoose: (DayTask, Status) -> Unit, onPostpone: (DayTask) -> Unit, onClear: (DayTask) -> Unit,
    onEdit: (DayTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = categoryOf(task.type)
    val color = category.tint
    val shape = RoundedCornerShape(24.dp)
    val burst = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(task.status) }
    val view = LocalView.current
    LaunchedEffect(task.status) {
        val completed = previous != Status.YAPILDI && task.status == Status.YAPILDI
        previous = task.status
        if (completed) {
            view.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
            )
            burst.snapTo(0f)
            burst.animateTo(1f, tween(750))
        }
    }
    Box(modifier.then(if (active) Modifier.glow(color, 24.dp, alpha = 0.4f) else Modifier)) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Kart)
                .border(if (active) 2.dp else 1.dp, if (active) color else Cizgi, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(category.name, color)
                if (active) Tag("Şimdi", Yazi)
                if (task.carried) Tag("Ertelenip geldi", YaziSoluk)
                if (task.shifted) Tag("Saati kaydı", YaziSoluk)
                if (task.isReminder) Tag("Hatırlatıcı", YaziSoluk)
                if (task.fixed) Tag("Sabit saat", YaziSoluk)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    task.title, style = MaterialTheme.typography.titleLarge,
                    color = if (task.status == Status.BEKLIYOR) Yazi else YaziSoluk,
                    textDecoration = if (task.status == Status.YAPILDI) TextDecoration.LineThrough else null,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(formatRange(task.startMin, task.durationMin), style = MaterialTheme.typography.titleMedium, color = color)
                    if (!task.isReminder) {
                        Text(formatDuration(task.durationMin), style = MaterialTheme.typography.bodyLarge, color = YaziSoluk)
                    }
                }
            }
            if (task.isOneOff && task.status == Status.BEKLIYOR && task.date >= today) {
                IconButton({ onEdit(task) }, Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Edit, "Görevi düzenle", Modifier.size(22.dp), tint = YaziSoluk)
                }
            }
            }
            conflicts.forEach {
                Warning("Takviminde çakışma: ${it.title} (${clock(it.startEpochMin)}–${clock(it.endEpochMin)})")
            }
            if (overlaps != null) Warning("\"${overlaps.title}\" görevinin saatiyle çakışıyor.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val button = Modifier.weight(1f).heightIn(min = 68.dp)
                ChoiceButton(Status.YAPILDI.label, task.status == Status.YAPILDI, Yesil, {
                    if (task.status == Status.YAPILDI) onClear(task) else onChoose(task, Status.YAPILDI)
                }, button, painterResource(R.drawable.ic_bugun))
                ChoiceButton(Status.ERTELENDI.label, task.status == Status.ERTELENDI, Kirmizi, {
                    if (task.status == Status.ERTELENDI) onClear(task) else onPostpone(task)
                }, button, painterResource(R.drawable.ic_ertele))
                ChoiceButton(Status.PASS.label, task.status == Status.PASS, Kirmizi, {
                    if (task.status == Status.PASS) onClear(task) else onChoose(task, Status.PASS)
                }, button, painterResource(R.drawable.ic_pass))
            }
            if (task.status != Status.BEKLIYOR) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (task.status == Status.ERTELENDI && task.movedToDate != null) {
                            "Yeni saati: ${relativeDay(task.movedToDate!!, today) ?: task.movedToDate!!.short()} ${formatMin(task.movedToStart ?: 0)}"
                        } else "",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Yazi,
                    )
                    TextButton({ onClear(task) }, Modifier.heightIn(min = 48.dp)) {
                        Text("Geri al", style = MaterialTheme.typography.labelLarge, color = Camgobegi)
                    }
                }
            }
        }
        if (burst.value < 1f) CompletionBurst(burst.value, Modifier.matchParentSize())
    }
}

/** Görev tamamlanınca: büyüyüp sönen halka ve onay işareti. */
@Composable
private fun CompletionBurst(t: Float, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Yesil, radius = size.width * 0.6f * t, alpha = (1 - t) * 0.8f, style = Stroke(6.dp.toPx()))
            drawCircle(Yesil, radius = size.width * 0.6f * t, alpha = (1 - t) * 0.12f)
        }
        val pop = if (t < 0.35f) t / 0.35f * 1.15f else 1.15f - (t - 0.35f) * 0.2f
        Icon(
            Icons.Filled.Check, null, tint = Yesil,
            modifier = Modifier.size(96.dp).scale(pop).graphicsLayer { alpha = if (t < 0.6f) 1f else (1 - t) / 0.4f },
        )
    }
}

private fun clock(epochMin: Long): String =
    java.time.Instant.ofEpochSecond(epochMin * 60).atZone(com.mur47.gunlukprogramim.core.ISTANBUL)
        .toLocalTime().let { formatMin(it.toMin()) }
