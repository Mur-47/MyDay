package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.R
import com.mur47.gunlukprogramim.core.Move
import com.mur47.gunlukprogramim.core.MoveKind
import com.mur47.gunlukprogramim.core.PlanResult
import com.mur47.gunlukprogramim.core.formatDuration
import com.mur47.gunlukprogramim.core.formatRange
import com.mur47.gunlukprogramim.data.CalendarEvent
import java.time.LocalDate

/** Tam ekran erteleme: yeni tarih/saat, gün sonunu aşanlar için ek sorular ve onay öncesi önizleme. */
@Composable
fun PostponeScreen(
    state: PostponeState, today: LocalDate, dayEnd: Int,
    onEdit: (Int, LocalDate?, Int?) -> Unit, onConfirm: () -> Unit, onClose: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = Zemin) {
        Column(Modifier.systemBarsPadding()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Görevi ertele", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClose) { Icon(Icons.Filled.Close, "Kapat", tint = Yazi) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.drafts.forEachIndexed { i, draft ->
                    val error = (state.result as? PlanResult.Invalid)?.takeIf { it.requestIndex == i }?.reason
                    DraftCard(draft, today, overflow = i > 0, dayEnd = dayEnd, error = error) { d, s -> onEdit(i, d, s) }
                }
                val moves = state.result?.moves.orEmpty()
                if (moves.isNotEmpty()) Preview(moves, state.conflicts, today)
            }
            HorizontalDivider(color = Cizgi)
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SoftButton("Vazgeç", onClose, Modifier.weight(1f))
                BigButton("Onayla", onConfirm, Modifier.weight(1.6f), enabled = state.result is PlanResult.Ready)
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: Draft, today: LocalDate, overflow: Boolean, dayEnd: Int, error: String?, onEdit: (LocalDate?, Int?) -> Unit,
) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val task = draft.task
    Panel(border = if (overflow) Kirmizi else Cizgi) {
        if (overflow) {
            Text("Bu görev gün sonunu (${dayEnd.asClock()}) aşıyor", style = MaterialTheme.typography.titleMedium, color = Kirmizi)
        }
        Text(task.title, style = MaterialTheme.typography.titleMedium)
        Text(
            "Şu an: ${relativeDay(task.date, today) ?: task.date.short()} ${formatRange(task.startMin, task.durationMin)}" +
                (if (task.isReminder) "" else " · ${formatDuration(task.durationMin)}"),
            style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
        )
        Text("Yeni tarih ve saat", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton(
                draft.date?.let { relativeDay(it, today) ?: it.short() } ?: "Tarih seç", { pickDate = true },
                Modifier.weight(1.3f), painterResource(R.drawable.ic_program),
            )
            SoftButton(
                draft.startMin?.asClock() ?: "Saat seç", { pickTime = true },
                Modifier.weight(1f), painterResource(R.drawable.ic_ertele),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (draft.date != null && draft.startMin != null) {
                SoftButton("+30 dk", { onEdit(draft.date, draft.startMin + 30) }, Modifier.weight(1f), color = Camgobegi)
            }
            SoftButton("Yarın aynı saat", { onEdit(today.plusDays(1), task.startMin) }, Modifier.weight(1.8f), color = Camgobegi)
        }
        if (error != null) Text(error, style = MaterialTheme.typography.bodyMedium, color = Kirmizi)
    }
    if (pickDate) {
        DateDialog(draft.date ?: today.plusDays(1), today, { pickDate = false }) { pickDate = false; onEdit(it, draft.startMin) }
    }
    if (pickTime) {
        TimeDialog("Yeni başlangıç saati", draft.startMin ?: task.startMin, { pickTime = false }) {
            pickTime = false; onEdit(draft.date, it)
        }
    }
}

@Composable
private fun Preview(moves: List<Move>, conflicts: Map<Long, List<CalendarEvent>>, today: LocalDate) {
    Panel {
        Text("Onaylarsan değişecekler", style = MaterialTheme.typography.titleMedium)
        moves.forEachIndexed { i, move ->
            if (i > 0) HorizontalDivider(color = Cizgi)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    move.task.title + if (move.kind == MoveKind.KAYDI) " (kayıyor)" else "",
                    style = MaterialTheme.typography.labelLarge, color = categoryOf(move.task.type).tint,
                )
                TimeLine("Eski", move.task.date, move.task.startMin, move.task.durationMin, today, false)
                TimeLine("Yeni", move.newDate, move.newStart, move.task.durationMin, today, true)
                conflicts[move.task.id]?.forEach { Warning("Takviminde çakışma: ${it.title}") }
            }
        }
    }
}

@Composable
private fun TimeLine(label: String, date: LocalDate, start: Int, duration: Int, today: LocalDate, strong: Boolean) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.25f), style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
        Text(
            "${relativeDay(date, today) ?: date.short()} ${formatRange(start, duration)}", Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge, color = if (strong) Yazi else YaziSoluk,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
