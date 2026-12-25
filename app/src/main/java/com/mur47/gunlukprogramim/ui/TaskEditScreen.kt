package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.R
import com.mur47.gunlukprogramim.core.DAY_MIN
import com.mur47.gunlukprogramim.core.DEFAULT_REMIND_MIN
import com.mur47.gunlukprogramim.core.DayTask
import com.mur47.gunlukprogramim.core.NO_REMINDER
import com.mur47.gunlukprogramim.core.ProgramRules
import com.mur47.gunlukprogramim.core.Status
import com.mur47.gunlukprogramim.core.TemplateTask
import com.mur47.gunlukprogramim.core.formatRange
import com.mur47.gunlukprogramim.core.toMin
import java.time.LocalDate
import java.time.LocalDateTime

/** Haftalık ve tek seferlik görevlerin ortak formu. [category] boşsa ilk kategori kullanılır. */
data class TaskForm(
    val id: Long, val weekly: Boolean, val days: Set<Int>, val date: LocalDate, val category: String,
    val title: String, val startMin: Int, val endMin: Int, val reminderOnly: Boolean, val remindBefore: Int, val fixed: Boolean,
    /** Düzenlenen tek seferlik görevin, formda görünmeyen alanları korunsun diye. */
    val original: DayTask? = null,
) {
    val isNew get() = id == 0L
    val end get() = if (reminderOnly) startMin else endMin

    fun toTemplates() = days.sorted().map {
        TemplateTask(id, it, category, title, startMin, end, remindBefore, fixed && !reminderOnly)
    }

    fun toDayTask() = (original ?: DayTask(0, date, startMin, 0, category, title)).copy(
        date = date, startMin = startMin, durationMin = end - startMin, type = category, title = title,
        remindBefore = remindBefore, fixed = fixed && !reminderOnly,
    )

    companion object {
        fun newOneOff(date: LocalDate, now: LocalDateTime): TaskForm {
            val nextHour = if (date == now.toLocalDate()) (now.toLocalTime().toMin() / 60 + 1) * 60 else 9 * 60
            val start = nextHour.coerceAtMost(22 * 60)
            return TaskForm(0, false, setOf(date.dayOfWeek.value), date, "", "", start, start + 60, false, DEFAULT_REMIND_MIN, false)
        }

        fun newWeekly(day: Int, date: LocalDate) =
            TaskForm(0, true, setOf(day), date, "", "", 9 * 60, 10 * 60, false, DEFAULT_REMIND_MIN, false)

        fun of(t: TemplateTask, date: LocalDate) = TaskForm(
            t.id, true, setOf(t.dayOfWeek), date, t.type, t.title, t.startMin, t.endMin,
            t.endMin == t.startMin, t.remindBefore, t.fixed,
        )

        fun of(t: DayTask) = TaskForm(
            t.id, false, setOf(t.date.dayOfWeek.value), t.date, t.type, t.title, t.startMin, t.endMin,
            t.isReminder, t.remindBefore, t.fixed, t,
        )
    }
}

