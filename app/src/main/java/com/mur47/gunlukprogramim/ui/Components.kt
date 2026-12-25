package com.mur47.gunlukprogramim.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mur47.gunlukprogramim.App
import com.mur47.gunlukprogramim.core.Completion
import com.mur47.gunlukprogramim.core.formatMin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM EEEE", App.TURKISH)
private val shortFormat = DateTimeFormatter.ofPattern("d MMM EEE", App.TURKISH)

private val yearFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", App.TURKISH)

fun LocalDate.dayAndYear(): String = format(yearFormat)
fun LocalDate.long(): String = format(dayFormat)
fun LocalDate.short(): String = format(shortFormat)

fun relativeDay(date: LocalDate, today: LocalDate): String? = when (date) {
    today -> "Bugün"
    today.plusDays(1) -> "Yarın"
    today.minusDays(1) -> "Dün"
    else -> null
}

/** Neon parlama. Yalnızca aktif görev, seçili düğme ve ilerleme halkasında kullanılır. */
fun Modifier.glow(color: Color, corner: Dp, radius: Dp = 14.dp, alpha: Float = 0.55f): Modifier = drawBehind {
    val paint = Paint().asFrameworkPaint().apply {
        isAntiAlias = true
        this.color = android.graphics.Color.argb(
            (alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(),
        )
        maskFilter = BlurMaskFilter(radius.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas {
        it.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner.toPx(), corner.toPx(), paint)
    }
}

@Composable
fun ProgressRing(completion: Completion, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(completion.fraction, tween(600), label = "halka")
    val color = if (completion.total > 0 && completion.done == completion.total) Yesil else Camgobegi
    Box(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = "Günün ilerlemesi yüzde ${completion.percent}"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(14.dp)) {
            val stroke = 12.dp.toPx()
            drawCircle(KartUst, style = Stroke(stroke), radius = (size.minDimension - stroke) / 2)
            if (progress > 0f) {
                val inset = stroke / 2
                val glow = Paint().apply { style = PaintingStyle.Stroke; strokeWidth = stroke; strokeCap = StrokeCap.Round }
                    .asFrameworkPaint().apply {
                        this.color = android.graphics.Color.argb(
                            150, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(),
                        )
                        maskFilter = BlurMaskFilter(11.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    }
                drawIntoCanvas {
                    it.nativeCanvas.drawArc(
                        inset, inset, size.width - inset, size.height - inset, -90f, progress * 360, false, glow,
                    )
                }
                drawArc(
                    color, -90f, progress * 360, false, Offset(inset, inset),
                    Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text("%${completion.percent}", style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, border: Color = Cizgi, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Kart)
            .border(1.dp, border, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = Button(
    onClick, modifier.heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(
        containerColor = Camgobegi, contentColor = Zemin, disabledContainerColor = KartUst, disabledContentColor = YaziSoluk,
    ),
) { Text(text, style = MaterialTheme.typography.titleMedium, color = if (enabled) Zemin else YaziSoluk, textAlign = TextAlign.Center) }

@Composable
fun SoftButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Painter? = null, color: Color = Yazi,
) = OutlinedButton(
    onClick, modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Cizgi),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = KartUst, contentColor = color),
) {
    if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
}

/** Tek seçimli düğme; seçiliyken dolu ve parlar. */
@Composable
fun ChoiceButton(
    text: String, selected: Boolean, color: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, icon: Painter? = null,
) {
    val content = if (selected) Zemin else Yazi
    Column(
        modifier
            .then(if (selected) Modifier.glow(color, 16.dp, radius = 9.dp) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) color else KartUst)
            .border(1.dp, if (selected) color else Cizgi, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = selected }
            .heightIn(min = 52.dp)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(22.dp), tint = if (selected) Zemin else color)
        // Büyük yazı ayarında ve dar ekranda kesilmek yerine küçülür.
        BasicText(
            text, style = MaterialTheme.typography.labelLarge.copy(color = content), maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp),
        )
    }
}

@Composable
fun Tag(text: String, color: Color) = Text(
    text, style = MaterialTheme.typography.labelMedium, color = color,
    modifier = Modifier.border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
)

@Composable
fun Warning(text: String) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Uyari.copy(alpha = 0.12f)).padding(10.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text("!", style = MaterialTheme.typography.titleMedium, color = Uyari)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Uyari)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, min: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    fun LocalDate.millis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.millis(),
        yearRange = min.year..min.year + 10,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= min.millis()
            override fun isSelectableYear(year: Int) = year >= min.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let {
                    onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
            }) { Text("Tamam", color = Camgobegi) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç", color = YaziSoluk) } },
        colors = DatePickerDefaults.colors(containerColor = Kart),
    ) { DatePicker(state, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = Kart)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initialMin: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialMin / 60 % 24, initialMin % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Kart,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) }
        },
        confirmButton = {
            TextButton({ onPick(state.hour * 60 + state.minute) }) { Text("Tamam", color = Camgobegi) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç", color = YaziSoluk) } },
    )
}

fun Int.asClock() = formatMin(this)
