package com.neofloat.floatingapps.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

object NeoPalette {
    val Ink = Color(0xFF111111)
    val Cream = Color(0xFFFFFDF5)
    val WarmBg = Color(0xFFF6F2E4)
    val White = Color(0xFFFFFFFF)
    val Yellow = Color(0xFFFFE500)
    val Lime = Color(0xFFB8FF00)
    val Cyan = Color(0xFF00E5FF)
    val Coral = Color(0xFFFF6B4A)
    val Lilac = Color(0xFFD9B8FF)
    val Muted = Color(0xFF555555)
}

private val NeoLightColors = lightColorScheme(
    primary = NeoPalette.Yellow,
    onPrimary = NeoPalette.Ink,
    secondary = NeoPalette.Cyan,
    onSecondary = NeoPalette.Ink,
    tertiary = NeoPalette.Lime,
    background = NeoPalette.Cream,
    onBackground = NeoPalette.Ink,
    surface = NeoPalette.White,
    onSurface = NeoPalette.Ink,
)

@Composable
fun NeoFloatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NeoLightColors,
        content = content,
    )
}

@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    containerColor: Color = NeoPalette.White,
    borderWidth: Dp = 2.5.dp,
    shadowOffset: Dp = 4.dp,
    cornerRadius: Dp = 4.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    Box(modifier = modifier) {
        // Hard offset shadow layer
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .clip(shape)
                .background(NeoPalette.Ink),
        )
        // Main card face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(containerColor)
                .border(borderWidth, NeoPalette.Ink, shape)
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun NeoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = NeoPalette.Yellow,
    contentColor: Color = NeoPalette.Ink,
    enabled: Boolean = true,
    shadowOffset: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shiftDp = if (pressed && enabled) shadowOffset else 0.dp
    val shape = RoundedCornerShape(4.dp)
    val bg = if (enabled) containerColor else Color(0xFFE0DDD2)

    Box(modifier = modifier.padding(end = shadowOffset, bottom = shadowOffset)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .clip(shape)
                .background(NeoPalette.Ink),
        )
        Box(
            modifier = Modifier
                .offset {
                    val px = shiftDp.toPx().roundToInt()
                    IntOffset(px, px)
                }
                .clip(shape)
                .background(bg)
                .border(2.5.dp, NeoPalette.Ink, shape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = if (enabled) contentColor else NeoPalette.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                letterSpacing = 0.4.sp,
            )
        }
    }
}

@Composable
fun NeoChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = NeoPalette.Yellow,
) {
    val shape = RoundedCornerShape(4.dp)
    val bg = if (selected) selectedColor else NeoPalette.White
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(2.dp, NeoPalette.Ink, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = NeoPalette.Ink,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
        )
    }
}

@Composable
fun NeoBadge(
    text: String,
    containerColor: Color = NeoPalette.Cyan,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(1.5.dp, NeoPalette.Ink, shape)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = NeoPalette.Ink,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 10.sp,
        )
    }
}

@Composable
fun NeoSquareToggle(
    checked: Boolean,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)
    val trackColor = if (checked) NeoPalette.Lime else NeoPalette.White
    Box(
        modifier = modifier
            .size(width = 58.dp, height = 32.dp)
            .clip(shape)
            .background(trackColor)
            .border(2.5.dp, NeoPalette.Ink, shape)
            .clickable(onClick = onCheckedChange)
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .clip(RoundedCornerShape(2.dp))
                .background(NeoPalette.Ink),
        )
    }
}
