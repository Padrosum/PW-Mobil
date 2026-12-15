package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.composables.core.rememberModalBottomSheetState
import com.padros.miragelens.data.DownloadProgress
import com.padros.miragelens.data.FormPreset
import com.padros.miragelens.data.VisionBackend
import com.padros.miragelens.ui.components.CardCorner
import com.padros.miragelens.ui.components.CleanActionButton
import com.padros.miragelens.ui.components.CleanSwitch
import com.padros.miragelens.ui.components.EqualSegmentedBar
import com.padros.miragelens.ui.components.SmallCorner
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
    val activeBackend: VisionBackend = VisionBackend.MIRAGE,
    val useVulkanGpu: Boolean = false,
    val hybridBbox: Boolean = true,
    val blockCaptionMode: Boolean = true,
    val confidenceThreshold: Float = 0.25f,
    val threads: Int = 6,
    val includeText: Boolean = true,
    val includeRelations: Boolean = true,
    val enhance: Boolean = true,
    val autoRefine: Boolean = true,
    val deepScan: Boolean = false,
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

@Composable
fun SettingsSheet(
    settings: WatcherSettings,
    installedBackends: Set<VisionBackend>,
    downloadProgress: DownloadProgress?,
    onSelectBackend: (VisionBackend) -> Unit,
    onDownloadBackend: (VisionBackend) -> Unit,
    onDeleteBackend: (VisionBackend) -> Unit,
    lanIpAddress: String,
    lanRunning: Boolean,
    onToggleLan: (Boolean) -> Unit,
    onUpdate: (WatcherSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(initialDetent = FullyExpanded)

    ModalBottomSheet(
        state = sheetState,
        onDismiss = onDismiss
    ) {
        Scrim(scrimColor = VoidBlack.copy(alpha = 0.68f))
        Sheet(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(ChassisDark)
                .border(1.dp, Hairline, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .background(HairlineStrong, CircleShape)
                )

                // Title row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Ayarlar",
                            color = InkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mirage 2-bit · Galaxy S25",
                            color = InkSecondary,
                            fontSize = 12.sp
                        )
                    }
                    CleanActionButton(label = "Bitti", accent = true, onClick = onDismiss)
                }

                // 0. Vision Model Engine (Bundled Mirage + Downloadable VisionPsy2-490M / 850M)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Vision Modeli", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    VisionBackend.entries.forEach { backend ->
                        val isInstalled = backend in installedBackends
                        val isActive = settings.activeBackend == backend
                        val dl = downloadProgress?.takeIf { it.backend == backend }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RecessedSurface, CardCorner)
                                .border(1.dp, if (isActive) SignalOrange else Hairline, CardCorner)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = backend.displayName,
                                    color = if (isActive) SignalOrange else InkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (dl != null) {
                                        "İndiriliyor: %${dl.percent} (${dl.downloadedMb}/${dl.totalMb} MB)"
                                    } else {
                                        backend.subtitle
                                    },
                                    color = InkSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            when {
                                dl != null -> {
                                    Text(
                                        text = "%${dl.percent}",
                                        color = SignalOrange,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                isInstalled -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CleanActionButton(
                                            label = if (isActive) "Aktif" else "Seç",
                                            accent = isActive,
                                            onClick = { onSelectBackend(backend) }
                                        )
                                        if (!backend.isBundled && !isActive) {
                                            CleanActionButton(
                                                label = "Sil",
                                                onClick = { onDeleteBackend(backend) }
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    CleanActionButton(
                                        label = "İndir",
                                        enabled = downloadProgress == null,
                                        onClick = { onDownloadBackend(backend) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. JSON Schema / Form Preset
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("JSON Şema Profili", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormPreset.entries.forEach { preset ->
                            CleanActionButton(
                                label = preset.label,
                                accent = settings.formPreset == preset,
                                onClick = { onUpdate(settings.copy(formPreset = preset)) }
                            )
                        }
                    }
                    if (settings.formPreset == FormPreset.CUSTOM) {
                        CleanInput(
                            value = settings.customFormJson,
                            onValueChange = { onUpdate(settings.copy(customFormJson = it)) },
                            placeholder = """{"category":{"enum":["indoor","outdoor"]}}""",
                            singleLine = false
                        )
                    }
                }

                // 2. Confidence Threshold
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Güven Eşiği", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "%${(settings.confidenceThreshold * 100).toInt()}",
                            color = SignalOrange,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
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

                // 3. Thread profile
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("S25 Thread Profili", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    EqualSegmentedBar(
                        items = listOf(4 to "4T Serin", 6 to "6T Hızlı", 8 to "8T Maks"),
                        selected = settings.threads,
                        onSelect = { onUpdate(settings.copy(threads = it)) }
                    )
                }

                // 4. Language
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Çıktı Dili", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    EqualSegmentedBar(
                        items = listOf("" to "Otomatik", "en" to "İngilizce", "tr" to "Türkçe"),
                        selected = settings.language,
                        onSelect = { onUpdate(settings.copy(language = it)) }
                    )
                }

                // 5. Switches
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedSurface, CardCorner)
                        .border(1.dp, Hairline, CardCorner)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OCR (Metin Okuma)", color = InkPrimary, fontSize = 13.sp)
                        CleanSwitch(
                            checked = settings.includeText,
                            onCheckedChange = { onUpdate(settings.copy(includeText = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Uzamsal İlişkiler", color = InkPrimary, fontSize = 13.sp)
                        CleanSwitch(
                            checked = settings.includeRelations,
                            onCheckedChange = { onUpdate(settings.copy(includeRelations = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Görüntü İyileştirme", color = InkPrimary, fontSize = 13.sp)
                            Text("CatmullRom + keskinleştirme + düşük ışık", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.enhance,
                            onCheckedChange = { onUpdate(settings.copy(enhance = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Refine (2. Geçiş)", color = InkPrimary, fontSize = 13.sp)
                            Text("Belirsiz ve küçük kutuları kırpıp doğrula", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.autoRefine,
                            onCheckedChange = { onUpdate(settings.copy(autoRefine = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Derin Tarama (2×2 SAHI)", color = InkPrimary, fontSize = 13.sp)
                            Text("4 kadran + NMS birleştirme (~0.5 sn)", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.deepScan,
                            onCheckedChange = { onUpdate(settings.copy(deepScan = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hibrit Tarama (Mirage Kutu + VLM)", color = InkPrimary, fontSize = 13.sp)
                            Text("GGUF modellerinde Mirage kutuları + VLM analizi", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.hybridBbox,
                            onCheckedChange = { onUpdate(settings.copy(hybridBbox = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Blok Bazlı Açıklama", color = InkPrimary, fontSize = 13.sp)
                            Text("Algılanan blokları kırpıp ayrı metinle açıkla", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.blockCaptionMode,
                            onCheckedChange = { onUpdate(settings.copy(blockCaptionMode = it)) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vulkan GPU (Deneysel)", color = InkPrimary, fontSize = 13.sp)
                            Text("Kapalı: kararlı S25 CPU · Açık: Adreno Vulkan", color = InkSecondary, fontSize = 11.sp)
                        }
                        CleanSwitch(
                            checked = settings.useVulkanGpu,
                            onCheckedChange = { onUpdate(settings.copy(useVulkanGpu = it)) }
                        )
                    }
                }

                // 6. Keywords & Watcher Alarm Targets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("İpucu Kelimeler (Opsiyonel)", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    CleanInput(
                        value = settings.keywords,
                        onValueChange = { onUpdate(settings.copy(keywords = it)) },
                        placeholder = "coin, pottery, laptop, keys"
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Canlı Alarm Hedefleri (Titreşim)", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    CleanInput(
                        value = settings.watchTargets,
                        onValueChange = { onUpdate(settings.copy(watchTargets = it)) },
                        placeholder = "person, cat, keys"
                    )
                }

                // 7. LAN JSON Bridge
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RecessedSurface, CardCorner)
                        .border(1.dp, if (lanRunning) TelemetryGreen else Hairline, CardCorner)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LAN JSON Köprüsü (PC)", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Aynı Wi-Fi'dan canlı HTTP / SSE akışı", color = InkSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        CleanSwitch(checked = lanRunning, onCheckedChange = onToggleLan)
                    }
                    if (lanRunning) {
                        val baseUrl = "http://$lanIpAddress:${settings.lanPort}"
                        Text(
                            text = "$baseUrl/latest\n$baseUrl/stream",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = TelemetryGreen
                        )
                        CleanActionButton(
                            label = "Stream URL Kopyala",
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
private fun CleanInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(VoidBlack, SmallCorner)
            .border(1.dp, HairlineStrong, SmallCorner)
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = InkMuted,
                fontSize = 13.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(
                color = InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            ),
            cursorBrush = SolidColor(SignalOrange),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
