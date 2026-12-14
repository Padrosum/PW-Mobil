package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.data.FormPreset
import com.padros.miragelens.ui.theme.AccentCyan
import com.padros.miragelens.ui.theme.AccentEmerald
import com.padros.miragelens.ui.theme.SurfaceDark
import com.padros.miragelens.ui.theme.SurfaceElevated
import com.padros.miragelens.ui.theme.TextSecondary

data class WatcherSettings(
    val confidenceThreshold: Float = 0.25f,
    val threads: Int = 6,
    val includeText: Boolean = true,
    val includeRelations: Boolean = true,
    val language: String = "",
    val keywords: String = "",
    val formPreset: FormPreset = FormPreset.NONE,
    val customFormJson: String = FormPreset.CUSTOM.schemaJson ?: "",
    val watchTargets: String = "", // Comma-separated alert targets in Live Scan (e.g. "keys, cat")
    val lanServerEnabled: Boolean = false,
    val lanPort: Int = 8765
) {
    fun activeFormSchema(): String? = when (formPreset) {
        FormPreset.NONE -> null
        FormPreset.CUSTOM -> customFormJson.trim().takeIf { it.startsWith("{") }
        else -> formPreset.schemaJson
    }
}

@Composable
fun SettingsDialog(
    settings: WatcherSettings,
    lanIpAddress: String,
    lanRunning: Boolean,
    onToggleLan: (Boolean) -> Unit,
    onUpdate: (WatcherSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. JSON Schema / Form Mode
                Column {
                    Text("JSON Şema / Form Profili", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.formPreset == preset,
                                onClick = { onUpdate(settings.copy(formPreset = preset)) },
                                label = { Text(preset.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (settings.formPreset == FormPreset.CUSTOM) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = settings.customFormJson,
                            onValueChange = { onUpdate(settings.copy(customFormJson = it)) },
                            label = { Text("Özel Mirage Form JSON", fontSize = 11.sp) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. Confidence Threshold
                Column {
                    Text(
                        text = "Güven Eşiği: %${(settings.confidenceThreshold * 100).toInt()}",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.confidenceThreshold,
                        onValueChange = { onUpdate(settings.copy(confidenceThreshold = it)) },
                        valueRange = 0.10f..0.85f
                    )
                }

                // 3. S25 Threads
                Column {
                    Text("S25 Thread Profili", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4 to "4T Serin", 6 to "6T Hızlı", 8 to "8T Maks").forEach { (t, label) ->
                            FilterChip(
                                selected = settings.threads == t,
                                onClick = { onUpdate(settings.copy(threads = t)) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // 4. Language
                Column {
                    Text("Çıktı Dili", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "Oto", "en" to "EN", "tr" to "TR").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.language == code,
                                onClick = { onUpdate(settings.copy(language = code)) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // 5. Sections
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

                // 6. Keyword hints & Watcher alert targets
                OutlinedTextField(
                    value = settings.keywords,
                    onValueChange = { onUpdate(settings.copy(keywords = it)) },
                    label = { Text("İpucu Kelimeler (opsiyonel)", fontSize = 12.sp) },
                    placeholder = { Text("örn: coin, pottery, mug", color = TextSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = settings.watchTargets,
                    onValueChange = { onUpdate(settings.copy(watchTargets = it)) },
                    label = { Text("Canlı Alarm Hedefleri (titreşim)", fontSize = 12.sp) },
                    placeholder = { Text("örn: person, cat, keys", color = TextSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 7. LAN JSON Bridge (S25 -> PC)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceElevated, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LAN JSON Köprüsü (PC)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Aynı Wi-Fi'dan canlı HTTP/SSE akışı", color = TextSecondary, fontSize = 11.sp)
                        }
                        Switch(
                            checked = lanRunning,
                            onCheckedChange = onToggleLan
                        )
                    }
                    if (lanRunning) {
                        val baseUrl = "http://$lanIpAddress:${settings.lanPort}"
                        Text(
                            text = "$baseUrl/latest\n$baseUrl/stream",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = AccentEmerald
                        )
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Padros Watcher LAN URL", "$baseUrl/stream"))
                                Toast.makeText(context, "Stream URL kopyalandı", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("Stream URL Kopyala", color = AccentCyan, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tamam")
            }
        }
    )
}
