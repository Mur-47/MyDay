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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.BuildConfig

class PermissionActions(val notifications: () -> Unit, val exactAlarms: () -> Unit, val calendar: () -> Unit)

@Composable
fun SettingsScreen(
    permissions: Permissions, actions: PermissionActions, onBackup: () -> Unit, onRestore: () -> Unit, onClose: () -> Unit,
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
                PermissionRow("Bildirimler", "Görevden 5 dakika önce ve görev bitince haber verir.", permissions.notifications, actions.notifications)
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
                    Text("Günlük Programım ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                    Text("Geliştiren: Murat (Mur-47)", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                    Text("Çevrimdışı çalışır, verilerin telefonunda kalır.", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
                }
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
