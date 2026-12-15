package com.neofloat.floatingapps

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.neofloat.floatingapps.data.AppRepository
import com.neofloat.floatingapps.data.FloatingConfig
import com.neofloat.floatingapps.data.FloatingPrefs
import com.neofloat.floatingapps.data.InstalledApp
import com.neofloat.floatingapps.launch.FreeformLauncher
import com.neofloat.floatingapps.overlay.FloatingEdgeService
import com.neofloat.floatingapps.shizuku.ShizukuBinderObserver
import com.neofloat.floatingapps.shizuku.ShizukuCommandRunner
import com.neofloat.floatingapps.shizuku.ShizukuStatus
import com.neofloat.floatingapps.ui.AppsTab
import com.neofloat.floatingapps.ui.SettingsTab
import com.neofloat.floatingapps.ui.theme.NeoBadge
import com.neofloat.floatingapps.ui.theme.NeoButton
import com.neofloat.floatingapps.ui.theme.NeoCard
import com.neofloat.floatingapps.ui.theme.NeoFloatTheme
import com.neofloat.floatingapps.ui.theme.NeoPalette
import com.neofloat.floatingapps.ui.theme.NeoSquareToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var prefs: FloatingPrefs
    private lateinit var appRepository: AppRepository
    private lateinit var shizukuObserver: ShizukuBinderObserver

    private val shizukuStatusState = mutableStateOf(ShizukuCommandRunner.queryStatus())
    private var pendingStartAfterOverlayPermission = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Izin notifikasi opsional; layanan tetap berjalan meski ditolak.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = FloatingPrefs(this)
        appRepository = AppRepository(this)
        shizukuObserver = ShizukuBinderObserver(
            onStatusChanged = { status -> shizukuStatusState.value = status },
            onMainThread = { block -> runOnUiThread(block) },
        )
        shizukuObserver.start()

        setContent {
            NeoFloatTheme {
                NeoFloatMainScreen(
                    prefs = prefs,
                    appRepository = appRepository,
                    activityLifecycle = lifecycle,
                    shizukuStatus = shizukuStatusState.value,
                    onRequestOverlayPermission = ::openOverlaySettings,
                    onRequestNotificationPermissionIfNeeded = ::requestNotificationIfNeeded,
                    onConnectShizuku = { shizukuObserver.requestPermissionOrConnect() },
                    onCopyAdbCommand = ::copyAdbCommandToClipboard,
                    consumePendingStart = {
                        val pending = pendingStartAfterOverlayPermission
                        pendingStartAfterOverlayPermission = false
                        pending
                    },
                    markPendingStart = { pendingStartAfterOverlayPermission = true },
                )
            }
        }
    }

    override fun onDestroy() {
        shizukuObserver.stop()
        super.onDestroy()
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }

    private fun requestNotificationIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun copyAdbCommandToClipboard() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                "ADB Freeform Command",
                "adb shell settings put global enable_freeform_support 1",
            ),
        )
        Toast.makeText(this, "Perintah ADB disalin ke clipboard", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun NeoFloatMainScreen(
    prefs: FloatingPrefs,
    appRepository: AppRepository,
    activityLifecycle: Lifecycle,
    shizukuStatus: ShizukuStatus,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermissionIfNeeded: () -> Unit,
    onConnectShizuku: () -> Unit,
    onCopyAdbCommand: () -> Unit,
    consumePendingStart: () -> Boolean,
    markPendingStart: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(prefs.load()) }
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var shizukuActionMsg by remember { mutableStateOf<String?>(null) }

    // Sinkronkan perubahan SharedPreferences (misal dari tombol Matikan di notifikasi).
    // Catatan: reload ini sengaja langsung (tanpa debounce) supaya slider tetap responsif;
    // layanan overlay yang di-debounce karena ia me-rebuild view.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            config = prefs.load()
        }
        prefs.registerListener(listener)
        onDispose { prefs.unregisterListener(listener) }
    }

    // Muat daftar aplikasi terinstal secara asinkron
    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            appRepository.loadLaunchableApps()
        }
        isLoadingApps = false
    }

    // Cek ulang izin overlay saat kembali dari Pengaturan sistem
    DisposableEffect(activityLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = Settings.canDrawOverlays(context)
                hasOverlayPermission = granted
                val current = prefs.load()
                config = current
                if (granted && consumePendingStart() && current.enabledPackages.isNotEmpty()) {
                    onRequestNotificationPermissionIfNeeded()
                    config = prefs.setServiceEnabled(true)
                    FloatingEdgeService.startService(context)
                    statusNotice = "Garis floating aktif di sisi ${current.edgeSide.label}!"
                } else if (granted && current.serviceDesiredEnabled && current.enabledPackages.isNotEmpty()) {
                    FloatingEdgeService.startService(context)
                }
            }
        }
        activityLifecycle.addObserver(observer)
        onDispose { activityLifecycle.removeObserver(observer) }
    }

    fun handleToggleService() {
        val current = prefs.load()
        if (current.serviceDesiredEnabled) {
            config = prefs.setServiceEnabled(false)
            FloatingEdgeService.stopService(context)
            statusNotice = "Floating bar dimatikan."
            return
        }

        // Aturan wajib: atur/pilih minimal 1 aplikasi dulu di aplikasi menu
        if (current.enabledPackages.isEmpty()) {
            selectedTab = 0
            statusNotice = "Atur & pilih minimal 1 aplikasi dulu di daftar bawah sebelum mengaktifkan Floating Bar!"
            return
        }

        if (!Settings.canDrawOverlays(context)) {
            markPendingStart()
            statusNotice = "Aktifkan izin 'Tampilkan di atas aplikasi lain' lalu kembali ke NeoFloat."
            onRequestOverlayPermission()
            return
        }

        onRequestNotificationPermissionIfNeeded()
        config = prefs.setServiceEnabled(true)
        FloatingEdgeService.startService(context)
        statusNotice = "Tombol garis floating aktif di tepi ${current.edgeSide.label}."
    }

    val isRunning = config.serviceDesiredEnabled && hasOverlayPermission && config.enabledPackages.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeoPalette.Cream)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header + Master Control Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "NEO FLOAT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        fontSize = 24.sp,
                        color = NeoPalette.Ink,
                    )
                    Text(
                        text = "EDGE LINE FLOATING LAUNCHER",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = NeoPalette.Muted,
                    )
                }
                NeoBadge(
                    text = if (config.serviceDesiredEnabled && hasOverlayPermission) "BAR ON" else "BAR OFF",
                    containerColor = if (config.serviceDesiredEnabled && hasOverlayPermission) {
                        NeoPalette.Lime
                    } else {
                        NeoPalette.Coral
                    },
                )
            }

            // Master Control Card
            NeoCard(
                containerColor = if (isRunning) NeoPalette.Yellow else NeoPalette.White,
                contentPadding = PaddingValues(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRunning) {
                                    "TOMBOL GARIS PINGGIR AKTIF"
                                } else if (config.enabledPackages.isEmpty()) {
                                    "LANGKAH 1: PILIH APLIKASI DULU"
                                } else {
                                    "AKTIFKAN FLOATING BAR"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = NeoPalette.Ink,
                            )
                            Text(
                                text = when {
                                    config.enabledPackages.isEmpty() ->
                                        "Belum ada aplikasi dipilih. Centang aplikasi di tab PILIH APP terlebih dahulu."
                                    !hasOverlayPermission ->
                                        "Butuh izin Overlay (Display over other apps) untuk garis tepi."
                                    isRunning ->
                                        "${config.enabledPackages.size} aplikasi siap • Ketuk garis di sisi ${config.edgeSide.label}."
                                    else ->
                                        "${config.enabledPackages.size} aplikasi siap • Ketuk switch untuk memunculkan garis."
                                },
                                fontSize = 11.sp,
                                color = NeoPalette.Ink,
                            )
                        }
                        NeoSquareToggle(
                            checked = isRunning,
                            onCheckedChange = ::handleToggleService,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!hasOverlayPermission) {
                            NeoButton(
                                text = "IZIN OVERLAY",
                                onClick = {
                                    markPendingStart()
                                    onRequestOverlayPermission()
                                },
                                containerColor = NeoPalette.Coral,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (isRunning) {
                            NeoButton(
                                text = "BUKA BAR SEKARANG",
                                onClick = { FloatingEdgeService.startService(context, openBarImmediately = true) },
                                containerColor = NeoPalette.Cyan,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (!statusNotice.isNullOrBlank()) {
                        val shape = RoundedCornerShape(3.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(NeoPalette.Cream)
                                .border(1.5.dp, NeoPalette.Ink, shape)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = statusNotice!!,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = NeoPalette.Ink,
                            )
                        }
                    }
                }
            }

            // Tab Bar Neobrutalism
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NeoTabButton(
                    title = "1. PILIH APP (${config.enabledPackages.size})",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                NeoTabButton(
                    title = "2. GARIS & MODE",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Tab Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .border(width = 2.5.dp, color = NeoPalette.Ink)
                .background(NeoPalette.WarmBg),
        ) {
            if (selectedTab == 0) {
                AppsTab(
                    installedApps = installedApps,
                    enabledPackages = config.enabledPackages,
                    isLoadingApps = isLoadingApps,
                    onTogglePackage = { pkg ->
                        val next = prefs.togglePackage(pkg)
                        config = next
                        if (next.enabledPackages.isEmpty() && next.serviceDesiredEnabled) {
                            config = prefs.setServiceEnabled(false)
                            FloatingEdgeService.stopService(context)
                            statusNotice = "Semua aplikasi dihapus; Floating Bar dimatikan sementara."
                        } else {
                            statusNotice = null
                        }
                    },
                    onMovePackage = { pkg, delta ->
                        config = prefs.movePackage(pkg, delta)
                    },
                    onClearAll = {
                        config = prefs.update { it.copy(enabledPackages = emptyList(), serviceDesiredEnabled = false) }
                        FloatingEdgeService.stopService(context)
                        statusNotice = "Daftar aplikasi dikosongkan. Pilih minimal 1 app untuk mengaktifkan bar."
                    },
                    onTestLaunchApp = { app ->
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                FreeformLauncher.launch(
                                    context = context,
                                    packageName = app.packageName,
                                    config = config,
                                    explicitComponent = app.componentName,
                                )
                            }
                            if (!outcome.success) {
                                Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                            } else if (outcome.methodUsed == "Normal") {
                                Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                )
            } else {
                SettingsTab(
                    config = config,
                    isBarRunning = isRunning,
                    shizukuStatus = shizukuStatus,
                    shizukuActionMessage = shizukuActionMsg,
                    onUpdateConfig = { transform ->
                        config = prefs.update(transform)
                    },
                    onPreviewBar = {
                        FloatingEdgeService.startService(context, openBarImmediately = true)
                    },
                    onConnectShizuku = onConnectShizuku,
                    onEnableFreeformViaShizuku = {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                ShizukuCommandRunner.enableFreeformFlags()
                            }
                            shizukuActionMsg = res.fold(
                                onSuccess = { it },
                                onFailure = { "Gagal: ${it.message}" },
                            )
                        }
                    },
                    onCopyAdbCommand = onCopyAdbCommand,
                )
            }
        }
    }
}

@Composable
private fun NeoTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) NeoPalette.Cyan else NeoPalette.White)
            .border(2.5.dp, NeoPalette.Ink, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            color = NeoPalette.Ink,
        )
    }
}
