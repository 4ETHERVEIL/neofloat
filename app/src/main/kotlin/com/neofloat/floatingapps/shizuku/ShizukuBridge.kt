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

            // stdout & stderr harus dibaca paralel: kalau dibaca bergantian, output besar
            // (dumpsys) bisa memenuhi buffer dan membuat proses menggantung sampai timeout.
            val stdoutRef = arrayOfNulls<String>(1)
            val stderrRef = arrayOfNulls<String>(1)
            val outThread = Thread {
                stdoutRef[0] = runCatching {
                    process.inputStream.bufferedReader().use { it.readText() }
                }.getOrDefault("")
            }
            val errThread = Thread {
                stderrRef[0] = runCatching {
                    process.errorStream.bufferedReader().use { it.readText() }
                }.getOrDefault("")
            }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(6, TimeUnit.SECONDS)
            if (!finished) {
                runCatching { process.destroy() }
            }
            outThread.join(1500)
            errThread.join(1500)

            val code = if (finished) runCatching { process.exitValue() }.getOrDefault(-1) else -1
            val combined = buildString {
                val stdout = stdoutRef[0].orEmpty().trim()
                val stderr = stderrRef[0].orEmpty().trim()
                if (stdout.isNotEmpty()) append(stdout)
                if (stderr.isNotEmpty()) {
                    if (isNotEmpty()) append('\n')
                    append(stderr)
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
        val safeComponent = shellQuote("${component.packageName}/${component.className}")
        // Catatan: `am start` tidak mendukung argumen --bounds (hanya `am task resize`).
        // Jadi: launch dengan windowingMode 5, lalu resize task-nya setelah task muncul.
        // --allow-background-activity-starts penting karena kita memanggil dari service.
        val launchCmd = "am start --windowingMode 5 --allow-background-activity-starts " +
            "-n $safeComponent -f 0x18000000"

        var lastError = "Shizuku am start gagal"
        for (attempt in 0..1) {
            val result = runShell(launchCmd)
            val output = result?.output.orEmpty()
            val failed = result == null ||
                result.exitCode != 0 ||
                output.contains("Error:", ignoreCase = true) ||
                output.contains("Background activity launch blocked", ignoreCase = true)
            if (failed) {
                return Result.failure(IllegalStateException(output.ifBlank { lastError }))
            }

            // Task lama (fullscreen) akan diangkat ke depan dan mengabaikan windowingMode 5.
            // Kalau setelah launch tidak ada task freeform, buang task lama lalu coba sekali lagi.
            val freeformTask = waitForFreeformTask(component.packageName)
            if (freeformTask != null) {
                if (bounds != null) {
                    runCatching { resizeTask(freeformTask, bounds) }
                }
                return Result.success(Unit)
            }
            if (attempt == 0) {
                removeNonFreeformTasks(component.packageName)
            } else {
                lastError = "Aplikasi tidak mau masuk mode freeform di perangkat ini"
            }
        }
        return Result.failure(IllegalStateException(lastError))
    }

    private fun waitForFreeformTask(packageName: String): Int? {
        repeat(4) { attempt ->
            val dump = runShell("dumpsys activity activities | grep 'Task{'")?.output
            if (dump != null) {
                parseFreeformTaskId(dump, packageName, requireFreeform = true)?.let { return it }
            }
            if (attempt < 3) runCatching { Thread.sleep(200L) }
        }
        return null
    }

    private fun removeNonFreeformTasks(packageName: String) {
        val dump = runShell("dumpsys activity activities | grep 'Task{'")?.output ?: return
        val taskId = parseFreeformTaskId(dump, packageName, requireFreeform = false) ?: return
        runShell("am task remove $taskId")
        runCatching { Thread.sleep(300L) }
    }

    private fun resizeTask(taskId: Int, bounds: Rect): Boolean {
        val resize = runShell(
            "am task resize $taskId ${bounds.left} ${bounds.top} ${bounds.right} ${bounds.bottom}",
        )
        return resize != null &&
            resize.exitCode == 0 &&
            !resize.output.contains("Error:", ignoreCase = true) &&
            !resize.output.contains("Unknown command", ignoreCase = true)
    }

    private fun parseFreeformTaskId(
        dump: String,
        packageName: String,
        requireFreeform: Boolean,
    ): Int? {
        val taskLineRegex = Regex("""Task\{[^}]*}""")
        var fallbackId: Int? = null
        for (match in taskLineRegex.findAll(dump)) {
            val line = match.value
            val pkgMatch = Regex("""\bA=([^\s}]+)""").find(line) ?: continue
            if (pkgMatch.groupValues[1] != packageName) continue
            val idMatch = Regex("""#(\d+)""").find(line) ?: continue
            val id = idMatch.groupValues[1].toIntOrNull() ?: continue
            if (line.contains("mode=freeform")) return id
            if (fallbackId == null) fallbackId = id
        }
        return if (requireFreeform) null else fallbackId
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
