package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.formatDuration
import com.mur47.gunlukprogramim.core.formatRange

val DAY_NAMES = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

@Composable
fun ProgramScreen(program: List<TemplateTask>, todayDow: Int, onEdit: (TemplateTask) -> Unit, onAdd: (Int) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Her hafta tekrarlanan görevlerin. Ertelemeler bu programı değiştirmez.",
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
                TextButton({ onAdd(day) }, Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Add, null, tint = Camgobegi)
                    Text(" Görev ekle", style = MaterialTheme.typography.labelLarge, color = Camgobegi)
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
    Box(Modifier.size(12.dp).background(categoryOf(task.type).tint, CircleShape))
    Column(Modifier.weight(1f)) {
        Text(task.title, style = MaterialTheme.typography.bodyLarge)
        val duration = task.endMin - task.startMin
        Text(
            formatRange(task.startMin, duration) + (if (duration == 0) " · Hatırlatıcı" else " · ${formatDuration(duration)}") +
                if (task.fixed) " · Sabit" else "",
            style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
        )
    }
    Icon(Icons.Filled.Edit, null, Modifier.size(20.dp), tint = YaziSoluk)
}
