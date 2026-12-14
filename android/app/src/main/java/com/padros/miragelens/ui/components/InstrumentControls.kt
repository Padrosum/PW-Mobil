package com.padros.miragelens.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.ui.theme.ChassisDark
import com.padros.miragelens.ui.theme.Hairline
import com.padros.miragelens.ui.theme.HairlineStrong
import com.padros.miragelens.ui.theme.InkMuted
import com.padros.miragelens.ui.theme.InkPrimary
import com.padros.miragelens.ui.theme.InkSecondary
import com.padros.miragelens.ui.theme.RecessedSurface
import com.padros.miragelens.ui.theme.SignalOrange
import com.padros.miragelens.ui.theme.VoidBlack
import com.padros.miragelens.ui.theme.WarmAmber

val SharpCorner = RoundedCornerShape(3.dp)

/**
 * Crisp 1dp-bordered segmented rail (replaces generic Material3 FilterChip pills).
 */
@Composable
fun <T> SegmentedRail(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false
) {
    val rowMod = modifier
        .clip(SharpCorner)
        .background(RecessedSurface)
        .border(1.dp, Hairline, SharpCorner)
        .let { if (scrollable) it.horizontalScroll(rememberScrollState()) else it }

    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { idx, (value, label) ->
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) InkPrimary else Color.Transparent,
                animationSpec = tween(120),
                label = "seg_bg"
            )
            val fg = if (isSelected) VoidBlack else InkSecondary

            Box(
                modifier = Modifier
                    .background(bg)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label.uppercase(),
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.8.sp
                )
            }
            if (idx < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(Hairline)
                )
            }
        }
    }
}

/**
 * Tactile rectangular hardware toggle (replaces generic oval Material3 Switch).
 */
@Composable
fun InstrumentToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackBg by animateColorAsState(
        targetValue = if (checked) SignalOrange else RecessedSurface,
        animationSpec = tween(130),
        label = "toggle_bg"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(130),
        label = "toggle_offset"
    )
    Box(
        modifier = modifier
            .width(42.dp)
            .height(22.dp)
            .clip(SharpCorner)
            .background(trackBg)
            .border(1.dp, if (checked) SignalOrange else HairlineStrong, SharpCorner)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(16.dp)
                .background(if (checked) VoidBlack else InkPrimary, SharpCorner)
        )
    }
}

/**
 * Tactile 1dp-bordered action button (monospace uppercase, no Material pill styling).
 */
@Composable
fun InstrumentButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    enabled: Boolean = true
) {
    val bg = when {
        !enabled -> ChassisDark
        accent -> SignalOrange
        else -> RecessedSurface
    }
    val borderColor = when {
        !enabled -> Hairline
        accent -> SignalOrange
        else -> HairlineStrong
    }
    val fg = when {
        !enabled -> InkMuted
        accent -> VoidBlack
        else -> InkPrimary
    }

    Box(
        modifier = modifier
            .clip(SharpCorner)
            .background(bg)
            .border(1.dp, borderColor, SharpCorner)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label.uppercase(),
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

/**
 * Monospace section header with 1dp hairline divider.
 */
@Composable
fun InstrumentSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            color = InkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
    }
}

/**
 * Lightweight syntax highlighter for pretty-printed JSON output.
 */
fun highlightJson(raw: String): AnnotatedString {
    val keyStyle = SpanStyle(color = InkPrimary, fontWeight = FontWeight.SemiBold)
    val stringStyle = SpanStyle(color = WarmAmber)
    val numberStyle = SpanStyle(color = SignalOrange)
    val boolStyle = SpanStyle(color = Color(0xFF93C5FD))
    val punctStyle = SpanStyle(color = InkMuted)

    val tokenRegex = Regex(
        """("(\\u[a-zA-Z0-9]{4}|\\[^u]|[^\\"])*"(\s*:)?)|\b(true|false|null)\b|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?|[{}\[\],:]"""
    )

    return buildAnnotatedString {
        var lastIdx = 0
        for (match in tokenRegex.findAll(raw)) {
            if (match.range.first > lastIdx) {
                append(raw.substring(lastIdx, match.range.first))
            }
            val token = match.value
            val style = when {
                token.startsWith("\"") && token.endsWith(":") -> keyStyle
                token.startsWith("\"") -> stringStyle
                token == "true" || token == "false" || token == "null" -> boolStyle
                token.length == 1 && token[0] in "{}[],:" -> punctStyle
                else -> numberStyle
            }
            pushStyle(style)
            append(token)
            pop()
            lastIdx = match.range.last + 1
        }
        if (lastIdx < raw.length) {
            append(raw.substring(lastIdx))
        }
    }
}
