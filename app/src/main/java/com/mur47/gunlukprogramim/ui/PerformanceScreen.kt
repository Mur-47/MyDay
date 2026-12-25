package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.App
import com.mur47.gunlukprogramim.core.Completion
import com.mur47.gunlukprogramim.core.DayLevel
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.Stats
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.formatDuration
import com.mur47.gunlukprogramim.core.formatMin
import com.mur47.gunlukprogramim.core.formatRange
import java.time.LocalDate
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceScreen(tasks: List<DayTask>, today: LocalDate, initialDay: LocalDate? = null) {
    var openDay by remember { mutableStateOf(initialDay) }
    var period by rememberSaveable { mutableIntStateOf(0) }
    val byDay = remember(tasks) { tasks.groupBy { it.date } }
    val (weekFrom, weekTo) = Stats.week(today)
    val (monthFrom, monthTo) = Stats.month(today)
    val week = remember(tasks, today) { Stats.period(tasks, weekFrom, weekTo, today) }
    val month = remember(tasks, today) { Stats.period(tasks, monthFrom, monthTo, today) }
    val year = remember(tasks, today) { Stats.period(tasks, today.minusMonths(12), today, today) }
    val streak = remember(tasks, today) { Stats.streak(tasks, today) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Panel {
            Text("Son 12 ay", style = MaterialTheme.typography.titleMedium)
            Heatmap(byDay, today) { openDay = it }
            Legend()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PercentTile("Bu hafta", week.completion, Modifier.weight(1f))
            PercentTile("Bu ay", month.completion, Modifier.weight(1f))
        }
        Panel {
            Text("Seri", style = MaterialTheme.typography.titleMedium)
            Row {
                Figure("${streak.current} gün", "Şu anki seri", Modifier.weight(1f))
                Figure("${streak.longest} gün", "En uzun seri", Modifier.weight(1f))
            }
            Text(
                "Tüm görevlerin yapıldığı günler sayılır. Görevsiz günler seriyi bozmaz.",
                style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Hafta", "Ay", "12 ay").forEachIndexed { i, label ->
                ChoiceButton(label, period == i, Camgobegi, { period = i }, Modifier.weight(1f))
            }
        }
        val selected = listOf(week, month, year)[period]
        Panel {
            Text("Ertelenen ve pass geçilen", style = MaterialTheme.typography.titleMedium)
            Row {
                Figure("${selected.postponed}", "Erteleme", Modifier.weight(1f))
                Figure("${selected.passed}", "Pass", Modifier.weight(1f))
            }
        }
        Panel {
            Text("Kategoriye göre süre", style = MaterialTheme.typography.titleMedium)
            val max = (selected.minutesByType.values.maxOrNull() ?: 0).coerceAtLeast(1)
            LocalCategories.current.filter { !it.archived || it.key in selected.minutesByType }.forEach { type ->
                val minutes = selected.minutesByType[type.key] ?: 0
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(type.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(if (minutes == 0) "–" else formatDuration(minutes), style = MaterialTheme.typography.titleMedium)
                    }
                    Bar(minutes.toFloat() / max, type.tint)
                }
            }
            Text("Yalnızca Yapıldı seçilen görevler.", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
        }
    }
    openDay?.let { day ->
        ModalBottomSheet({ openDay = null }, containerColor = Kart) { DayDetail(day, byDay[day].orEmpty(), today) }
    }
}

private val CELL = 24.dp
private val GAP = 4.dp

@Composable
private fun Heatmap(byDay: Map<LocalDate, List<DayTask>>, today: LocalDate, onOpen: (LocalDate) -> Unit) {
    val weeks = remember(today) { Stats.heatmapWeeks(today) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = weeks.lastIndex)
    Row {
        Column(Modifier.padding(top = 22.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
            listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEach {
                Box(Modifier.height(CELL), contentAlignment = Alignment.CenterStart) {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = YaziSoluk)
                }
            }
        }
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(GAP), contentPadding = PaddingValues(end = 2.dp)) {
            itemsIndexed(weeks, key = { _, w -> w[0]!!.toEpochDay() }) { index, week ->
                Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    val monday = week[0]!!
                    val newMonth = index == 0 || weeks[index - 1][0]!!.month != monday.month
                    Box(Modifier.width(CELL).height(18.dp)) {
                        if (newMonth) {
                            Text(
                                monday.month.getDisplayName(TextStyle.SHORT, App.TURKISH),
                                style = MaterialTheme.typography.labelMedium, color = YaziSoluk,
                                softWrap = false, overflow = TextOverflow.Visible,
                            )
                        }
                    }
                    week.forEach { day -> if (day != null) Cell(day, Stats.level(byDay[day].orEmpty()), day == today, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun Cell(day: LocalDate, level: DayLevel, isToday: Boolean, onOpen: (LocalDate) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(CELL).clip(shape).background(level.color ?: Color.Transparent)
            .border(if (isToday) 2.dp else 1.dp, if (isToday) Yazi else level.color ?: Cizgi, shape)
            .clickable { onOpen(day) }
            .semantics { contentDescription = "${day.long()}: ${level.label}" },
    )
}

@Composable
private fun Legend() = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(
        DayLevel.TAMAM to "Hepsi yapıldı", DayLevel.KISMEN to "Bir kısmı yapıldı",
        DayLevel.BOS to "Hiçbiri yapılmadı", DayLevel.KIRMIZI to "Ertelenen veya pass var",
    ).chunked(2).forEach { row ->
        Row {
            row.forEach { (level, text) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shape = RoundedCornerShape(4.dp)
                    Box(Modifier.size(14.dp).background(level.color ?: Color.Transparent, shape).border(1.dp, level.color ?: YaziSoluk, shape))
                    Text(text, style = MaterialTheme.typography.labelMedium, color = YaziSoluk)
                }
            }
        }
    }
}

@Composable
private fun PercentTile(label: String, completion: Completion, modifier: Modifier) = Panel(modifier) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = YaziSoluk)
    Text(if (completion.total == 0) "–" else "%${completion.percent}", style = MaterialTheme.typography.headlineMedium)
    Bar(completion.fraction, Yesil)
    Text("${completion.done}/${completion.total} görev", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
}

@Composable
private fun Bar(fraction: Float, color: Color) = Box(
    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(KartUst),
) { Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(color, RoundedCornerShape(4.dp))) }

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) = Column(modifier) {
    Text(value, style = MaterialTheme.typography.headlineMedium)
    Text(label, style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
}

@Composable
fun DayDetail(day: LocalDate, tasks: List<DayTask>, today: LocalDate) = Column(
    Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
) {
    Column {
        Text(day.long(), style = MaterialTheme.typography.titleLarge)
        Text(
            if (tasks.isEmpty()) "Bu güne ait görev kaydı yok." else Stats.level(tasks).label,
            style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
        )
    }
    tasks.forEach { task ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.padding(top = 7.dp).size(10.dp).background(categoryOf(task.type).tint, RoundedCornerShape(5.dp)))
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.bodyLarge)
                Text(formatRange(task.startMin, task.durationMin), style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                if (task.status == Status.ERTELENDI && task.movedToDate != null) {
                    Text(
                        "Yeni saati: ${relativeDay(task.movedToDate!!, today) ?: task.movedToDate!!.short()} ${formatMin(task.movedToStart ?: 0)}",
                        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                    )
                }
            }
            Tag(if (task.status == Status.BEKLIYOR && day < today) "Yapılmadı" else task.status.label, task.status.color)
        }
    }
}
