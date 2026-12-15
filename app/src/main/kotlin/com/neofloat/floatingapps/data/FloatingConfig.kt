package com.neofloat.floatingapps.data

enum class EdgeSide(val label: String) {
    LEFT("KIRI"),
    RIGHT("KANAN"),
}

enum class WindowSizePreset(
    val label: String,
    val widthRatio: Float,
    val heightRatio: Float,
) {
    COMPACT("Kecil", 0.64f, 0.46f),
    MEDIUM("Sedang", 0.76f, 0.58f),
    LARGE("Besar", 0.88f, 0.72f),
}

enum class SidebarDensity(
    val label: String,
    val iconDp: Int,
    val rowPadDp: Int,
    val textSp: Float,
) {
    COMPACT("Ringkas", 26, 6, 12f),
    NORMAL("Normal", 34, 8, 13f),
    LARGE("Besar", 42, 10, 14f),
}

enum class LaunchMode(val label: String, val subtitle: String) {
    AUTO("Otomatis", "Shizuku jika aktif, lalu Freeform standar"),
    FREEFORM("Freeform Standar", "ActivityOptions Android (butuh dukungan Freeform HP)"),
    SHIZUKU("Paksa Shizuku", "Jalankan via am start --windowingMode 5"),
}

data class EdgeColorOption(
    val name: String,
    val argb: Int,
)

object NeoColorsHex {
    const val INK: Int = 0xFF111111.toInt()
    const val CREAM: Int = 0xFFFFFDF5.toInt()
    const val YELLOW: Int = 0xFFFFE500.toInt()
    const val LIME: Int = 0xFFB8FF00.toInt()
    const val CYAN: Int = 0xFF00E5FF.toInt()
    const val CORAL: Int = 0xFFFF6B4A.toInt()
    const val LILAC: Int = 0xFFD9B8FF.toInt()

    val EDGE_OPTIONS: List<EdgeColorOption> = listOf(
        EdgeColorOption("Kuning", YELLOW),
        EdgeColorOption("Lime", LIME),
        EdgeColorOption("Cyan", CYAN),
        EdgeColorOption("Coral", CORAL),
        EdgeColorOption("Lilac", LILAC),
        EdgeColorOption("Hitam", INK),
    )
}

data class FloatingConfig(
    val enabledPackages: List<String> = emptyList(),
    val serviceDesiredEnabled: Boolean = false,
    val edgeSide: EdgeSide = EdgeSide.RIGHT,
    val edgeColorHex: Int = NeoColorsHex.YELLOW,
    val edgeWidthDp: Int = 12,
    val edgeHeightDp: Int = 108,
    val edgeOpacityPercent: Int = 92,
    val edgeYFraction: Float = 0.36f,
    val sidebarWidthDp: Int = 224,
    val sidebarMaxHeightPercent: Int = 58,
    val sidebarDensity: SidebarDensity = SidebarDensity.NORMAL,
    val windowSizePreset: WindowSizePreset = WindowSizePreset.MEDIUM,
    val windowWidthPercent: Int = 76,
    val windowHeightPercent: Int = 58,
    val windowPosXPercent: Int = 50,
    val windowPosYPercent: Int = 50,
    val launchMode: LaunchMode = LaunchMode.AUTO,
)
