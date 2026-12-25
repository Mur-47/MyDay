package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.core.MAX_TASKS_PER_DAY
import com.mur47.gunlukprogramim.core.TaskType
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.formatDuration
import com.mur47.gunlukprogramim.core.formatRange

val DAY_NAMES = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

@Composable
fun ProgramScreen(program: List<TemplateTask>, todayDow: Int, onEdit: (TemplateTask) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Her hafta tekrarlar. Günde en fazla $MAX_TASKS_PER_DAY görev. Ertelemeler bu programı değiştirmez.",
                style = MaterialTheme.typography.bodyMedium, color = YaziSoluk, modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items((1..7).toList()) { day ->
            val tasks = program.filter { it.dayOfWeek == day }.sortedBy { it.startMin }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(DAY_NAMES[day - 1], style = MaterialTheme.typography.titleMedium)
                    if (day == todayDow) {
                        Text("  Bugün", style = MaterialTheme.typography.labelMedium, color = Camgobegi)
                    }
                }
                tasks.forEach { ProgramRow(it) { onEdit(it) } }
                if (tasks.size < MAX_TASKS_PER_DAY) {
                    TextButton(
                        {
                            val start = tasks.lastOrNull()?.let { (it.endMin + 10).coerceAtMost(21 * 60) } ?: (18 * 60)
                            onEdit(TemplateTask(0, day, TaskType.DGS, "", start, start + 60))
                        },
                        Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Filled.Add, null, tint = Camgobegi)
                        Text(" Görev ekle", style = MaterialTheme.typography.labelLarge, color = Camgobegi)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramRow(task: TemplateTask, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KartUst)
        .clickable(onClickLabel = "Düzenle", onClick = onClick).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(12.dp).background(task.type.color, CircleShape))
    Column(Modifier.weight(1f)) {
        Text(task.title, style = MaterialTheme.typography.bodyLarge)
        val duration = task.endMin - task.startMin
        Text(
            "${formatRange(task.startMin, duration)} · ${formatDuration(duration)}",
            style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
        )
    }
    Icon(Icons.Filled.Edit, null, Modifier.size(20.dp), tint = YaziSoluk)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgramEditScreen(
    initial: TemplateTask, onSave: (TemplateTask, (String?) -> Unit) -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
) {
    var task by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Zemin) {
        Column(Modifier.systemBarsPadding().imePadding()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (initial.id == 0L) "Görev ekle" else "Görevi düzenle", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClose) { Icon(Icons.Filled.Close, "Kapat", tint = Yazi) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Tür", style = MaterialTheme.typography.labelLarge)
                TaskType.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { type ->
                            ChoiceButton(type.label, task.type == type, type.color, { task = task.copy(type = type) }, Modifier.weight(1f))
                        }
                    }
                }
                OutlinedTextField(
                    task.title, { task = task.copy(title = it.take(60)) }, Modifier.fillMaxWidth(),
                    label = { Text("Görev adı") }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(14.dp),
                )
                Text("Gün", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DAY_NAMES.forEachIndexed { i, name ->
                        ChoiceButton(name, task.dayOfWeek == i + 1, Camgobegi, { task = task.copy(dayOfWeek = i + 1) }, Modifier.widthIn(min = 88.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoftButton("Başlangıç ${task.startMin.asClock()}", { picking = "start" }, Modifier.weight(1f))
                    SoftButton("Bitiş ${task.endMin.asClock()}", { picking = "end" }, Modifier.weight(1f))
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Kirmizi) }
                if (initial.id != 0L) SoftButton("Programdan sil", { confirmDelete = true }, Modifier.fillMaxWidth(), color = Kirmizi)
            }
            HorizontalDivider(color = Cizgi)
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SoftButton("Vazgeç", onClose, Modifier.weight(1f))
                BigButton("Kaydet", { onSave(task) { error = it; if (it == null) onClose() } }, Modifier.weight(1.6f))
            }
        }
    }
    when (picking) {
        // Başlangıç değişince süre korunur.
        "start" -> TimeDialog("Başlangıç saati", task.startMin, { picking = null }) {
            task = task.copy(startMin = it, endMin = it + task.endMin - task.startMin); picking = null
        }
        "end" -> TimeDialog("Bitiş saati", task.endMin, { picking = null }) { task = task.copy(endMin = it); picking = null }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Kart,
            title = { Text("Programdan silinsin mi?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Geçmiş kayıtların silinmez.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton({ onDelete(); onClose() }) { Text("Sil", color = Kirmizi) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Vazgeç", color = YaziSoluk) } },
        )
    }
}
