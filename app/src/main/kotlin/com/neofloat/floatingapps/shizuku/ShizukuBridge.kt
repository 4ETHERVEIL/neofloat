package com.neofloat.floatingapps.shizuku

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Rect
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

data class ShizukuStatus(
    val available: Boolean,
    val granted: Boolean,
    val message: String,
)

data class ShellResult(
    val exitCode: Int,
    val output: String,
)

object ShizukuCommandRunner {

    fun isReady(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun queryStatus(): ShizukuStatus {
        val ping = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!ping) {
            return ShizukuStatus(
                available = false,
                granted = false,
                message = "Shizuku belum berjalan (opsional)",
            )
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(false)) {
            return ShizukuStatus(
                available = false,
                granted = false,
                message = "Perbarui Shizuku ke v11 atau lebih baru",
            )
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            return ShizukuStatus(
                available = true,
                granted = false,
                message = "Shizuku terdeteksi, izin belum diberikan",
            )
        }
        val uid = runCatching { Shizuku.getUid() }.getOrNull()
        return ShizukuStatus(
            available = true,
            granted = true,
            message = "Shizuku aktif${uid?.let { " (UID $it)" } ?: ""}",
        )
    }

    fun runShell(command: String): ShellResult? {
        if (!isReady()) return null
        return runCatching {
            // Shizuku.newProcess disembunyikan dari public stubs; dipanggil lewat reflection.
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }

            val process = method.invoke(
                null,
                arrayOf("/system/bin/sh", "-c", command),
                null,
                null,
            ) as Process

            val stdout = process.inputStream.bufferedReader().use { it.readText() }
            val stderr = process.errorStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor(4, TimeUnit.SECONDS)
            val code = if (finished) process.exitValue() else -1
            val combined = buildString {
                if (stdout.isNotBlank()) append(stdout.trim())
                if (stderr.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(stderr.trim())
                }
            }
            ShellResult(code, combined)
        }.getOrNull()
    }

    fun enableFreeformFlags(): Result<String> {
        if (!isReady()) {
            return Result.failure(IllegalStateException("Shizuku belum aktif atau belum diberi izin"))
        }
        val result = runShell(
            "settings put global enable_freeform_support 1 && " +
                "settings put global force_resizable_activities 1 && " +
                "settings put global enable_non_resizable_multi_window 1",
        ) ?: return Result.failure(IllegalStateException("Gagal menjalankan perintah Shizuku"))

        return if (result.exitCode == 0) {
            Result.success("Freeform support diaktifkan via Shizuku")
        } else {
            Result.failure(IllegalStateException(result.output.ifBlank { "Exit code ${result.exitCode}" }))
        }
    }

    fun launchFreeform(component: ComponentName, bounds: Rect?): Result<Unit> {
        if (!isReady()) {
            return Result.failure(IllegalStateException("Shizuku tidak aktif"))
        }
        val safeComponent = "${component.packageName}/${component.className}"
        val boundsArg = bounds?.let {
            "--bounds ${it.left} ${it.top} ${it.right} ${it.bottom}"
        }.orEmpty()
        // Coba dengan --bounds terlebih dahulu; bila OEM am start tidak mendukung --bounds, fallback tanpa --bounds.
        val primaryCmd = buildString {
            append("am start --windowingMode 5 -n ")
            append(shellQuote(safeComponent))
            append(" -f 0x18000000")
            if (boundsArg.isNotEmpty()) {
                append(' ')
                append(boundsArg)
            }
        }
        val first = runShell(primaryCmd)
        if (first != null && first.exitCode == 0 && !first.output.contains("Error:", ignoreCase = true)) {
            return Result.success(Unit)
        }
        if (boundsArg.isNotEmpty()) {
            val fallbackCmd = "am start --windowingMode 5 -n ${shellQuote(safeComponent)} -f 0x18000000"
            val second = runShell(fallbackCmd)
            if (second != null && second.exitCode == 0 && !second.output.contains("Error:", ignoreCase = true)) {
                return Result.success(Unit)
            }
            return Result.failure(
                IllegalStateException(second?.output?.ifBlank { "Gagal am start" } ?: "Shizuku am start gagal"),
            )
        }
        return Result.failure(
            IllegalStateException(first?.output?.ifBlank { "Gagal am start" } ?: "Shizuku am start gagal"),
        )
    }

    private fun shellQuote(raw: String): String {
        return "'" + raw.replace("'", "'\"'\"'") + "'"
    }
}

class ShizukuBinderObserver(
    private val onStatusChanged: (ShizukuStatus) -> Unit,
    private val onMainThread: (() -> Unit) -> Unit,
) {
    private val requestCode = 7742

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code != requestCode) return@OnRequestPermissionResultListener
        if (result == PackageManager.PERMISSION_GRANTED) {
            refresh()
        } else {
            onStatusChanged(
                ShizukuStatus(
                    available = true,
                    granted = false,
                    message = "Izin Shizuku ditolak oleh pengguna",
                ),
            )
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        onMainThread { refresh() }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        onMainThread { refresh() }
    }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        refresh()
    }

    fun refresh() {
        onStatusChanged(ShizukuCommandRunner.queryStatus())
    }

    fun requestPermissionOrConnect() {
        val status = ShizukuCommandRunner.queryStatus()
        onStatusChanged(status)
        if (status.available && !status.granted) {
            runCatching { Shizuku.requestPermission(requestCode) }
        }
    }

    fun stop() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
    }
}
