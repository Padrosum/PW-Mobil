package com.padros.miragelens.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val HudCorner = RoundedCornerShape(14.dp)
val CardCorner = RoundedCornerShape(12.dp)
val SmallCorner = RoundedCornerShape(8.dp)

fun darkGlassStyle(alpha: Float = 0.62f): HazeStyle = HazeStyle(
    backgroundColor = VoidBlack,
    tint = HazeTint(VoidBlack.copy(alpha = alpha)),
    blurRadius = 22.dp,
    noiseFactor = 0.04f
)

/**
 * Circular frosted-glass HUD icon button that floats cleanly over the full-screen camera preview.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    badgeCount: Int = 0
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .hazeEffect(state = hazeState, style = darkGlassStyle(if (active) 0.78f else 0.56f))
                .background(if (active) SignalOrange.copy(alpha = 0.92f) else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (active) SignalOrange else InkPrimary.copy(alpha = 0.16f),
                    shape = CircleShape
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> InkMuted
                    active -> VoidBlack
                    else -> InkPrimary
                },
                modifier = Modifier.size(size * 0.46f)
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(SignalOrange, CircleShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else "$badgeCount",
                    color = VoidBlack,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Equal-width, non-overflowing segmented control for sheets and zoom bars.
 */
@Composable
fun <T> EqualSegmentedBar(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SmallCorner)
            .background(RecessedSurface)
            .border(1.dp, Hairline, SmallCorner)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEach { (value, label) ->
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) InkPrimary else Color.Transparent,
                animationSpec = tween(140),
                label = "seg_bg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) VoidBlack else InkSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean tactile switch with smooth slide animation.
 */
@Composable
fun CleanSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackBg by animateColorAsState(
        targetValue = if (checked) SignalOrange else RecessedSurface,
        animationSpec = tween(150),
        label = "sw_bg"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(150),
        label = "sw_off"
    )
    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackBg)
            .border(1.dp, if (checked) SignalOrange else HairlineStrong, CircleShape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .background(if (checked) VoidBlack else InkPrimary, CircleShape)
        )
    }
}

/**
 * Clean action button with generous touch target.
 */
@Composable
fun CleanActionButton(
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
    val fg = when {
        !enabled -> InkMuted
        accent -> VoidBlack
        else -> InkPrimary
    }
    Box(
        modifier = modifier
            .clip(SmallCorner)
            .background(bg)
            .border(1.dp, if (accent && enabled) SignalOrange else Hairline, SmallCorner)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
