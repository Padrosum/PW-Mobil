package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.core.ModalBottomSheet
import com.composables.core.Scrim
import com.composables.core.Sheet
import com.composables.core.SheetDetent.Companion.FullyExpanded
import com.composables.core.SheetDetent.Companion.Hidden
import com.composables.core.rememberModalBottomSheetState
import com.padros.miragelens.data.FormPreset
import com.padros.miragelens.ui.components.InstrumentButton
import com.padros.miragelens.ui.components.InstrumentSectionHeader
import com.padros.miragelens.ui.components.InstrumentToggle
import com.padros.miragelens.ui.components.SegmentedRail
import com.padros.miragelens.ui.components.SharpCorner
import com.padros.miragelens.ui.theme.ChassisDark
import com.padros.miragelens.ui.theme.Hairline
import com.padros.miragelens.ui.theme.HairlineStrong
import com.padros.miragelens.ui.theme.InkMuted
import com.padros.miragelens.ui.theme.InkPrimary
import com.padros.miragelens.ui.theme.InkSecondary
import com.padros.miragelens.ui.theme.RecessedSurface
import com.padros.miragelens.ui.theme.SignalOrange
import com.padros.miragelens.ui.theme.TelemetryGreen
import com.padros.miragelens.ui.theme.VoidBlack

data class WatcherSettings(
    val confidenceThreshold: Float = 0.25f,
    val threads: Int = 6,
    val includeText: Boolean = true,
    val includeRelations: Boolean = true,
    val language: String = "",
    val keywords: String = "",
    val formPreset: FormPreset = FormPreset.NONE,
    val customFormJson: String = FormPreset.CUSTOM.schemaJson ?: "",
    val watchTargets: String = "",
    val lanServerEnabled: Boolean = false,
    val lanPort: Int = 8765
) {
    fun activeFormSchema(): String? = when (formPreset) {
        FormPreset.NONE -> null
        FormPreset.CUSTOM -> customFormJson.trim().takeIf { it.startsWith("{") }
        else -> formPreset.schemaJson
    }
}

/**
 * Anti-slop Settings Control Panel built with Compose Unstyled (`com.composables:core`) ModalBottomSheet.
 */
@Composable
fun SettingsSheet(
    visible: Boolean,
    settings: WatcherSettings,
    lanIpAddress: String,
    lanRunning: Boolean,
    onToggleLan: (Boolean) -> Unit,
    onUpdate: (WatcherSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(
        initialDetent = if (visible) FullyExpanded else Hidden
    )

    LaunchedEffect(visible) {
        sheetState.currentDetent = if (visible) FullyExpanded else Hidden
    }

    ModalBottomSheet(
        state = sheetState,
        onDismiss = onDismiss
    ) {
        Scrim(scrimColor = VoidBlack.copy(alpha = 0.78f))
        Sheet(
            modifier = Modifier
                .fillMaxWidth()
                .background(ChassisDark)
                .border(1.dp, HairlineStrong)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "OPTICAL INSTRUMENT CONFIG",
                            color = InkPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "MIRAGE 2-BIT · SNAPDRAGON 8 ELITE",
                            color = InkMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                    InstrumentButton(label = "KAPAT", onClick = onDismiss)
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))

                // 1. JSON Schema / Form Preset
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InstrumentSectionHeader("JSON Şema / Form Profili", settings.formPreset.label)
                    SegmentedRail(
                        items = FormPreset.entries.map { it to it.label },
                        selected = settings.formPreset,
                        onSelect = { onUpdate(settings.copy(formPreset = it)) },
                        scrollable = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (settings.formPreset == FormPreset.CUSTOM) {
                        InstrumentTextField(
                            value = settings.customFormJson,
                            onValueChange = { onUpdate(settings.copy(customFormJson = it)) },
                            placeholder = """{"category":{"enum":["indoor","outdoor"]}}""",
                            singleLine = false
                        )
                    }
                }

                // 2. Confidence Threshold
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    InstrumentSectionHeader(
                        "Güven Eşiği",
                        "%${(settings.confidenceThreshold * 100).toInt()}"
                    )
                    Slider(
                        value = settings.confidenceThreshold,
                        onValueChange = { onUpdate(settings.copy(confidenceThreshold = it)) },
                        valueRange = 0.10f..0.85f,
                        colors = SliderDefaults.colors(
                            thumbColor = SignalOrange,
                            activeTrackColor = SignalOrange,
                            inactiveTrackColor = HairlineStrong
                        )
                    )
                }

                // 3. Thread Profile & Output Language side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InstrumentSectionHeader("S25 Thread")
                        SegmentedRail(
                            items = listOf(4 to "4T", 6 to "6T", 8 to "8T"),
                            selected = settings.threads,
                            onSelect = { onUpdate(settings.copy(threads = it)) }
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InstrumentSectionHeader("Çıktı Dili")
                        SegmentedRail(
                            items = listOf("" to "OTO", "en" to "EN", "tr" to "TR"),
                            selected = settings.language,
                            onSelect = { onUpdate(settings.copy(language = it)) }
                        )
                    }
                }

                // 4. OCR & Relations toggles (Compose Unstyled ToggleSwitch)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedSurface, SharpCorner)
                        .border(1.dp, Hairline, SharpCorner)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OCR METİN OKUMA",
                        color = InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    )
                    InstrumentToggle(
                        checked = settings.includeText,
                        onCheckedChange = { onUpdate(settings.copy(includeText = it)) }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedSurface, SharpCorner)
                        .border(1.dp, Hairline, SharpCorner)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UZAMSAL İLİŞKİLER",
                        color = InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    )
                    InstrumentToggle(
                        checked = settings.includeRelations,
                        onCheckedChange = { onUpdate(settings.copy(includeRelations = it)) }
                    )
                }

                // 5. Keywords & Watch Targets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InstrumentSectionHeader("İpucu Kelimeler (Opsiyonel)")
                    InstrumentTextField(
                        value = settings.keywords,
                        onValueChange = { onUpdate(settings.copy(keywords = it)) },
                        placeholder = "coin, pottery, laptop, keys"
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InstrumentSectionHeader("Canlı Watcher Alarm Hedefleri")
                    InstrumentTextField(
                        value = settings.watchTargets,
                        onValueChange = { onUpdate(settings.copy(watchTargets = it)) },
                        placeholder = "person, cat, keys"
                    )
                }

                // 6. LAN JSON Bridge
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedSurface, SharpCorner)
                        .border(1.dp, if (lanRunning) TelemetryGreen else Hairline, SharpCorner)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LAN JSON KÖPRÜSÜ (HTTP/SSE)",
                                color = InkPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Aynı Wi-Fi'daki PC'ye canlı akış",
                                color = InkSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        InstrumentToggle(
                            checked = lanRunning,
                            onCheckedChange = onToggleLan
                        )
                    }
                    if (lanRunning) {
                        val baseUrl = "http://$lanIpAddress:${settings.lanPort}"
                        Text(
                            text = "GET $baseUrl/latest\nSSE $baseUrl/stream",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = TelemetryGreen
                        )
                        InstrumentButton(
                            label = "STREAM URL KOPYALA",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Padros Watcher LAN URL", "$baseUrl/stream"))
                                Toast.makeText(context, "Stream URL kopyalandı", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstrumentTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(VoidBlack, SharpCorner)
            .border(1.dp, HairlineStrong, SharpCorner)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(
                color = InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            ),
            cursorBrush = SolidColor(SignalOrange),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
