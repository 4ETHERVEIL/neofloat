package com.neofloat.floatingapps.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    fun loadLaunchableApps(): List<InstalledApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val selfPackage = context.packageName
        val seen = HashSet<String>()
        val result = ArrayList<InstalledApp>(activities.size)

        for (info in activities) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPackage || !seen.add(pkg)) continue

            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                .ifEmpty { pkg }
            val icon = runCatching { info.loadIcon(pm) }.getOrNull() ?: continue

            result.add(
                InstalledApp(
                    packageName = pkg,
                    activityName = activityInfo.name,
                    label = label,
                    icon = icon,
                ),
            )
        }

        return result.sortedBy { it.label.lowercase() }
    }

    fun resolveEnabledApps(enabledPackages: List<String>): List<InstalledApp> {
        if (enabledPackages.isEmpty()) return emptyList()
        val byPackage = loadLaunchableApps().associateBy { it.packageName }
        return enabledPackages.mapNotNull { byPackage[it] }
    }
}
