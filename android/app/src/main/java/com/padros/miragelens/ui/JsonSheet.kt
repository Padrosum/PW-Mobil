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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.data.ScanHistoryEntry
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.ui.components.InstrumentButton
import com.padros.miragelens.ui.components.SegmentedRail
import com.padros.miragelens.ui.components.SharpCorner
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

@Composable
fun ResultPanel(
    result: MirageScanResult?,
    selectedObject: DetectedObjectUi?,
    canDetailCrop: Boolean,
    history: List<ScanHistoryEntry>,
    isProcessing: Boolean,
    batchProgressText: String?,
    onDetailCrop: (DetectedObjectUi) -> Unit,
    onExportJson: (String) -> Unit,
    onSelectHistory: (ScanHistoryEntry) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = DATA, 1 = JSON, 2 = LOG

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ChassisDark)
            .border(1.dp, Hairline)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Top telemetry & tab rail
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SegmentedRail(
                items = listOf(
                    0 to "EŞYA (${result?.objects?.size ?: 0})",
                    1 to "JSON",
                    2 to "KAYIT (${history.size})"
                ),
                selected = selectedTab,
                onSelect = { selectedTab = it }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                result?.meta?.let { meta ->
                    Text(
                        text = "${meta.inferenceMs}MS",
                        color = TelemetryGreen,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(VoidBlack, SharpCorner)
                            .border(1.dp, Hairline, SharpCorner)
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                }
                if (result != null && selectedTab != 2) {
                    InstrumentButton(
                        label = "KOPYALA",
                        onClick = { copyJson(context, result.rawJson) }
                    )
                    InstrumentButton(
                        label = ".JSON",
                        onClick = { onExportJson(result.rawJson) }
                    )
                }
            }
        }

        if (batchProgressText != null) {
            Text(
                text = batchProgressText.uppercase(),
                color = SignalOrange,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        when {
            selectedTab == 2 -> {
                if (history.isEmpty()) {
                    Text(
                        text = "KAYIT YOK. ÇEKİM, GALERİ VEYA PAYLAŞIM YAPILDIĞINDA BURADA LİSTELENİR.",
                        color = InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            InstrumentButton(label = "TEMİZLE", onClick = onClearHistory)
                        }
                        history.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RecessedSurface, SharpCorner)
                                    .border(1.dp, Hairline, SharpCorner)
                                    .clickable {
                                        onSelectHistory(entry)
                                        selectedTab = 1
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = entry.timestampLabel.uppercase(),
                                            color = SignalOrange,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${entry.objectCount} OBJ · ${entry.inferenceMs}MS",
                                            color = InkSecondary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Text(
                                        text = entry.scene,
                                        color = InkPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "SİL",
                                    color = AlertRed,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onDeleteHistory(entry.id) }
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            result == null -> {
                Text(
                    text = if (isProcessing) {
                        "MIRAGE İŞLİYOR..."
                    } else {
                        "HAZIR. DEKLANŞÖR, GALERİ, TOPLU TARAMA VEYA CANLI MODU SEÇ."
                    },
                    color = InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }

            result.error != null -> {
                Text(
                    text = "HATA: ${result.error}",
                    color = AlertRed,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            selectedTab == 0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedObject != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(VoidBlack, SharpCorner)
                                .border(1.dp, SignalOrange, SharpCorner)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SEÇİLİ: ${selectedObject.name.uppercase()} ${(selectedObject.score * 100).toInt()}%",
                                    color = SignalOrange,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                selectedObject.bbox?.let { b ->
                                    Text(
                                        text = "BBOX [${b[0].toInt()}, ${b[1].toInt()}, ${b[2].toInt()}, ${b[3].toInt()}]",
                                        color = InkSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            if (canDetailCrop && selectedObject.bbox != null) {
                                InstrumentButton(
                                    label = "YAKINDAN TARA",
                                    accent = true,
                                    onClick = { onDetailCrop(selectedObject) }
                                )
                            }
                        }
                    }

                    if (result.scene.isNotBlank()) {
                        Text(
                            text = result.scene,
                            color = InkPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }

                    if (result.formJson != null) {
                        Text(
                            text = "FORM\n${result.formJson}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = WarmAmber,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(VoidBlack, SharpCorner)
                                .border(1.dp, Hairline, SharpCorner)
                                .padding(8.dp)
                        )
                    }

                    if (result.events.isNotEmpty()) {
                        Text(
                            text = "EVENT " + result.events.joinToString(" | ") {
                                val sign = if (it.kind == "entered") "+" else "-"
                                "$sign#${it.trackId} ${it.name.uppercase()}"
                            },
                            color = SignalOrange,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (result.objects.isNotEmpty()) {
                        val grouped = result.objects.groupBy { it.name }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            grouped.forEach { (name, items) ->
                                val best = ((items.maxOfOrNull { it.score } ?: 0f) * 100).toInt()
                                val suffix = if (items.size > 1) " ×${items.size}" else ""
                                Box(
                                    modifier = Modifier
                                        .background(RecessedSurface, SharpCorner)
                                        .border(1.dp, HairlineStrong, SharpCorner)
                                        .clickable { selectedTab = 1 }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "${name.uppercase()}$suffix $best%",
                                        color = InkPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (result.text.isNotEmpty()) {
                        Text(
                            text = "OCR: " + result.text.joinToString(" | ") { it.line },
                            color = WarmAmber,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }

                    if (result.relations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            result.relations.take(4).forEach { rel ->
                                Text(
                                    text = "${rel.subject} -> ${rel.relation} -> ${rel.obj}",
                                    color = InkSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        InstrumentButton(
                            label = "PAYLAŞ",
                            onClick = { shareJson(context, result.rawJson) }
                        )
                    }
                    val highlighted = remember(result.rawJson) { highlightJson(result.rawJson) }
                    SelectionContainer {
                        Text(
                            text = highlighted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(VoidBlack, SharpCorner)
                                .border(1.dp, Hairline, SharpCorner)
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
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
