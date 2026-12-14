package com.padros.miragelens.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.ui.theme.SurfaceDark
import com.padros.miragelens.ui.theme.TextSecondary

data class WatcherSettings(
    val confidenceThreshold: Float = 0.25f,
    val threads: Int = 6,
    val includeText: Boolean = true,
    val includeRelations: Boolean = true,
    val language: String = "", // "" = auto, "en", "tr"
    val keywords: String = ""
)

@Composable
fun SettingsDialog(
    settings: WatcherSettings,
    onUpdate: (WatcherSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Text(
                text = "Padros' Watcher Ayarları",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        text = "Güven Eşiği: %${(settings.confidenceThreshold * 100).toInt()}",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.confidenceThreshold,
                        onValueChange = { onUpdate(settings.confidenceThreshold.let { _ -> settings.copy(confidenceThreshold = it) }) },
                        valueRange = 0.10f..0.85f
                    )
                }

                Column {
                    Text("S25 Thread Profili", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4 to "4T Serin", 6 to "6T Hızlı", 8 to "8T Maks").forEach { (t, label) ->
                            FilterChip(
                                selected = settings.threads == t,
                                onClick = { onUpdate(settings.copy(threads = t)) },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Column {
                    Text("Çıktı Dili", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "Oto", "en" to "EN", "tr" to "TR").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.language == code,
                                onClick = { onUpdate(settings.copy(language = code)) },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("OCR (Metin Okuma)", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = settings.includeText,
                        onCheckedChange = { onUpdate(settings.copy(includeText = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Uzamsal İlişkiler", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = settings.includeRelations,
                        onCheckedChange = { onUpdate(settings.copy(includeRelations = it)) }
                    )
                }

                OutlinedTextField(
                    value = settings.keywords,
                    onValueChange = { onUpdate(settings.copy(keywords = it)) },
                    label = { Text("İpucu Kelimeler (opsiyonel)", fontSize = 12.sp) },
                    placeholder = { Text("örn: coin, pottery, mug, laptop", color = TextSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tamam")
            }
        }
    )
}
