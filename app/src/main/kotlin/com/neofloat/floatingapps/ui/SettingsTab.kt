package com.neofloat.floatingapps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neofloat.floatingapps.data.EdgeSide
import com.neofloat.floatingapps.data.FloatingConfig
import com.neofloat.floatingapps.data.LaunchMode
import com.neofloat.floatingapps.data.NeoColorsHex
import com.neofloat.floatingapps.data.SidebarDensity
import com.neofloat.floatingapps.data.WindowSizePreset
import com.neofloat.floatingapps.shizuku.ShizukuStatus
import com.neofloat.floatingapps.ui.theme.NeoBadge
import com.neofloat.floatingapps.ui.theme.NeoButton
import com.neofloat.floatingapps.ui.theme.NeoCard
import com.neofloat.floatingapps.ui.theme.NeoChip
import com.neofloat.floatingapps.ui.theme.NeoPalette
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    config: FloatingConfig,
    isBarRunning: Boolean,
    shizukuStatus: ShizukuStatus,
    shizukuActionMessage: String?,
    onUpdateConfig: ((FloatingConfig) -> FloatingConfig) -> Unit,
    onPreviewBar: () -> Unit,
    onConnectShizuku: () -> Unit,
    onEnableFreeformViaShizuku: () -> Unit,
    onCopyAdbCommand: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Live Preview + Pengaturan Tombol Garis Pinggir Layar
        item(key = "edge_handle_card") {
            NeoCard(containerColor = NeoPalette.White) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TOMBOL GARIS PINGGIRAN",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = NeoPalette.Ink,
                        )
                        NeoBadge(text = config.edgeSide.label, containerColor = NeoPalette.Yellow)
                    }

                    EdgePreviewBanner(config = config)

                    // Posisi sisi layar
                    Text(
                        text = "POSISI SISI LAYAR",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = NeoPalette.Ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EdgeSide.entries.forEach { side ->
                            NeoChip(
                                label = "SISI ${side.label}",
                                selected = config.edgeSide == side,
                                onClick = { onUpdateConfig { it.copy(edgeSide = side) } },
                                selectedColor = NeoPalette.Cyan,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Warna garis
                    Text(
                        text = "WARNA GARIS",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = NeoPalette.Ink,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NeoColorsHex.EDGE_OPTIONS.forEach { option ->
                            val selected = config.edgeColorHex == option.argb
                            val swatchColor = Color(option.argb)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.5.dp,
                                        color = NeoPalette.Ink,
                                        shape = RoundedCornerShape(4.dp),
                                    )
                                    .clickable {
                                        onUpdateConfig { it.copy(edgeColorHex = option.argb) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Text(
                                        text = "✓",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (option.argb == NeoColorsHex.INK) NeoPalette.White else NeoPalette.Ink,
                                    )
                                }
                            }
                        }
                    }

                    // Sliders
                    LabeledNeoSlider(
                        title = "TEBAL GARIS",
                        valueText = "${config.edgeWidthDp} dp",
                        value = config.edgeWidthDp.toFloat(),
                        valueRange = 8f..18f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(edgeWidthDp = next.roundToInt()) }
                        },
                    )
                    LabeledNeoSlider(
                        title = "PANJANG GARIS",
                        valueText = "${config.edgeHeightDp} dp",
                        value = config.edgeHeightDp.toFloat(),
                        valueRange = 64f..168f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(edgeHeightDp = next.roundToInt()) }
                        },
                    )
                    LabeledNeoSlider(
                        title = "OPASITAS",
                        valueText = "${config.edgeOpacityPercent}%",
                        value = config.edgeOpacityPercent.toFloat(),
                        valueRange = 45f..100f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(edgeOpacityPercent = next.roundToInt()) }
                        },
                    )
                }
            }
        }

        // 2. Ukuran Bar Menu Sidebar (yang muncul saat garis diklik)
        item(key = "sidebar_size_card") {
            NeoCard(containerColor = NeoPalette.White) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "UKURAN BAR MENU SIDEBAR",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = NeoPalette.Ink,
                        )
                        NeoBadge(
                            text = "${config.sidebarWidthDp}dp",
                            containerColor = NeoPalette.Cyan,
                        )
                    }

                    Text(
                        text = "Tinggi panel otomatis menyesuaikan jumlah aplikasi dan berhenti scroll di batas maksimal.",
                        fontSize = 11.sp,
                        color = NeoPalette.Muted,
                    )

                    LabeledNeoSlider(
                        title = "LEBAR BAR MENU",
                        valueText = "${config.sidebarWidthDp} dp",
                        value = config.sidebarWidthDp.toFloat(),
                        valueRange = 176f..300f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(sidebarWidthDp = next.roundToInt()) }
                        },
                    )

                    LabeledNeoSlider(
                        title = "TINGGI MAKSIMAL BAR",
                        valueText = "${config.sidebarMaxHeightPercent}% layar",
                        value = config.sidebarMaxHeightPercent.toFloat(),
                        valueRange = 35f..85f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(sidebarMaxHeightPercent = next.roundToInt()) }
                        },
                    )

                    Text(
                        text = "UKURAN ITEM APLIKASI",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = NeoPalette.Ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SidebarDensity.entries.forEach { density ->
                            NeoChip(
                                label = density.label.uppercase(),
                                selected = config.sidebarDensity == density,
                                onClick = { onUpdateConfig { it.copy(sidebarDensity = density) } },
                                selectedColor = NeoPalette.Yellow,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (isBarRunning) {
                        NeoButton(
                            text = "TES BUKA BAR MENU",
                            onClick = onPreviewBar,
                            containerColor = NeoPalette.Lime,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 3. Ukuran Jendela Floating & Mode Peluncuran
        item(key = "window_mode_card") {
            NeoCard(containerColor = NeoPalette.Cream) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "UKURAN JENDELA FLOATING",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = NeoPalette.Ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WindowSizePreset.entries.forEach { preset ->
                            NeoChip(
                                label = preset.label.uppercase(),
                                selected = config.windowSizePreset == preset,
                                onClick = {
                                    onUpdateConfig {
                                        it.copy(
                                            windowSizePreset = preset,
                                            windowWidthPercent = (preset.widthRatio * 100f).toInt(),
                                            windowHeightPercent = (preset.heightRatio * 100f).toInt(),
                                        )
                                    }
                                },
                                selectedColor = NeoPalette.Lime,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    LabeledNeoSlider(
                        title = "LEBAR JENDELA",
                        valueText = "${config.windowWidthPercent}% layar",
                        value = config.windowWidthPercent.toFloat(),
                        valueRange = 30f..100f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(windowWidthPercent = next.roundToInt()) }
                        },
                    )

                    LabeledNeoSlider(
                        title = "TINGGI JENDELA",
                        valueText = "${config.windowHeightPercent}% layar",
                        value = config.windowHeightPercent.toFloat(),
                        valueRange = 30f..100f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(windowHeightPercent = next.roundToInt()) }
                        },
                    )

                    LabeledNeoSlider(
                        title = "POSISI X (KIRI ↔ KANAN)",
                        valueText = "${config.windowPosXPercent}%",
                        value = config.windowPosXPercent.toFloat(),
                        valueRange = 0f..100f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(windowPosXPercent = next.roundToInt()) }
                        },
                    )

                    LabeledNeoSlider(
                        title = "POSISI Y (ATAS ↔ BAWAH)",
                        valueText = "${config.windowPosYPercent}%",
                        value = config.windowPosYPercent.toFloat(),
                        valueRange = 0f..100f,
                        onValueChange = { next ->
                            onUpdateConfig { it.copy(windowPosYPercent = next.roundToInt()) }
                        },
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "MODE PELUNCURAN FREEFORM",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = NeoPalette.Ink,
                    )
                    LaunchMode.entries.forEach { mode ->
                        val selected = config.launchMode == mode
                        val shape = RoundedCornerShape(4.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(if (selected) NeoPalette.Yellow else NeoPalette.White)
                                .border(2.dp, NeoPalette.Ink, shape)
                                .clickable { onUpdateConfig { it.copy(launchMode = mode) } }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NeoBadge(
                                text = if (selected) "AKTIF" else "PILIH",
                                containerColor = if (selected) NeoPalette.Lime else NeoPalette.WarmBg,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = NeoPalette.Ink,
                                )
                                Text(
                                    text = mode.subtitle,
                                    fontSize = 11.sp,
                                    color = NeoPalette.Ink,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Shizuku & Freeform Support Helper
        item(key = "shizuku_card") {
            val cardColor = if (shizukuStatus.granted) NeoPalette.Lime else NeoPalette.Cyan
            NeoCard(containerColor = cardColor) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SHIZUKU & FREEFORM",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = NeoPalette.Ink,
                        )
                        NeoBadge(
                            text = if (shizukuStatus.granted) "TERHUBUNG" else "OPSIONAL",
                            containerColor = NeoPalette.White,
                        )
                    }

                    Text(
                        text = shizukuStatus.message,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = NeoPalette.Ink,
                    )

                    Text(
                        text = "Android membatasi aplikasi biasa membuka app lain sebagai jendela mengambang kecuali fitur Freeform diaktifkan atau dijalankan lewat Shizuku.",
                        fontSize = 11.sp,
                        color = NeoPalette.Ink,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeoButton(
                            text = if (shizukuStatus.granted) "CEK ULANG" else "HUBUNGKAN SHIZUKU",
                            onClick = onConnectShizuku,
                            containerColor = NeoPalette.White,
                            modifier = Modifier.weight(1f),
                        )
                        NeoButton(
                            text = "AKTIFKAN FREEFORM",
                            onClick = onEnableFreeformViaShizuku,
                            enabled = shizukuStatus.granted,
                            containerColor = NeoPalette.Yellow,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (!shizukuActionMessage.isNullOrBlank()) {
                        NeoCard(
                            containerColor = NeoPalette.White,
                            shadowOffset = 2.dp,
                            contentPadding = PaddingValues(8.dp),
                        ) {
                            Text(
                                text = shizukuActionMessage,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeoPalette.Ink,
                            )
                        }
                    }

                    // Perintah ADB manual bagi user tanpa Shizuku
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(NeoPalette.Cream)
                            .border(2.dp, NeoPalette.Ink, RoundedCornerShape(4.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "TANPA SHIZUKU? BISA VIA OPSI DEVELOPER / ADB:",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            color = NeoPalette.Ink,
                        )
                        Text(
                            text = "adb shell settings put global enable_freeform_support 1",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = NeoPalette.Ink,
                        )
                        NeoChip(
                            label = "SALIN PERINTAH ADB",
                            selected = true,
                            selectedColor = NeoPalette.Yellow,
                            onClick = onCopyAdbCommand,
                        )
                    }
                }
            }
        }

        item(key = "settings_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EdgePreviewBanner(config: FloatingConfig) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(shape)
            .background(NeoPalette.WarmBg)
            .border(2.dp, NeoPalette.Ink, shape),
    ) {
        Text(
            text = "PREVIEW GARIS DI LAYAR",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = NeoPalette.Muted,
            modifier = Modifier.align(Alignment.Center),
        )

        val barAlign = if (config.edgeSide == EdgeSide.RIGHT) {
            Alignment.CenterEnd
        } else {
            Alignment.CenterStart
        }

        val previewHeight = (config.edgeHeightDp * 0.5f).dp.coerceIn(28.dp, 76.dp)
        Box(
            modifier = Modifier
                .align(barAlign)
                .width(config.edgeWidthDp.dp)
                .height(previewHeight)
                .alpha(config.edgeOpacityPercent / 100f)
                .background(Color(config.edgeColorHex))
                .border(2.dp, NeoPalette.Ink),
        )
    }
}

@Composable
private fun LabeledNeoSlider(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = NeoPalette.Ink,
            )
            Text(
                text = valueText,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = NeoPalette.Ink,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = NeoPalette.Yellow,
                activeTrackColor = NeoPalette.Ink,
                inactiveTrackColor = NeoPalette.WarmBg,
            ),
        )
    }
}
