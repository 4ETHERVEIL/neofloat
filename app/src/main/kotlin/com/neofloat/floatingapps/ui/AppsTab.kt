package com.neofloat.floatingapps.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neofloat.floatingapps.data.InstalledApp
import com.neofloat.floatingapps.ui.theme.NeoBadge
import com.neofloat.floatingapps.ui.theme.NeoButton
import com.neofloat.floatingapps.ui.theme.NeoCard
import com.neofloat.floatingapps.ui.theme.NeoChip
import com.neofloat.floatingapps.ui.theme.NeoPalette

enum class AppFilter {
    ALL,
    SELECTED,
    UNSELECTED,
}

@Composable
fun AppsTab(
    installedApps: List<InstalledApp>,
    enabledPackages: List<String>,
    isLoadingApps: Boolean,
    onTogglePackage: (String) -> Unit,
    onMovePackage: (String, Int) -> Unit,
    onClearAll: () -> Unit,
    onTestLaunchApp: (InstalledApp) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.ALL) }

    val enabledSet = remember(enabledPackages) { enabledPackages.toSet() }
    val appByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val orderedSelectedApps = remember(enabledPackages, appByPkg) {
        enabledPackages.mapNotNull { appByPkg[it] }
    }

    val filteredApps = remember(installedApps, enabledSet, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        installedApps.filter { app ->
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            val matchesFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.SELECTED -> app.packageName in enabledSet
                AppFilter.UNSELECTED -> app.packageName !in enabledSet
            }
            matchesQuery && matchesFilter
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Urutan Aplikasi Floating Bar (hanya tampil jika >=1 dipilih)
        if (orderedSelectedApps.isNotEmpty()) {
            item(key = "selected_order_header") {
                NeoCard(
                    containerColor = NeoPalette.Lilac,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "URUTAN DI FLOATING BAR (${orderedSelectedApps.size})",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = NeoPalette.Ink,
                                )
                                Text(
                                    text = "Urutan ini tampil saat tombol garis di tepi diklik",
                                    fontSize = 11.sp,
                                    color = NeoPalette.Ink,
                                )
                            }
                            NeoChip(
                                label = "RESET",
                                selected = false,
                                onClick = onClearAll,
                            )
                        }

                        orderedSelectedApps.forEachIndexed { idx, app ->
                            SelectedOrderRow(
                                index = idx,
                                total = orderedSelectedApps.size,
                                app = app,
                                onMoveUp = { onMovePackage(app.packageName, -1) },
                                onMoveDown = { onMovePackage(app.packageName, +1) },
                                onTest = { onTestLaunchApp(app) },
                                onRemove = { onTogglePackage(app.packageName) },
                            )
                        }
                    }
                }
            }
        }

        // Search + Filter
        item(key = "search_and_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NeoSearchInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NeoChip(
                        label = "SEMUA (${installedApps.size})",
                        selected = filter == AppFilter.ALL,
                        onClick = { filter = AppFilter.ALL },
                        selectedColor = NeoPalette.Yellow,
                    )
                    NeoChip(
                        label = "DIPILIH (${enabledPackages.size})",
                        selected = filter == AppFilter.SELECTED,
                        onClick = { filter = AppFilter.SELECTED },
                        selectedColor = NeoPalette.Lime,
                    )
                    NeoChip(
                        label = "BELUM",
                        selected = filter == AppFilter.UNSELECTED,
                        onClick = { filter = AppFilter.UNSELECTED },
                        selectedColor = NeoPalette.Cyan,
                    )
                }
            }
        }

        if (isLoadingApps) {
            item(key = "loading_apps") {
                NeoCard(containerColor = NeoPalette.Yellow) {
                    Text(
                        text = "MEMUAT DAFTAR APLIKASI TERINSTAL...",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = NeoPalette.Ink,
                    )
                }
            }
        } else if (filteredApps.isEmpty()) {
            item(key = "empty_apps") {
                NeoCard(containerColor = NeoPalette.White) {
                    Text(
                        text = "Tidak ada aplikasi yang cocok dengan pencarian/filter.",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = NeoPalette.Ink,
                    )
                }
            }
        } else {
            items(
                items = filteredApps,
                key = { it.packageName },
            ) { app ->
                val isEnabled = app.packageName in enabledSet
                InstalledAppRow(
                    app = app,
                    isEnabled = isEnabled,
                    onToggle = { onTogglePackage(app.packageName) },
                    onTest = { onTestLaunchApp(app) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun NeoSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NeoPalette.White)
            .border(2.5.dp, NeoPalette.Ink, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "CARI:",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            color = NeoPalette.Ink,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = "ketik nama app atau package...",
                    fontSize = 13.sp,
                    color = NeoPalette.Muted,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = NeoPalette.Ink,
                ),
                cursorBrush = SolidColor(NeoPalette.Ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            NeoBadge(
                text = "HAPUS",
                containerColor = NeoPalette.Coral,
                modifier = Modifier.clickable { onValueChange("") },
            )
        }
    }
}

@Composable
private fun SelectedOrderRow(
    index: Int,
    total: Int,
    app: InstalledApp,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTest: () -> Unit,
    onRemove: () -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NeoPalette.White)
            .border(2.dp, NeoPalette.Ink, shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        NeoBadge(text = "#${index + 1}", containerColor = NeoPalette.Yellow)
        AppIconFrame(app = app, sizeDp = 28)
        Text(
            text = app.label,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = NeoPalette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MiniSquareButton(label = "▲", enabled = index > 0, onClick = onMoveUp)
        MiniSquareButton(label = "▼", enabled = index < total - 1, onClick = onMoveDown)
        MiniSquareButton(label = "↗", enabled = true, bgColor = NeoPalette.Cyan, onClick = onTest)
        MiniSquareButton(label = "✕", enabled = true, bgColor = NeoPalette.Coral, onClick = onRemove)
    }
}

@Composable
private fun MiniSquareButton(
    label: String,
    enabled: Boolean,
    bgColor: androidx.compose.ui.graphics.Color = NeoPalette.Cream,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(shape)
            .background(if (enabled) bgColor else NeoPalette.WarmBg)
            .border(1.5.dp, NeoPalette.Ink, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (enabled) NeoPalette.Ink else NeoPalette.Muted,
        )
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledApp,
    isEnabled: Boolean,
    onToggle: () -> Unit,
    onTest: () -> Unit,
) {
    NeoCard(
        containerColor = if (isEnabled) NeoPalette.Lime else NeoPalette.White,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIconFrame(app = app, sizeDp = 42)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = NeoPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = NeoPalette.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isEnabled) {
                NeoChip(
                    label = "TES",
                    selected = true,
                    selectedColor = NeoPalette.Cyan,
                    onClick = onTest,
                )
            }
            NeoButton(
                text = if (isEnabled) "AKTIF" else "PILIH",
                onClick = onToggle,
                containerColor = if (isEnabled) NeoPalette.Yellow else NeoPalette.White,
                shadowOffset = 2.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun AppIconFrame(app: InstalledApp, sizeDp: Int) {
    val imageBitmap = remember(app.packageName) { drawableToImageBitmap(app.icon) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(NeoPalette.Cream)
            .border(2.dp, NeoPalette.Ink, shape)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = imageBitmap,
            contentDescription = app.label,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun drawableToImageBitmap(drawable: Drawable): ImageBitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap.asImageBitmap()
    }
    val w = drawable.intrinsicWidth.coerceIn(48, 128)
    val h = drawable.intrinsicHeight.coerceIn(48, 128)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}
