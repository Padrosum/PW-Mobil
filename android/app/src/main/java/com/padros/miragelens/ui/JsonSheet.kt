package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.data.ScanHistoryEntry
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.ui.theme.AccentAmber
import com.padros.miragelens.ui.theme.AccentCyan
import com.padros.miragelens.ui.theme.AccentEmerald
import com.padros.miragelens.ui.theme.SurfaceDark
import com.padros.miragelens.ui.theme.SurfaceElevated
import com.padros.miragelens.ui.theme.TextSecondary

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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Eşyalar, 1 = JSON, 2 = Geçmiş

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceDark,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = {
                            val count = result?.objects?.size ?: 0
                            Text("Eşyalar ($count)", fontSize = 11.sp)
                        }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("JSON", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("Geçmiş (${history.size})", fontSize = 11.sp) }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    result?.meta?.let { meta ->
                        Text(
                            text = "${meta.inferenceMs}ms",
                            color = AccentEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(SurfaceElevated, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    if (result != null && selectedTab != 2) {
                        Spacer(Modifier.width(2.dp))
                        IconButton(
                            onClick = { copyJson(context, result.rawJson) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "JSON Kopyala",
                                tint = AccentCyan,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = { onExportJson(result.rawJson) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.SaveAlt,
                                contentDescription = ".json Kaydet",
                                tint = AccentAmber,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = { shareJson(context, result.rawJson) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "JSON Paylaş",
                                tint = AccentCyan,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            if (batchProgressText != null) {
                Text(
                    text = batchProgressText,
                    color = AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(6.dp))

            when {
                selectedTab == 2 -> {
                    if (history.isEmpty()) {
                        Text(
                            text = "Henüz kayıtlı tarama yok. Fotoğraf çektiğinde, galeriden analiz ettiğinde veya Paylaş → Padros' Watcher yaptığında buraya eklenir.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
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
                                TextButton(onClick = onClearHistory) {
                                    Text("Tümünü Temizle", fontSize = 12.sp, color = Color(0xFFFB7185))
                                }
                            }
                            history.forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SurfaceElevated, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectHistory(entry)
                                            selectedTab = 1
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = entry.timestampLabel,
                                                color = AccentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${entry.objectCount} eşya · ${entry.inferenceMs}ms",
                                                color = AccentEmerald,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Text(
                                            text = entry.scene,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteHistory(entry.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Sil",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                result == null -> {
                    Text(
                        text = if (isProcessing) {
                            "Mirage analiz ediyor..."
                        } else {
                            "Fotoğraf çek, galeriden seç, çoklu tara veya Canlı Watcher'ı aç."
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                result.error != null -> {
                    Text(
                        text = "Hata: ${result.error}",
                        color = Color(0xFFFB7185),
                        fontSize = 13.sp,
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
                        // Selected box detail card + 2-Pass Detail Crop button
                        if (selectedObject != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceElevated, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Seçili: ${selectedObject.name} (${(selectedObject.score * 100).toInt()}%)",
                                        color = AccentEmerald,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    selectedObject.bbox?.let { b ->
                                        Text(
                                            text = "bbox: [${b[0].toInt()}, ${b[1].toInt()}, ${b[2].toInt()}, ${b[3].toInt()}]",
                                            color = TextSecondary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                if (canDetailCrop && selectedObject.bbox != null) {
                                    FilledTonalButton(onClick = { onDetailCrop(selectedObject) }) {
                                        Icon(
                                            Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Yakından Tara", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        if (result.scene.isNotBlank()) {
                            Text(
                                text = result.scene,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }

                        if (result.formJson != null) {
                            Text(
                                text = "Form: ${result.formJson}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = AccentAmber,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0A0D10), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            )
                        }

                        if (result.events.isNotEmpty()) {
                            Text(
                                text = "Olaylar: " + result.events.joinToString(" · ") {
                                    val arrow = if (it.kind == "entered") "+" else "-"
                                    "$arrow#${it.trackId} ${it.name}"
                                },
                                color = AccentAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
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
                                    AssistChip(
                                        onClick = { selectedTab = 1 },
                                        label = {
                                            Text("$name$suffix · $best%", fontSize = 12.sp)
                                        }
                                    )
                                }
                            }
                        }

                        if (result.text.isNotEmpty()) {
                            Text(
                                text = "OCR: " + result.text.joinToString(" | ") { it.line },
                                color = AccentCyan,
                                fontSize = 12.sp
                            )
                        }

                        if (result.relations.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                result.relations.take(4).forEach { rel ->
                                    Text(
                                        text = "• ${rel.subject} → ${rel.relation} → ${rel.obj}",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    SelectionContainer {
                        Text(
                            text = result.rawJson,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = AccentEmerald,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF07090B), RoundedCornerShape(10.dp))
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
