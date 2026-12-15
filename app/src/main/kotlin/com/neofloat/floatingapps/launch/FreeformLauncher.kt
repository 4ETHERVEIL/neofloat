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
    private var cascadeStep = 0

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

        val targetW = (screenWidth * config.windowSizePreset.widthRatio).toInt().coerceAtLeast(320)
        val targetH = (screenHeight * config.windowSizePreset.heightRatio).toInt().coerceAtLeast(420)

        val step = cascadeStep % 4
        cascadeStep++
        val density = context.resources.displayMetrics.density
        val delta = ((step - 1) * 18 * density).toInt()

        val left = ((screenWidth - targetW) / 2 + delta).coerceIn(16, (screenWidth - targetW - 16).coerceAtLeast(16))
        val top = ((screenHeight - targetH) / 2 + delta).coerceIn(48, (screenHeight - targetH - 48).coerceAtLeast(48))
        return Rect(left, top, left + targetW, top + targetH)
    }
}
