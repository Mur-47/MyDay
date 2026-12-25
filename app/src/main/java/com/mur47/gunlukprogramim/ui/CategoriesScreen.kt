package com.mur47.gunlukprogramim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mur47.gunlukprogramim.core.Category
import com.mur47.gunlukprogramim.core.PALETTE

@Composable
fun CategoriesScreen(
    onSave: (Category, (String?) -> Unit) -> Unit, onDelete: (String, (String?) -> Unit) -> Unit, onClose: () -> Unit,
) {
    val categories = LocalCategories.current.filter { !it.archived }
    var editing by remember { mutableStateOf<Category?>(null) }
    Surface(Modifier.fillMaxSize(), color = Zemin) {
        Column(Modifier.systemBarsPadding()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Kategoriler", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClose) { Icon(Icons.Filled.Close, "Kapat", tint = Yazi) }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                categories.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Kart)
                            .clickable(onClickLabel = "Düzenle") { editing = c }.heightIn(min = 60.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(Modifier.size(16.dp).background(c.tint, CircleShape))
                        Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Filled.Edit, null, Modifier.size(20.dp), tint = YaziSoluk)
                    }
                }
                SoftButton("Kategori ekle", {
                    val used = categories.map { it.color }
                    editing = Category("", "", PALETTE.firstOrNull { it !in used } ?: PALETTE[0])
                }, Modifier.fillMaxWidth(), color = Camgobegi)
            }
        }
    }
    editing?.let { CategoryDialog(it, onSave, onDelete) { editing = null } }
}

@Composable
private fun CategoryDialog(
    initial: Category, onSave: (Category, (String?) -> Unit) -> Unit, onDelete: (String, (String?) -> Unit) -> Unit, onClose: () -> Unit,
) {
    var category by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    fun done(problem: String?) { error = problem; if (problem == null) onClose() }
    AlertDialog(
        onDismissRequest = onClose, containerColor = Kart,
        title = { Text(if (initial.key.isEmpty()) "Yeni kategori" else "Kategoriyi düzenle", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    category.name, { category = category.copy(name = it.take(20)); error = null },
                    label = { Text("Adı") }, singleLine = true,
                )
                PALETTE.chunked(5).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { i, color ->
                            val selected = category.color == color
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color(color))
                                    .border(3.dp, if (selected) Yazi else Color.Transparent, CircleShape)
                                    .clickable { category = category.copy(color = color) }
                                    .semantics { contentDescription = "Renk ${r * 5 + i + 1}" + if (selected) ", seçili" else "" },
                                contentAlignment = Alignment.Center,
                            ) { if (selected) Icon(Icons.Filled.Check, null, tint = Zemin) }
                        }
                    }
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Kirmizi) }
            }
        },
        confirmButton = { TextButton({ onSave(category, ::done) }) { Text("Kaydet", color = Camgobegi) } },
        dismissButton = {
            Row {
                if (initial.key.isNotEmpty()) TextButton({ onDelete(initial.key, ::done) }) { Text("Sil", color = Kirmizi) }
                TextButton(onClose) { Text("Vazgeç", color = YaziSoluk) }
            }
        },
    )
}
