package com.neofloat.floatingapps.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.neofloat.floatingapps.MainActivity
import com.neofloat.floatingapps.R
import com.neofloat.floatingapps.data.AppRepository
import com.neofloat.floatingapps.data.EdgeSide
import com.neofloat.floatingapps.data.FloatingConfig
import com.neofloat.floatingapps.data.FloatingPrefs
import com.neofloat.floatingapps.data.InstalledApp
import com.neofloat.floatingapps.data.LaunchMode
import com.neofloat.floatingapps.data.NeoColorsHex
import com.neofloat.floatingapps.launch.FreeformLauncher
import com.neofloat.floatingapps.shizuku.ShizukuCommandRunner
import java.util.concurrent.Executors
import kotlin.math.abs

class FloatingEdgeService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: FloatingPrefs
    private lateinit var appRepository: AppRepository

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var edgeHandleView: View? = null
    private var edgeLayoutParams: WindowManager.LayoutParams? = null
    private var sidebarRootView: View? = null
    private var cachedApps: List<InstalledApp> = emptyList()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        scheduleRefresh()
    }

    /** Debounce: slider di menu utama menulis prefs berkali-kali; jangan rebuild overlay tiap tick. */
    private val pendingRefresh = Runnable { refreshOverlayFromConfig() }

    private fun scheduleRefresh() {
        mainHandler.removeCallbacks(pendingRefresh)
        mainHandler.postDelayed(pendingRefresh, 180L)
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = FloatingPrefs(this)
        appRepository = AppRepository(this)
        prefs.registerListener(prefListener)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.setServiceEnabled(false)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_OPEN_BAR -> {
                startForegroundCompat()
                if (Settings.canDrawOverlays(this)) {
                    ensureEdgeHandle()
                    openSidebar()
                }
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            prefs.setServiceEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()
        ensureEdgeHandle()
        preloadEnabledApps()
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(pendingRefresh)
        prefs.unregisterListener(prefListener)
        removeSidebar()
        removeEdgeHandle()
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, FloatingEdgeService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val enabledCount = prefs.load().enabledPackages.size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_edge_notify)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText("$enabledCount app siap di Floating Bar. Tap garis di pinggir layar.")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.action_open_menu), openPending)
            .addAction(0, getString(R.string.action_stop_service), stopPending)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun preloadEnabledApps() {
        val packages = prefs.load().enabledPackages
        ioExecutor.execute {
            val resolved = appRepository.resolveEnabledApps(packages)
            mainHandler.post {
                val changed = resolved.map { it.packageName } != cachedApps.map { it.packageName }
                cachedApps = resolved
                // Segarkan panel yang sedang terbuka hanya bila isinya benar-benar berubah.
                if (changed && sidebarRootView != null) {
                    removeSidebar()
                    openSidebar()
                }
            }
        }
    }

    private fun refreshOverlayFromConfig() {
        val config = prefs.load()
        if (!config.serviceDesiredEnabled || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        updateNotification()
        removeEdgeHandle()
        ensureEdgeHandle()
        preloadEnabledApps()
    }

    private fun screenDimensions(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = windowManager.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            @Suppress("DEPRECATION")
            val p = Point().also { windowManager.defaultDisplay.getSize(it) }
            p.x to p.y
        }
    }

    private fun ensureEdgeHandle() {
        if (edgeHandleView != null) return
        val config = prefs.load()
        val (_, screenH) = screenDimensions()

        val widthPx = NeoDrawableFactory.dp(this, config.edgeWidthDp)
        val heightPx = NeoDrawableFactory.dp(this, config.edgeHeightDp)
        val hitPadPx = NeoDrawableFactory.dp(this, 8)
        val totalWidth = widthPx + hitPadPx

        val handleWrapper = FrameLayout(this).apply {
            alpha = config.edgeOpacityPercent / 100f
            isClickable = true
        }

        val lineBar = View(this).apply {
            val radii = if (config.edgeSide == EdgeSide.RIGHT) {
                floatArrayOf(
                    NeoDrawableFactory.dpF(context, 4f),
                    NeoDrawableFactory.dpF(context, 4f),
                    0f,
                    0f,
                    0f,
                    0f,
                    NeoDrawableFactory.dpF(context, 4f),
                    NeoDrawableFactory.dpF(context, 4f),
                )
            } else {
                floatArrayOf(
                    0f,
                    0f,
                    NeoDrawableFactory.dpF(context, 4f),
                    NeoDrawableFactory.dpF(context, 4f),
                    NeoDrawableFactory.dpF(context, 4f),
                    NeoDrawableFactory.dpF(context, 4f),
                    0f,
                    0f,
                )
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(config.edgeColorHex)
                setStroke(NeoDrawableFactory.dp(context, 2).coerceAtLeast(3), NeoColorsHex.INK)
                cornerRadii = radii
            }
        }

        val lineGravity = if (config.edgeSide == EdgeSide.RIGHT) Gravity.END else Gravity.START
        handleWrapper.addView(
            lineBar,
            FrameLayout.LayoutParams(widthPx, heightPx, lineGravity),
        )

        val gravity = if (config.edgeSide == EdgeSide.RIGHT) {
            Gravity.TOP or Gravity.END
        } else {
            Gravity.TOP or Gravity.START
        }

        val maxY = (screenH - heightPx).coerceAtLeast(0)
        val initialY = (screenH * config.edgeYFraction).toInt().coerceIn(0, maxY)

        val params = WindowManager.LayoutParams(
            totalWidth,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            x = 0
            y = initialY
        }

        attachEdgeTouchListener(handleWrapper, params, heightPx)
        edgeLayoutParams = params
        edgeHandleView = handleWrapper
        windowManager.addView(handleWrapper, params)
    }

    private fun attachEdgeTouchListener(
        view: View,
        params: WindowManager.LayoutParams,
        handleHeightPx: Int,
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialY = 0
        var initialTouchY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dy) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        val (_, screenH) = screenDimensions()
                        val maxY = (screenH - handleHeightPx).coerceAtLeast(0)
                        params.y = (initialY + dy).coerceIn(0, maxY)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val (_, screenH) = screenDimensions()
                        if (screenH > 0) {
                            prefs.setEdgeYFraction(params.y.toFloat() / screenH.toFloat())
                        }
                    } else {
                        toggleSidebar()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun removeEdgeHandle() {
        edgeHandleView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        edgeHandleView = null
        edgeLayoutParams = null
    }

    private fun toggleSidebar() {
        if (sidebarRootView != null) {
            removeSidebar()
        } else {
            openSidebar()
        }
    }

    private fun openSidebar() {
        if (sidebarRootView != null) return

        val config = prefs.load()
        // Pakai cache hasil preload supaya panel bisa dibuka tanpa query PackageManager
        // di main thread (ini yang membuat buka/tutup panel terasa berat).
        val apps = cachedApps
        if (apps.isEmpty()) {
            preloadEnabledApps()
        }

        val backdrop = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    removeSidebar()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(0x45000000)
            isFocusableInTouchMode = true
            requestFocus()
            setOnClickListener { removeSidebar() }
        }

        val (_, screenH) = screenDimensions()
        val maxPanelHeight = (screenH * (config.sidebarMaxHeightPercent / 100f)).toInt()
            .coerceAtLeast(NeoDrawableFactory.dp(this, 220))
        val maxScrollHeight = (maxPanelHeight - NeoDrawableFactory.dp(this, 118))
            .coerceAtLeast(NeoDrawableFactory.dp(this, 96))

        val panel = buildSidebarPanel(
            config = config,
            apps = apps,
            maxScrollHeightPx = maxScrollHeight,
            showLoading = apps.isEmpty() && config.enabledPackages.isNotEmpty(),
        )
        val shadowWrapped = NeoDrawableFactory.wrapWithHardShadow(this, panel, shadowOffsetDp = 6, radiusDp = 4f)
        shadowWrapped.setOnClickListener { /* Konsumsi tap di dalam panel agar backdrop tidak menutup. */ }

        val panelWidthPx = NeoDrawableFactory.dp(this, config.sidebarWidthDp)

        val panelGravity = if (config.edgeSide == EdgeSide.RIGHT) {
            Gravity.CENTER_VERTICAL or Gravity.END
        } else {
            Gravity.CENTER_VERTICAL or Gravity.START
        }

        val panelParams = FrameLayout.LayoutParams(
            panelWidthPx,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            panelGravity,
        ).apply {
            val sideMargin = NeoDrawableFactory.dp(this@FloatingEdgeService, 10)
            leftMargin = sideMargin
            rightMargin = sideMargin
        }

        backdrop.addView(shadowWrapped, panelParams)

        val windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )

        sidebarRootView = backdrop
        edgeHandleView?.visibility = View.INVISIBLE
        windowManager.addView(backdrop, windowParams)
    }

    private fun removeSidebar() {
        sidebarRootView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        sidebarRootView = null
        edgeHandleView?.visibility = View.VISIBLE
    }

    private fun buildSidebarPanel(
        config: FloatingConfig,
        apps: List<InstalledApp>,
        maxScrollHeightPx: Int,
        showLoading: Boolean = false,
    ): LinearLayout {
        val pad12 = NeoDrawableFactory.dp(this, 12)
        val pad10 = NeoDrawableFactory.dp(this, 10)
        val pad8 = NeoDrawableFactory.dp(this, 8)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NeoDrawableFactory.borderedBox(
                context = this@FloatingEdgeService,
                fillColor = NeoColorsHex.CREAM,
                strokeDp = 3f,
                radiusDp = 4f,
            )
        }

        // Header bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad12, pad10, pad10, pad10)
            background = NeoDrawableFactory.borderedBox(
                context = this@FloatingEdgeService,
                fillColor = config.edgeColorHex,
                strokeDp = 0f,
                radiusDp = 0f,
            )
        }

        val headerTitleColor = if (config.edgeColorHex == NeoColorsHex.INK) Color.WHITE else NeoColorsHex.INK
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleText = TextView(this).apply {
            text = "NEO FLOAT"
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(headerTitleColor)
        }
        val modeLabel = when (config.launchMode) {
            LaunchMode.AUTO -> if (ShizukuCommandRunner.isReady()) "MODE: SHIZUKU" else "MODE: FREEFORM"
            LaunchMode.FREEFORM -> "MODE: FREEFORM"
            LaunchMode.SHIZUKU -> "MODE: SHIZUKU"
        }
        val subtitleText = TextView(this).apply {
            text = "$modeLabel • ${apps.size} APP"
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(headerTitleColor)
        }
        titleCol.addView(titleText)
        titleCol.addView(subtitleText)

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NeoColorsHex.INK)
            background = NeoDrawableFactory.rippleBox(
                context = this@FloatingEdgeService,
                fillColor = NeoColorsHex.CREAM,
                strokeDp = 2f,
                radiusDp = 3f,
            )
            setOnClickListener { removeSidebar() }
        }
        val closeSize = NeoDrawableFactory.dp(this, 30)
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(closeBtn, LinearLayout.LayoutParams(closeSize, closeSize))

        val dividerTop = View(this).apply { setBackgroundColor(NeoColorsHex.INK) }
        panel.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(dividerTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, NeoDrawableFactory.dp(this, 3)))

        // App list area (wrap_content jika app sedikit, scroll otomatis jika melebihi maxScrollHeightPx)
        val scrollView = MaxHeightScrollView(this, maxScrollHeightPx).apply {
            isVerticalScrollBarEnabled = true
        }
        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad10, pad10, pad10, pad10)
        }

        if (apps.isEmpty()) {
            val emptyBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad12, pad12, pad12, pad12)
                background = NeoDrawableFactory.borderedBox(
                    context = this@FloatingEdgeService,
                    fillColor = NeoColorsHex.YELLOW,
                    strokeDp = 2f,
                    radiusDp = 4f,
                )
            }
            val emptyTitle = TextView(this).apply {
                text = if (showLoading) "MEMUAT APLIKASI..." else "BELUM ADA APP DIPILIH"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(NeoColorsHex.INK)
            }
            val emptyDesc = TextView(this).apply {
                text = if (showLoading) {
                    "Daftar aplikasi sedang disiapkan, coba buka lagi sebentar."
                } else {
                    "Atur dulu aplikasi yang mau di-floating di menu utama NeoFloat."
                }
                textSize = 11f
                setTextColor(NeoColorsHex.INK)
                setPadding(0, NeoDrawableFactory.dp(this@FloatingEdgeService, 4), 0, 0)
            }
            emptyBox.addView(emptyTitle)
            emptyBox.addView(emptyDesc)
            listContainer.addView(emptyBox)
        } else {
            apps.forEachIndexed { index, app ->
                val row = buildAppRow(app, config)
                val rowParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (index < apps.lastIndex) bottomMargin = pad8
                }
                listContainer.addView(row, rowParams)
            }
        }

        scrollView.addView(listContainer)
        panel.addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Footer
        val dividerBottom = View(this).apply { setBackgroundColor(NeoColorsHex.INK) }
        panel.addView(dividerBottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, NeoDrawableFactory.dp(this, 3)))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad10, pad8, pad10, pad10)
        }
        val manageBtn = TextView(this).apply {
            text = "ATUR APP"
            textSize = 12f
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(NeoColorsHex.INK)
            setPadding(pad8, pad8, pad8, pad8)
            background = NeoDrawableFactory.rippleBox(
                context = this@FloatingEdgeService,
                fillColor = NeoColorsHex.LIME,
                strokeDp = 2f,
                radiusDp = 4f,
            )
            setOnClickListener {
                removeSidebar()
                val intent = Intent(this@FloatingEdgeService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(intent)
            }
        }
        footer.addView(manageBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(footer)

        return panel
    }

    private fun buildAppRow(app: InstalledApp, config: FloatingConfig): LinearLayout {
        val density = config.sidebarDensity
        val rowPad = NeoDrawableFactory.dp(this, density.rowPadDp)
        val iconSize = NeoDrawableFactory.dp(this, density.iconDp)
        val gap = NeoDrawableFactory.dp(this, 8)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(rowPad, rowPad, rowPad, rowPad)
            background = NeoDrawableFactory.rippleBox(
                context = this@FloatingEdgeService,
                fillColor = Color.WHITE,
                strokeDp = 2f,
                radiusDp = 4f,
            )
            setOnClickListener {
                launchAppFromSidebar(app, config)
            }
        }

        val iconFrame = FrameLayout(this).apply {
            val innerPad = NeoDrawableFactory.dp(this@FloatingEdgeService, 3)
            setPadding(innerPad, innerPad, innerPad, innerPad)
            background = NeoDrawableFactory.borderedBox(
                context = this@FloatingEdgeService,
                fillColor = NeoColorsHex.CREAM,
                strokeDp = 1.5f,
                radiusDp = 3f,
            )
        }
        val iconView = ImageView(this).apply {
            val bmp = app.iconBitmap
            if (bmp != null) {
                setImageBitmap(bmp)
            } else {
                setImageDrawable(app.icon)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        iconFrame.addView(iconView, FrameLayout.LayoutParams(iconSize, iconSize))

        val labelView = TextView(this).apply {
            text = app.label
            textSize = density.textSp
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NeoColorsHex.INK)
            setPadding(gap, 0, gap, 0)
        }

        val launchTag = TextView(this).apply {
            text = "↗"
            textSize = density.textSp
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NeoColorsHex.INK)
            background = NeoDrawableFactory.borderedBox(
                context = this@FloatingEdgeService,
                fillColor = NeoColorsHex.CYAN,
                strokeDp = 1.5f,
                radiusDp = 3f,
            )
        }
        val badgeSize = NeoDrawableFactory.dp(this, (density.iconDp * 0.76f).toInt().coerceIn(22, 30))

        row.addView(iconFrame)
        row.addView(labelView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(launchTag, LinearLayout.LayoutParams(badgeSize, badgeSize))
        return row
    }

    private fun launchAppFromSidebar(app: InstalledApp, config: FloatingConfig) {
        removeSidebar()
        ioExecutor.execute {
            val outcome = FreeformLauncher.launch(
                context = this,
                packageName = app.packageName,
                config = config,
                explicitComponent = app.componentName,
            )
            if (!outcome.success) {
                mainHandler.post {
                    Toast.makeText(this, outcome.message, Toast.LENGTH_LONG).show()
                }
            } else if (outcome.methodUsed == "Normal") {
                mainHandler.post {
                    Toast.makeText(this, outcome.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private class MaxHeightScrollView(
        context: Context,
        private val maxHeightPx: Int,
    ) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val cappedSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, cappedSpec)
        }
    }

    companion object {
        private const val CHANNEL_ID = "neofloat_edge_channel"
        private const val NOTIFICATION_ID = 4041

        const val ACTION_START = "com.neofloat.floatingapps.action.START"
        const val ACTION_STOP = "com.neofloat.floatingapps.action.STOP"
        const val ACTION_OPEN_BAR = "com.neofloat.floatingapps.action.OPEN_BAR"

        fun startService(context: Context, openBarImmediately: Boolean = false) {
            val intent = Intent(context, FloatingEdgeService::class.java).apply {
                action = if (openBarImmediately) ACTION_OPEN_BAR else ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            context.stopService(Intent(context, FloatingEdgeService::class.java))
        }
    }
}
