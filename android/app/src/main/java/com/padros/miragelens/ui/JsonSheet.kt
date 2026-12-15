package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.core.ModalBottomSheet
import com.composables.core.Scrim
import com.composables.core.Sheet
import com.composables.core.SheetDetent.Companion.FullyExpanded
import com.composables.core.rememberModalBottomSheetState
import com.padros.miragelens.data.ScanHistoryEntry
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.ui.components.CardCorner
import com.padros.miragelens.ui.components.CleanActionButton
import com.padros.miragelens.ui.components.EqualSegmentedBar
import com.padros.miragelens.ui.components.SmallCorner
import com.padros.miragelens.ui.components.highlightJson
import com.padros.miragelens.ui.theme.AlertRed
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
import com.padros.miragelens.ui.theme.WarmAmber

/**
 * Spacious, non-overflowing ModalBottomSheet for inspected objects, syntax-highlighted JSON, and scan history.
 */
@Composable
fun ResultSheet(
    initialTab: Int,
    result: MirageScanResult?,
    selectedObject: DetectedObjectUi?,
    canDetailCrop: Boolean,
    history: List<ScanHistoryEntry>,
    onDetailCrop: (DetectedObjectUi) -> Unit,
    onExportJson: (String) -> Unit,
    onSelectHistory: (ScanHistoryEntry) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val sheetState = rememberModalBottomSheetState(initialDetent = FullyExpanded)

    ModalBottomSheet(
        state = sheetState,
        onDismiss = onDismiss
    ) {
        Scrim(scrimColor = VoidBlack.copy(alpha = 0.62f))
        Sheet(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 600.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(ChassisDark)
                .border(1.dp, Hairline, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .background(HairlineStrong, CircleShape)
                )

                // Row 1: Full-width equal 3-tab segmented bar (never wraps or overflows)
                EqualSegmentedBar(
                    items = listOf(
                        0 to "Eşyalar (${result?.objects?.size ?: 0})",
                        1 to "JSON",
                        2 to "Geçmiş (${history.size})"
                    ),
                    selected = selectedTab,
                    onSelect = { selectedTab = it }
                )

                // Row 2: Dedicated action bar when result is available (never collides with tabs)
                if (result != null && result.error == null && selectedTab != 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CleanActionButton(
                            label = "Kopyala",
                            onClick = { copyJson(context, result.rawJson) },
                            modifier = Modifier.weight(1f)
                        )
                        CleanActionButton(
                            label = ".json Kaydet",
                            onClick = { onExportJson(result.rawJson) },
                            modifier = Modifier.weight(1f)
                        )
                        CleanActionButton(
                            label = "Paylaş",
                            onClick = { shareJson(context, result.rawJson) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Body content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when {
                        selectedTab == 2 -> {
                            if (history.isEmpty()) {
                                Text(
                                    text = "Henüz kayıtlı tarama yok. Fotoğraf çektiğinde veya galeriden analiz ettiğinde buraya eklenir.",
                                    color = InkSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    CleanActionButton(label = "Tümünü Temizle", onClick = onClearHistory)
                                }
                                history.forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(RecessedSurface, CardCorner)
                                            .border(1.dp, Hairline, CardCorner)
                                            .clickable {
                                                onSelectHistory(entry)
                                                selectedTab = 1
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = entry.timestampLabel,
                                                    color = SignalOrange,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${entry.objectCount} eşya · ${entry.inferenceMs} ms",
                                                    color = InkSecondary,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Text(
                                                text = entry.scene,
                                                color = InkPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Sil",
                                            color = AlertRed,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clickable { onDeleteHistory(entry.id) }
                                                .padding(6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        result == null -> {
                            Text(
                                text = "Henüz analiz sonucu yok.",
                                color = InkSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }

                        result.error != null -> {
                            Text(
                                text = "Hata: ${result.error}",
                                color = AlertRed,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }

                        selectedTab == 0 -> {
                            if (selectedObject != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(VoidBlack, CardCorner)
                                        .border(1.dp, SignalOrange, CardCorner)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Seçili Eşya: ${selectedObject.name} (%${(selectedObject.score * 100).toInt()})",
                                        color = SignalOrange,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    selectedObject.bbox?.let { b ->
                                        Text(
                                            text = "bbox: [${b[0].toInt()}, ${b[1].toInt()}, ${b[2].toInt()}, ${b[3].toInt()}]",
                                            color = InkSecondary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (canDetailCrop && selectedObject.bbox != null) {
                                        CleanActionButton(
                                            label = "Yakından Tara (2-Pass Detay)",
                                            accent = true,
                                            onClick = {
                                                onDismiss()
                                                onDetailCrop(selectedObject)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            if (result.scene.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(RecessedSurface, CardCorner)
                                        .border(1.dp, Hairline, CardCorner)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Sahne", color = InkSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        result.meta?.let { m ->
                                            Text(
                                                text = "${m.inferenceMs} ms · ${m.threads}T",
                                                color = TelemetryGreen,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = result.scene,
                                        color = InkPrimary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }

                            if (result.blocks.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Blok Açıklamaları (${result.blocks.size})",
                                            color = InkSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Metni Kopyala",
                                            color = SignalOrange,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clickable {
                                                    val plainText = buildString {
                                                        if (result.scene.isNotBlank()) {
                                                            appendLine("Sahne: ${result.scene}")
                                                            appendLine()
                                                        }
                                                        result.blocks.forEach { b ->
                                                            appendLine("[Blok #${b.id} · ${b.label} (%${(b.score * 100).toInt()})]")
                                                            if (b.description.isNotBlank()) appendLine(b.description)
                                                            if (b.text.isNotEmpty()) appendLine("Metin: ${b.text.joinToString(" | ")}")
                                                            appendLine()
                                                        }
                                                    }.trim()
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Padros Watcher Bloklar", plainText))
                                                    Toast.makeText(context, "Blok açıklamaları kopyalandı", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(4.dp)
                                        )
                                    }
                                    result.blocks.forEach { block ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(RecessedSurface, CardCorner)
                                                .border(1.dp, Hairline, CardCorner)
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "#${block.id} · ${block.label}",
                                                    color = SignalOrange,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "%${(block.score * 100).toInt()}",
                                                    color = TelemetryGreen,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            if (block.description.isNotBlank()) {
                                                Text(
                                                    text = block.description,
                                                    color = InkPrimary,
                                                    fontSize = 13.sp,
                                                    lineHeight = 19.sp
                                                )
                                            }
                                            if (block.text.isNotEmpty()) {
                                                Text(
                                                    text = "OCR: ${block.text.joinToString(" · ")}",
                                                    color = InkSecondary,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (result.objects.isNotEmpty()) {
                                val grouped = result.objects.groupBy { it.name }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Algılanan Eşyalar", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        grouped.forEach { (name, items) ->
                                            val best = ((items.maxOfOrNull { it.score } ?: 0f) * 100).toInt()
                                            val suffix = if (items.size > 1) " ×${items.size}" else ""
                                            Box(
                                                modifier = Modifier
                                                    .background(RecessedSurface, SmallCorner)
                                                    .border(1.dp, HairlineStrong, SmallCorner)
                                                    .clickable { selectedTab = 1 }
                                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = "$name$suffix · %$best",
                                                    color = InkPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (result.formJson != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Form Çıktısı", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = result.formJson,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = WarmAmber,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(VoidBlack, CardCorner)
                                            .border(1.dp, Hairline, CardCorner)
                                            .padding(12.dp)
                                    )
                                }
                            }

                            if (result.text.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Okunan Metin (OCR)", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = result.text.joinToString("\n") { it.line },
                                        color = WarmAmber,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(VoidBlack, CardCorner)
                                            .border(1.dp, Hairline, CardCorner)
                                            .padding(12.dp)
                                    )
                                }
                            }

                            if (result.relations.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Uzamsal İlişkiler", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    result.relations.take(6).forEach { rel ->
                                        Text(
                                            text = "${rel.subject} -> ${rel.relation} -> ${rel.obj}",
                                            color = InkPrimary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            val highlighted = remember(result.rawJson) { highlightJson(result.rawJson) }
                            SelectionContainer {
                                Text(
                                    text = highlighted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(VoidBlack, CardCorner)
                                        .border(1.dp, Hairline, CardCorner)
                                        .padding(12.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

private fun copyJson(context: Context, json: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Padros' Watcher JSON", json))
    Toast.makeText(context, "JSON panoya kopyalandı", Toast.LENGTH_SHORT).show()
}

private fun shareJson(context: Context, json: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, json)
        putExtra(Intent.EXTRA_SUBJECT, "Padros' Watcher JSON Çıktısı")
        type = "application/json"
    }
    context.startActivity(Intent.createChooser(sendIntent, "JSON Paylaş"))
}
