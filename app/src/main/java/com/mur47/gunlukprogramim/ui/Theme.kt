package com.mur47.gunlukprogramim.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.DayLevel
import com.mur47.gunlukprogramim.core.Status

val Zemin = Color(0xFF07080D)
val Kart = Color(0xFF11131C)
val KartUst = Color(0xFF1B1E2B)
val Cizgi = Color(0xFF2B2F40)
val Yazi = Color(0xFFF1F3FA)
val YaziSoluk = Color(0xFFA9AFC3)
val Camgobegi = Color(0xFF00E5FF)
val Yesil = Color(0xFF39FF88)
val Kirmizi = Color(0xFFFF3B5C)
val Uyari = Color(0xFFFFD166)

val Category.tint: Color get() = Color(color)

val LocalCategories = staticCompositionLocalOf<List<Category>> { emptyList() }

@Composable
fun categoryOf(key: String): Category =
    LocalCategories.current.firstOrNull { it.key == key } ?: Category(key, "Diğer", 0xFFA9AFC3)

val Status.color: Color
    get() = when (this) {
        Status.BEKLIYOR -> YaziSoluk
        Status.YAPILDI -> Yesil
        Status.ERTELENDI, Status.PASS -> Kirmizi
    }

/** Null: renksiz, yalnızca ince çerçeve. */
val DayLevel.color: Color?
    get() = when (this) {
        DayLevel.BOS -> null
        DayLevel.KISMEN -> Color(0xFFA5F5C3)
        DayLevel.TAMAM -> Color(0xFF00A651)
        DayLevel.KIRMIZI -> Kirmizi
    }

private val colors = darkColorScheme(
    primary = Camgobegi, onPrimary = Zemin,
    primaryContainer = KartUst, onPrimaryContainer = Yazi,
    secondary = Camgobegi, onSecondary = Zemin,
    secondaryContainer = KartUst, onSecondaryContainer = Yazi,
    tertiary = Yesil, onTertiary = Zemin,
    tertiaryContainer = KartUst, onTertiaryContainer = Yazi,
    background = Zemin, onBackground = Yazi,
    surface = Zemin, onSurface = Yazi,
    surfaceVariant = KartUst, onSurfaceVariant = YaziSoluk,
    surfaceContainerLowest = Zemin, surfaceContainerLow = Kart, surfaceContainer = Kart,
    surfaceContainerHigh = Kart, surfaceContainerHighest = KartUst,
    inverseSurface = KartUst, inverseOnSurface = Yazi, inversePrimary = Camgobegi,
    outline = Cizgi, outlineVariant = Cizgi,
    error = Kirmizi, onError = Zemin,
)

private val base = TextStyle(color = Yazi, letterSpacing = 0.sp)
private val typography = Typography(
    headlineMedium = base.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleLarge = base.copy(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = base.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.copy(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 21.sp),
    labelLarge = base.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
