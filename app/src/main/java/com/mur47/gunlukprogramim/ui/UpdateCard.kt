package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mur47.gunlukprogramim.update.UpdateState

/** Yalnızca yeni sürüm varken görünür. */
@Composable
fun UpdateCard(state: UpdateState, onUpdate: () -> Unit) {
    when (state) {
        UpdateState.None -> Unit
        is UpdateState.Available -> Panel(border = Camgobegi) {
            Text("MyDay ${state.info.surum} hazır", style = MaterialTheme.typography.titleMedium)
            state.info.yenilikler.take(4).forEach {
                Text("• $it", style = MaterialTheme.typography.bodyMedium, color = YaziSoluk)
            }
            Text(
                "Görevlerin ve geçmişin korunur. Kurulum bitince uygulama kapanır, yeniden açman yeterli.",
                style = MaterialTheme.typography.bodyMedium, color = YaziSoluk,
            )
            state.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Kirmizi) }
            BigButton("Güncelle", onUpdate, Modifier.fillMaxWidth())
        }
        is UpdateState.Downloading -> Panel(border = Camgobegi) {
            Text("İndiriliyor… %${state.percent}", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator({ state.percent / 100f }, Modifier.fillMaxWidth(), color = Camgobegi, trackColor = KartUst)
        }
        is UpdateState.Installing -> Panel(border = Camgobegi) {
            Text("Kuruluyor…", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Camgobegi, trackColor = KartUst)
        }
    }
}
