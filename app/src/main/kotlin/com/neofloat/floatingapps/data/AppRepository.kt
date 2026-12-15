package com.neofloat.floatingapps.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    /**
     * Cache daftar aplikasi + bitmap ikonnya. Bitmap dibuat sekali di thread IO
     * supaya scroll daftar aplikasi di UI tidak perlu konversi Drawable di main thread.
     */
    fun loadLaunchableApps(forceRefresh: Boolean = false): List<InstalledApp> {
        if (!forceRefresh) {
            cachedApps?.let { return it }
        }
        val apps = queryLaunchableApps()
        cachedApps = apps
        return apps
    }

    private fun queryLaunchableApps(): List<InstalledApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val selfPackage = context.packageName
        val fallbackIcon = pm.defaultActivityIcon
        val seen = HashSet<String>()
        val result = ArrayList<InstalledApp>(activities.size)

        for (info in activities) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPackage || !seen.add(pkg)) continue

            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                .ifEmpty { pkg }
            // Jangan skip aplikasi hanya karena ikon gagal dimuat; pakai ikon default.
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                ?: runCatching { activityInfo.loadIcon(pm) }.getOrNull()
                ?: fallbackIcon
            val iconBitmap = runCatching { drawableToBitmap(icon) }.getOrNull()

            result.add(
                InstalledApp(
                    packageName = pkg,
                    activityName = activityInfo.name,
                    label = label,
                    icon = icon,
                    iconBitmap = iconBitmap,
                ),
            )
        }

        return result.sortedBy { it.label.lowercase() }
    }

    fun resolveEnabledApps(enabledPackages: List<String>): List<InstalledApp> {
        if (enabledPackages.isEmpty()) return emptyList()
        val byPackage = loadLaunchableApps().associateBy { it.packageName }.toMutableMap()
        return enabledPackages.mapNotNull { pkg ->
            byPackage[pkg] ?: resolveFallbackApp(pkg)?.also { byPackage[pkg] = it }
        }
    }

    /**
     * Sebagian aplikasi tidak muncul lewat queryIntentActivities (launcher activity
     * tanpa CATEGORY_LAUNCHER, komponen dinonaktifkan, dsb). Untuk paket yang tetap
     * dipilih user, coba resolve langsung dari package manager.
     */
    private fun resolveFallbackApp(packageName: String): InstalledApp? = runCatching {
        val launchIntent = pm.getLaunchIntentForPackage(packageName) ?: return null
        val component = launchIntent.component ?: return null
        val appInfo = pm.getApplicationInfo(packageName, 0)
        val label = pm.getApplicationLabel(appInfo).toString().trim().ifEmpty { packageName }
        val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
            ?: pm.defaultActivityIcon
        InstalledApp(
            packageName = packageName,
            activityName = component.className,
            label = label,
            icon = icon,
            iconBitmap = runCatching { drawableToBitmap(icon) }.getOrNull(),
        )
    }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        // Selalu rasterisasi ke ukuran kecil & seragam. Ikon adaptive/besar bikin
        // scroll berat kalau bitmap aslinya dipakai apa adanya.
        val size = 96
        if (drawable is BitmapDrawable && drawable.bitmap != null &&
            drawable.bitmap.width <= size && drawable.bitmap.height <= size
        ) {
            return drawable.bitmap
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        @Volatile
        private var cachedApps: List<InstalledApp>? = null
    }
}
