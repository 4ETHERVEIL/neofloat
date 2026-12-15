package com.neofloat.floatingapps.launch

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import com.neofloat.floatingapps.data.FloatingConfig
import com.neofloat.floatingapps.data.LaunchMode
import com.neofloat.floatingapps.shizuku.ShizukuCommandRunner

data class LaunchOutcome(
    val success: Boolean,
    val methodUsed: String,
    val message: String,
)

object FreeformLauncher {

    private const val WINDOWING_MODE_FREEFORM = 5

    fun launch(
        context: Context,
        packageName: String,
        config: FloatingConfig,
        explicitComponent: ComponentName? = null,
    ): LaunchOutcome {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        val component = explicitComponent ?: launchIntent?.component
        if (component == null && launchIntent == null) {
            return LaunchOutcome(
                success = false,
                methodUsed = "none",
                message = "Aplikasi $packageName tidak dapat dibuka",
            )
        }

        val bounds = computeFloatingBounds(context, config)

        return when (config.launchMode) {
            LaunchMode.SHIZUKU -> {
                if (component == null) {
                    LaunchOutcome(false, "shizuku", "Komponen utama tidak ditemukan")
                } else {
                    val res = ShizukuCommandRunner.launchFreeform(component, bounds)
                    if (res.isSuccess) {
                        LaunchOutcome(true, "Shizuku", "Dibuka sebagai jendela floating via Shizuku")
                    } else {
                        LaunchOutcome(
                            false,
                            "Shizuku",
                            res.exceptionOrNull()?.message ?: "Shizuku belum aktif",
                        )
                    }
                }
            }

            LaunchMode.FREEFORM -> launchViaActivityOptions(context, launchIntent, component, bounds)

            LaunchMode.AUTO -> {
                if (component != null && ShizukuCommandRunner.isReady()) {
                    val shizukuRes = ShizukuCommandRunner.launchFreeform(component, bounds)
                    if (shizukuRes.isSuccess) {
                        return LaunchOutcome(true, "Shizuku", "Dibuka via Shizuku Freeform")
                    }
                }
                launchViaActivityOptions(context, launchIntent, component, bounds)
            }
        }
    }

    private fun launchViaActivityOptions(
        context: Context,
        baseIntent: Intent?,
        component: ComponentName?,
        bounds: Rect,
    ): LaunchOutcome {
        val intent = (baseIntent ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component))
            .apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                        Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT,
                )
            }

        return runCatching {
            val options = ActivityOptions.makeBasic()
            options.setLaunchBounds(bounds)
            // setLaunchWindowingMode(5) ada di framework Android tetapi tersembunyi dari public SDK stub.
            runCatching {
                val method = ActivityOptions::class.java.getMethod(
                    "setLaunchWindowingMode",
                    Int::class.javaPrimitiveType,
                )
                method.invoke(options, WINDOWING_MODE_FREEFORM)
            }
            context.startActivity(intent, options.toBundle())
            LaunchOutcome(true, "Freeform", "Aplikasi dibuka dalam mode Freeform")
        }.getOrElse { err ->
            LaunchOutcome(
                success = false,
                methodUsed = "Freeform",
                message = err.message ?: "Gagal membuka aplikasi",
            )
        }
    }

    fun computeFloatingBounds(context: Context, config: FloatingConfig): Rect {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val screenWidth: Int
        val screenHeight: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            screenWidth = metrics.bounds.width()
            screenHeight = metrics.bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val point = Point().also { wm.defaultDisplay.getSize(it) }
            screenWidth = point.x
            screenHeight = point.y
        }

        val targetW = (screenWidth * (config.windowWidthPercent / 100f)).toInt()
            .coerceIn(minOf(320, screenWidth), screenWidth)
        val targetH = (screenHeight * (config.windowHeightPercent / 100f)).toInt()
            .coerceIn(minOf(420, screenHeight), screenHeight)

        val availableX = (screenWidth - targetW).coerceAtLeast(0)
        val availableY = (screenHeight - targetH).coerceAtLeast(0)
        val left = (availableX * (config.windowPosXPercent.coerceIn(0, 100) / 100f)).toInt()
        val top = (availableY * (config.windowPosYPercent.coerceIn(0, 100) / 100f)).toInt()
        return Rect(left, top, left + targetW, top + targetH)
    }
}