private val REMINDERS = listOf(
    NO_REMINDER to "Yok", 0 to "Tam saatinde", 5 to "5 dk", 10 to "10 dk", 15 to "15 dk", 30 to "30 dk", 60 to "1 saat", 1440 to "1 gün",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditScreen(
    initial: TaskForm, today: LocalDate, program: List<TemplateTask>, tasks: List<DayTask>,
    onSave: (TaskForm, (String?) -> Unit) -> Unit, onDelete: () -> Unit, onCategories: () -> Unit, onClose: () -> Unit,
) {
    var edited by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val categories = LocalCategories.current.filter { !it.archived || it.key == initial.category }
    val form = if (categories.any { it.key == edited.category }) edited else edited.copy(category = categories.firstOrNull()?.key.orEmpty())
    fun change(new: TaskForm) { edited = new; error = null }
    val overlap = overlapOf(form, program, tasks)

    Surface(Modifier.fillMaxSize(), color = Zemin) {
        Column(Modifier.systemBarsPadding().imePadding()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (form.isNew) "Görev ekle" else "Görevi düzenle", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClose) { Icon(Icons.Filled.Close, "Kapat", tint = Yazi) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    form.title, { change(form.copy(title = it.take(60))) }, Modifier.fillMaxWidth(),
                    label = { Text("Görev adı") }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChoiceButton("Süreli görev", !form.reminderOnly, Camgobegi, {
                        change(form.copy(reminderOnly = false, remindBefore = if (form.isNew && form.reminderOnly) DEFAULT_REMIND_MIN else form.remindBefore, endMin = if (form.endMin > form.startMin) form.endMin else (form.startMin + 60).coerceAtMost(DAY_MIN)))
                    }, Modifier.weight(1f))
                    ChoiceButton("Hatırlatıcı", form.reminderOnly, Camgobegi, {
                        change(form.copy(reminderOnly = true, remindBefore = if (form.isNew) NO_REMINDER else form.remindBefore))
                    }, Modifier.weight(1f))
                }

                if (form.isNew) {
                    Label("Tekrar")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChoiceButton("Bir kez", !form.weekly, Camgobegi, { change(form.copy(weekly = false)) }, Modifier.weight(1f))
                        ChoiceButton("Her hafta", form.weekly, Camgobegi, { change(form.copy(weekly = true)) }, Modifier.weight(1f))
                    }
                }
                if (form.weekly) {
                    Label(if (form.isNew) "Günler (birden fazla seçebilirsin)" else "Gün")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DAY_NAMES.forEachIndexed { i, name ->
                            val day = i + 1
                            ChoiceButton(name, day in form.days, Camgobegi, {
                                val days = if (!form.isNew) setOf(day) else if (day in form.days) form.days - day else form.days + day
                                if (days.isNotEmpty()) change(form.copy(days = days))
                            }, Modifier.widthIn(min = 88.dp))
                        }
                    }
                } else {
                    SoftButton(
                        relativeDay(form.date, today)?.let { "$it · ${form.date.long()}" } ?: form.date.long(),
                        { picking = "date" }, Modifier.fillMaxWidth(), painterResource(R.drawable.ic_program),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoftButton(if (form.reminderOnly) "Saat ${form.startMin.asClock()}" else "Başlangıç ${form.startMin.asClock()}", { picking = "start" }, Modifier.weight(1f))
                    if (!form.reminderOnly) SoftButton("Bitiş ${form.endMin.asClock()}", { picking = "end" }, Modifier.weight(1f))
                }

                Label("Kategori")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    categories.forEach { c ->
                        ChoiceButton(c.name, c.key == form.category, c.tint, { change(form.copy(category = c.key)) }, Modifier.widthIn(min = 88.dp))
                    }
                    SoftButton("Düzenle", onCategories, color = Camgobegi)
                }

                Label("Önceden hatırlat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    REMINDERS.filter { !(form.reminderOnly && it.first == 0) }.forEach { (min, label) ->
                        ChoiceButton(label, form.remindBefore == min, Camgobegi, { change(form.copy(remindBefore = min)) }, Modifier.widthIn(min = 72.dp))
                    }
                }
                Text(
                    if (form.reminderOnly) "Saati gelince zaten bildirim gelir." else "Görev bitince ayrıca \"Yaptın mı?\" diye sorulur.",
                    style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                )

                if (!form.reminderOnly) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Label("Saati sabit")
                            Text(
                                "Mesai, ders gibi. Başka bir görevi erteleyince bunun saati kaymaz.",
                                style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                            )
                        }
                        Switch(
                            form.fixed, { change(form.copy(fixed = it)) }, Modifier.semantics { contentDescription = "Saati sabit" },
                            colors = SwitchDefaults.colors(checkedTrackColor = Camgobegi, checkedThumbColor = Zemin, uncheckedTrackColor = KartUst),
                        )
                    }
                }
                if (overlap != null) Warning("$overlap ile aynı saate denk geliyor. Yine de kaydedebilirsin.")
                if (!form.isNew) {
                    SoftButton(if (form.weekly) "Programdan sil" else "Görevi sil", { confirmDelete = true }, Modifier.fillMaxWidth(), color = Kirmizi)
                }
            }
            HorizontalDivider(color = Cizgi)
            error?.let { Text(it, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Kirmizi) }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SoftButton("Vazgeç", onClose, Modifier.weight(1f))
                BigButton("Kaydet", {
                    val problem = ProgramRules.validate(form.title, form.startMin, form.end)
                    if (problem != null) error = problem else onSave(form) { error = it; if (it == null) onClose() }
                }, Modifier.weight(1.6f))
            }
        }
    }
    when (picking) {
        "date" -> DateDialog(maxOf(form.date, today), today, { picking = null }) { change(form.copy(date = it)); picking = null }
        // Başlangıç değişince süre korunur.
        "start" -> TimeDialog(if (form.reminderOnly) "Saat" else "Başlangıç saati", form.startMin, { picking = null }) {
            change(form.copy(startMin = it, endMin = (it + form.endMin - form.startMin).coerceAtMost(DAY_MIN))); picking = null
        }
        // 00:00 bitişi gece yarısıdır.
        "end" -> TimeDialog("Bitiş saati", form.endMin % DAY_MIN, { picking = null }) {
            change(form.copy(endMin = if (it == 0) DAY_MIN else it)); picking = null
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Kart,
            title = { Text(if (form.weekly) "Programdan silinsin mi?" else "Görev silinsin mi?", style = MaterialTheme.typography.titleMedium) },
            text = if (form.weekly) { { Text("Geçmiş kayıtların silinmez.", style = MaterialTheme.typography.bodyMedium) } } else null,
            confirmButton = { TextButton({ onDelete(); onClose() }) { Text("Sil", color = Kirmizi) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Vazgeç", color = YaziSoluk) } },
        )
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge)

/** Aynı saate denk gelen ilk süreli görev: "Ad (09:00–10:00)". */
private fun overlapOf(form: TaskForm, program: List<TemplateTask>, tasks: List<DayTask>): String? {
    if (form.reminderOnly || form.endMin <= form.startMin) return null
    return if (form.weekly) {
        program.firstOrNull {
            it.id != form.id && it.dayOfWeek in form.days && it.endMin > it.startMin && form.startMin < it.endMin && form.endMin > it.startMin
        }?.let { "\"${it.title}\" (${formatRange(it.startMin, it.endMin - it.startMin)})" }
    } else {
        tasks.firstOrNull {
            it.id != form.id && it.date == form.date && it.status == Status.BEKLIYOR && !it.isReminder &&
                form.startMin < it.endMin && form.endMin > it.startMin
        }?.let { "\"${it.title}\" (${formatRange(it.startMin, it.durationMin)})" }
    }
}
