package com.padros.miragelens.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.model.MirageScanResult
import com.padros.miragelens.ui.theme.AccentCyan
import com.padros.miragelens.ui.theme.AccentEmerald
import com.padros.miragelens.ui.theme.SurfaceDark
import com.padros.miragelens.ui.theme.SurfaceElevated
import com.padros.miragelens.ui.theme.TextSecondary

@Composable
fun ResultPanel(
    result: MirageScanResult?,
    isProcessing: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Eşyalar & Sahne, 1 = JSON

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceDark,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header row: tabs + latency badge + copy/share JSON actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = {
                            val count = result?.objects?.size ?: 0
                            Text("Eşyalar ($count)")
                        }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("JSON") }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    result?.meta?.let { meta ->
                        Text(
                            text = "${meta.inferenceMs}ms · ${meta.threads}T",
                            color = AccentEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(SurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (result != null) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { copyJson(context, result.rawJson) }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "JSON Kopyala",
                                tint = AccentCyan
                            )
                        }
                        IconButton(onClick = { shareJson(context, result.rawJson) }) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "JSON Paylaş",
                                tint = AccentCyan
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when {
                result == null -> {
                    Text(
                        text = if (isProcessing) {
                            "Mirage analiz ediyor..."
                        } else {
                            "Fotoğraf çek, galeriden seç veya Canlı Tarama'yı aç."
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (result.scene.isNotBlank()) {
                            Text(
                                text = result.scene,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }

                        if (result.objects.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                result.objects.forEach { obj ->
                                    AssistChip(
                                        onClick = { selectedTab = 1 },
                                        label = {
                                            Text(
                                                "${obj.name} · ${(obj.score * 100).toInt()}%",
                                                fontSize = 12.sp
                                            )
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
    cm.setPrimaryClip(ClipData.newPlainText("Mirage JSON", json))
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
