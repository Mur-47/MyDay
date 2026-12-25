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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.BuildConfig
import com.mur47.gunlukprogramim.R
import com.mur47.gunlukprogramim.core.AppSettings
import com.mur47.gunlukprogramim.core.Countdown
import com.mur47.gunlukprogramim.core.DAY_MIN
import com.mur47.gunlukprogramim.update.UpdateState
import java.time.LocalDate

class PermissionActions(val notifications: () -> Unit, val exactAlarms: () -> Unit, val calendar: () -> Unit, val update: () -> Unit)

@Composable
fun SettingsScreen(
    permissions: Permissions, actions: PermissionActions, settings: AppSettings, today: LocalDate, onCountdown: (Countdown?) -> Unit,
    onDayEnd: (Int) -> Unit, onCategories: () -> Unit, update: UpdateState, onCheckUpdate: () -> Unit, onBackup: () -> Unit, onRestore: () -> Unit, onClose: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = Zemin) {
        Column(Modifier.systemBarsPadding()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ayarlar", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClose) { Icon(Icons.Filled.Close, "Kapat", tint = Yazi) }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Panel {
                    Text("Kategoriler", style = MaterialTheme.typography.titleMedium)
                    Text("Görevlerini ayırdığın başlıklar ve renkleri.", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                    SoftButton("Kategorileri düzenle", onCategories, Modifier.fillMaxWidth())
                }
                CountdownPanel(settings.countdown, today, onCountdown)
                DayEndPanel(settings.dayEndMin, onDayEnd)
                PermissionRow("Bildirimler", "Görevden önce ve görev bitince haber verir.", permissions.notifications, actions.notifications)
                PermissionRow("Tam zamanlı alarm", "Kapalıysa bildirimler bir saate kadar gecikebilir.", permissions.exactAlarms, actions.exactAlarms)
                PermissionRow(
                    "Takvim uyarısı (isteğe bağlı)",
                    "Görev saatinle çakışan etkinlik varsa uyarır. Takvimin yalnızca okunur, asla değiştirilmez.",
                    permissions.calendar, actions.calendar,
                )
                Panel {
                    Text("Yedek", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Programın ve tüm geçmişin tek bir JSON dosyasına kaydedilir.",
                        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                    )
                    SoftButton("Yedekle", onBackup, Modifier.fillMaxWidth())
                    SoftButton("Yedekten geri yükle", onRestore, Modifier.fillMaxWidth())
                }
                Panel {
                    Text("MyDay ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                    Text("Geliştiren: Mur-47", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                    Text(
                        "Çevrimdışı çalışır, verilerin telefonunda kalır. İnternet yalnızca güncelleme için kullanılır.",
                        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
                    )
                    if (update == UpdateState.None) SoftButton("Güncellemeleri denetle", onCheckUpdate, Modifier.fillMaxWidth())
                }
                UpdateCard(update, actions.update)
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, text: String, granted: Boolean, onRequest: () -> Unit) = Panel {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
    if (granted) Text("Açık", style = MaterialTheme.typography.labelLarge, color = Yesil)
    else SoftButton("İzin ver", onRequest, Modifier.fillMaxWidth(), color = Camgobegi)
}

/** Bir sınav, tatil ya da teslim tarihine kalan gün. */
@Composable
private fun CountdownPanel(countdown: Countdown?, today: LocalDate, onChange: (Countdown?) -> Unit) = Panel {
    var editing by remember { mutableStateOf(false) }
    Text("Sayaç", style = MaterialTheme.typography.titleMedium)
    Text(
        countdown?.let { "${it.name} · ${it.date.dayAndYear()}" }
            ?: "Sınav, tatil gibi önemli bir tarihe kaç gün kaldığını Bugün ekranında gösterir.",
        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(if (countdown == null) "Sayaç ekle" else "Değiştir", { editing = true }, Modifier.weight(1f))
        if (countdown != null) SoftButton("Kaldır", { onChange(null) }, Modifier.weight(1f), color = Kirmizi)
    }
    if (editing) {
        var name by remember { mutableStateOf(countdown?.name.orEmpty()) }
        var date by remember { mutableStateOf(countdown?.date ?: today.plusMonths(1)) }
        var picking by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editing = false }, containerColor = Kart,
            title = { Text("Sayaç", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it.take(24) }, label = { Text("Adı") }, singleLine = true)
                    SoftButton(date.dayAndYear(), { picking = true }, Modifier.fillMaxWidth(), painterResource(R.drawable.ic_program))
                }
            },
            confirmButton = {
                TextButton({ onChange(Countdown(name, date)); editing = false }, enabled = name.isNotBlank()) {
                    Text("Kaydet", color = if (name.isNotBlank()) Camgobegi else YaziSoluk)
                }
            },
            dismissButton = { TextButton({ editing = false }) { Text("Vazgeç", color = YaziSoluk) } },
        )
        if (picking) DateDialog(maxOf(date, today), today, { picking = false }) { date = it; picking = false }
    }
}

@Composable
private fun DayEndPanel(dayEnd: Int, onChange: (Int) -> Unit) = Panel {
    var picking by remember { mutableStateOf(false) }
    Text("Gün sonu", style = MaterialTheme.typography.titleMedium)
    Text(
        "Erteleme yüzünden kayan bir görev bu saati aşarsa sana yeni tarih ve saat sorulur.",
        style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
    )
    SoftButton(dayEnd.asClock(), { picking = true }, Modifier.fillMaxWidth())
    if (picking) {
        TimeDialog("Gün sonu", dayEnd % DAY_MIN, { picking = false }) { onChange(if (it == 0) DAY_MIN else it); picking = false }
    }
}

/** Bugün ekranında eksik izni tek tek, nedeniyle birlikte isteyen kart. */
@Composable
fun PermissionCard(title: String, text: String, onAllow: () -> Unit, onDismiss: () -> Unit) = Panel {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton("Şimdi değil", onDismiss, Modifier.weight(1f))
        SoftButton("İzin ver", onAllow, Modifier.weight(1f), color = Camgobegi)
    }
}
