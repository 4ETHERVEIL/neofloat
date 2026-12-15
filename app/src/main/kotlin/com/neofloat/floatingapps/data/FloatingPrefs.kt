package com.neofloat.floatingapps.data

import android.content.Context
import android.content.SharedPreferences

class FloatingPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): FloatingConfig {
        val rawPackages = prefs.getString(KEY_ENABLED_PACKAGES, "").orEmpty()
        val packages = if (rawPackages.isBlank()) {
            emptyList()
        } else {
            rawPackages.split('|').filter { it.isNotBlank() }.distinct()
        }

        val edgeSide = enumByName(prefs.getString(KEY_EDGE_SIDE, null), EdgeSide.RIGHT)
        val sidebarDensity = enumByName(prefs.getString(KEY_SIDEBAR_DENSITY, null), SidebarDensity.NORMAL)
        val sizePreset = enumByName(prefs.getString(KEY_WINDOW_SIZE, null), WindowSizePreset.MEDIUM)
        val launchMode = enumByName(prefs.getString(KEY_LAUNCH_MODE, null), LaunchMode.AUTO)

        return FloatingConfig(
            enabledPackages = packages,
            serviceDesiredEnabled = prefs.getBoolean(KEY_SERVICE_ENABLED, false),
            edgeSide = edgeSide,
            edgeColorHex = prefs.getInt(KEY_EDGE_COLOR, NeoColorsHex.YELLOW),
            edgeWidthDp = prefs.getInt(KEY_EDGE_WIDTH_DP, 12).coerceIn(8, 18),
            edgeHeightDp = prefs.getInt(KEY_EDGE_HEIGHT_DP, 108).coerceIn(64, 168),
            edgeOpacityPercent = prefs.getInt(KEY_EDGE_OPACITY, 92).coerceIn(45, 100),
            edgeYFraction = prefs.getFloat(KEY_EDGE_Y_FRACTION, 0.36f).coerceIn(0.06f, 0.86f),
            sidebarWidthDp = prefs.getInt(KEY_SIDEBAR_WIDTH_DP, 224).coerceIn(176, 300),
            sidebarMaxHeightPercent = prefs.getInt(KEY_SIDEBAR_MAX_HEIGHT_PCT, 58).coerceIn(35, 85),
            sidebarDensity = sidebarDensity,
            windowSizePreset = sizePreset,
            windowWidthPercent = prefs.getInt(
                KEY_WINDOW_WIDTH_PCT,
                (sizePreset.widthRatio * 100f).toInt(),
            ).coerceIn(30, 100),
            windowHeightPercent = prefs.getInt(
                KEY_WINDOW_HEIGHT_PCT,
                (sizePreset.heightRatio * 100f).toInt(),
            ).coerceIn(30, 100),
            windowPosXPercent = prefs.getInt(KEY_WINDOW_POS_X_PCT, 50).coerceIn(0, 100),
            windowPosYPercent = prefs.getInt(KEY_WINDOW_POS_Y_PCT, 50).coerceIn(0, 100),
            launchMode = launchMode,
        )
    }

    fun save(config: FloatingConfig) {
        prefs.edit()
            .putString(KEY_ENABLED_PACKAGES, config.enabledPackages.distinct().joinToString("|"))
            .putBoolean(KEY_SERVICE_ENABLED, config.serviceDesiredEnabled)
            .putString(KEY_EDGE_SIDE, config.edgeSide.name)
            .putInt(KEY_EDGE_COLOR, config.edgeColorHex)
            .putInt(KEY_EDGE_WIDTH_DP, config.edgeWidthDp.coerceIn(8, 18))
            .putInt(KEY_EDGE_HEIGHT_DP, config.edgeHeightDp.coerceIn(64, 168))
            .putInt(KEY_EDGE_OPACITY, config.edgeOpacityPercent.coerceIn(45, 100))
            .putFloat(KEY_EDGE_Y_FRACTION, config.edgeYFraction.coerceIn(0.06f, 0.86f))
            .putInt(KEY_SIDEBAR_WIDTH_DP, config.sidebarWidthDp.coerceIn(176, 300))
            .putInt(KEY_SIDEBAR_MAX_HEIGHT_PCT, config.sidebarMaxHeightPercent.coerceIn(35, 85))
            .putString(KEY_SIDEBAR_DENSITY, config.sidebarDensity.name)
            .putString(KEY_WINDOW_SIZE, config.windowSizePreset.name)
            .putInt(KEY_WINDOW_WIDTH_PCT, config.windowWidthPercent.coerceIn(30, 100))
            .putInt(KEY_WINDOW_HEIGHT_PCT, config.windowHeightPercent.coerceIn(30, 100))
            .putInt(KEY_WINDOW_POS_X_PCT, config.windowPosXPercent.coerceIn(0, 100))
            .putInt(KEY_WINDOW_POS_Y_PCT, config.windowPosYPercent.coerceIn(0, 100))
            .putString(KEY_LAUNCH_MODE, config.launchMode.name)
            .apply()
    }

    fun update(transform: (FloatingConfig) -> FloatingConfig): FloatingConfig {
        val next = transform(load())
        save(next)
        return next
    }

    fun togglePackage(packageName: String): FloatingConfig = update { current ->
        val updated = if (packageName in current.enabledPackages) {
            current.enabledPackages - packageName
        } else {
            current.enabledPackages + packageName
        }
        current.copy(enabledPackages = updated)
    }

    fun movePackage(packageName: String, delta: Int): FloatingConfig = update { current ->
        val list = current.enabledPackages.toMutableList()
        val index = list.indexOf(packageName)
        if (index < 0) return@update current
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return@update current
        val item = list.removeAt(index)
        list.add(target, item)
        current.copy(enabledPackages = list)
    }

    fun setServiceEnabled(enabled: Boolean): FloatingConfig = update {
        it.copy(serviceDesiredEnabled = enabled)
    }

    fun setEdgeYFraction(fraction: Float): FloatingConfig = update {
        it.copy(edgeYFraction = fraction.coerceIn(0.06f, 0.86f))
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private inline fun <reified T : Enum<T>> enumByName(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
    }

    companion object {
        private const val PREFS_NAME = "neofloat_prefs"
        private const val KEY_ENABLED_PACKAGES = "enabled_packages"
        private const val KEY_SERVICE_ENABLED = "service_desired_enabled"
        private const val KEY_EDGE_SIDE = "edge_side"
        private const val KEY_EDGE_COLOR = "edge_color"
        private const val KEY_EDGE_WIDTH_DP = "edge_width_dp"
        private const val KEY_EDGE_HEIGHT_DP = "edge_height_dp"
        private const val KEY_EDGE_OPACITY = "edge_opacity"
        private const val KEY_EDGE_Y_FRACTION = "edge_y_fraction"
        private const val KEY_SIDEBAR_WIDTH_DP = "sidebar_width_dp"
        private const val KEY_SIDEBAR_MAX_HEIGHT_PCT = "sidebar_max_height_pct"
        private const val KEY_SIDEBAR_DENSITY = "sidebar_density"
        private const val KEY_WINDOW_SIZE = "window_size_preset"
        private const val KEY_WINDOW_WIDTH_PCT = "window_width_pct"
        private const val KEY_WINDOW_HEIGHT_PCT = "window_height_pct"
        private const val KEY_WINDOW_POS_X_PCT = "window_pos_x_pct"
        private const val KEY_WINDOW_POS_Y_PCT = "window_pos_y_pct"
        private const val KEY_LAUNCH_MODE = "launch_mode"
    }
}
