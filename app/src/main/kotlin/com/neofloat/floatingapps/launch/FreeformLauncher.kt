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
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName)
        }.getOrNull()
        val component = explicitComponent ?: launchIntent?.component

        if (component == null && launchIntent == null) {
            return LaunchOutcome(
                success = false,
                methodUsed = "none",
                message = "Aplikasi $packageName tidak dapat dibuka",
            )
        }

        val bounds = computeFloatingBounds(context, config)

        // Urutan strategi: selalu ada jalur cadangan supaya aplikasi tetap terbuka
        // walaupun Shizuku / Freeform tidak tersedia di perangkat.
        val strategies = when (config.launchMode) {
            LaunchMode.SHIZUKU -> listOf(Strategy.SHIZUKU, Strategy.ACTIVITY_OPTIONS, Strategy.FULLSCREEN)
            LaunchMode.FREEFORM -> listOf(Strategy.ACTIVITY_OPTIONS, Strategy.SHIZUKU, Strategy.FULLSCREEN)
            LaunchMode.AUTO -> listOf(Strategy.SHIZUKU, Strategy.ACTIVITY_OPTIONS, Strategy.FULLSCREEN)
        }

        var lastMessage = "Gagal membuka aplikasi"
        for (strategy in strategies) {
            val outcome = when (strategy) {
                Strategy.SHIZUKU -> launchViaShizuku(component, bounds)
                Strategy.ACTIVITY_OPTIONS -> launchViaActivityOptions(context, launchIntent, component, bounds)
                Strategy.FULLSCREEN -> launchFullscreen(context, launchIntent, component)
            }
            if (outcome.success) return outcome
            lastMessage = outcome.message
        }

        return LaunchOutcome(
            success = false,
            methodUsed = "none",
            message = lastMessage,
        )
    }

    private enum class Strategy { SHIZUKU, ACTIVITY_OPTIONS, FULLSCREEN }

    /** Jaring pengaman terakhir: buka aplikasi seperti biasa (layar penuh) agar tidak "tidak muncul". */
    private fun launchFullscreen(
        context: Context,
        baseIntent: Intent?,
        component: ComponentName?,
    ): LaunchOutcome {
        val intent = baseIntent
            ?: component?.let {
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(it)
            }
            ?: return LaunchOutcome(false, "Normal", "Aplikasi tidak punya activity pembuka")
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            LaunchOutcome(true, "Normal", "Freeform tidak didukung; aplikasi dibuka layar penuh")
        }.getOrElse { err ->
            LaunchOutcome(false, "Normal", err.message ?: "Gagal membuka aplikasi")
        }
    }

    private fun launchViaShizuku(component: ComponentName?, bounds: Rect): LaunchOutcome {
        if (component == null) {
            return LaunchOutcome(false, "Shizuku", "Komponen utama tidak ditemukan")
        }
        if (!ShizukuCommandRunner.isReady()) {
            return LaunchOutcome(false, "Shizuku", "Shizuku belum aktif")
        }
        val res = ShizukuCommandRunner.launchFreeform(component, bounds)
        return if (res.isSuccess) {
            LaunchOutcome(true, "Shizuku", "Dibuka sebagai jendela floating via Shizuku")
        } else {
            LaunchOutcome(
                false,
                "Shizuku",
                res.exceptionOrNull()?.message ?: "Shizuku gagal membuka aplikasi",
            )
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
                // FLAG_ACTIVITY_LAUNCH_ADJACENT dibuang: hanya berlaku saat pengirim sudah
                // berada di mode multi-window dan bisa membuat peluncuran diabaikan.
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }

        return runCatching {
            val options = ActivityOptions.makeBasic()
            runCatching { options.setLaunchBounds(bounds) }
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
