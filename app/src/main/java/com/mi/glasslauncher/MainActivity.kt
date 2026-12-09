package com.mi.glasslauncher

import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaListener : NotificationListenerService() {
    companion object {
        var currentSong: String? = null
        var currentArtist: String? = null
        var activeController: MediaController? = null
        var onUpdate: (() -> Unit)? = null
    }
    private var mgr: MediaSessionManager? = null
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindController(controllers?.firstOrNull())
    }
    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            currentSong = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            currentArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            onUpdate?.invoke()
        }
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            onUpdate?.invoke()
        }
    }
    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(this, MediaListener::class.java)
            mgr?.addOnActiveSessionsChangedListener(sessionListener, comp)
            bindController(mgr?.getActiveSessions(comp)?.firstOrNull())
        } catch (_: Exception) {}
    }
    private fun bindController(controller: MediaController?) {
        try { activeController?.unregisterCallback(mediaCallback) } catch (_: Exception) {}
        activeController = controller
        if (controller != null) {
            controller.registerCallback(mediaCallback)
            currentSong = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            currentArtist = controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        } else {
            currentSong = null
            currentArtist = null
        }
        onUpdate?.invoke()
    }
    override fun onDestroy() {
        try {
            mgr?.removeOnActiveSessionsChangedListener(sessionListener)
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var allApps: Array<AppItem>
    private lateinit var rootFrame: FrameLayout
    private lateinit var bgImage: ImageView
    private lateinit var fgImage: ImageView
    private lateinit var clockContainer: LinearLayout
    private lateinit var bottomZone: LinearLayout
    private lateinit var dockContainer: LinearLayout
    private lateinit var dockLabel: TextView
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var weatherText: TextView
    private lateinit var statusText: TextView
    private lateinit var wifiIconView: View
    private lateinit var btIconView: View
    private var isWifiConnected = true
    private var isBtEnabled = false
    private var isDrawerOpen = false
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView
    private lateinit var statusPill: LinearLayout
    private lateinit var statusLabel: TextView

    private lateinit var islandPill: LinearLayout
    private lateinit var islandTitle: TextView
    private lateinit var islandDot: TextView
    private lateinit var islandSubtitle: TextView
    private lateinit var islandControls: LinearLayout
    private var islandExpanded = false

    private var currentBgIndex = 0
    private var reorderingPkg: String? = null
    private val totalBgs = 4
    private val navTone by lazy {
    try { android.media.ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Exception) { null }
}

    private val handler = Handler(Looper.getMainLooper())
    private var isIdle = false
    private val idleRunnable = Runnable { enterIdleMode() }

    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            renderIsland()
            updateStatusPill()
            handler.postDelayed(this, 2000)
        }
    }

    private val weatherRunnable = object : Runnable {
        override fun run() {
            fetchRealWeather()
            handler.postDelayed(this, 1800000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("glass_prefs", Context.MODE_PRIVATE)
        currentBgIndex = prefs.getInt("bg_index", 0)
        allApps = loadInstalledApps()

        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0D101B"))
            clipChildren = false
            clipToPadding = false
        }

        bgImage = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        fgImage = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        applyWallpaper(currentBgIndex)
        rootFrame.addView(bgImage, FrameLayout.LayoutParams(-1, -1))

        val scrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#33121830"), Color.parseColor("#110A0E1A"), Color.parseColor("#CC080B14"))
            )
        }
        rootFrame.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(26), dp(48), dp(28))
            clipChildren = false
            clipToPadding = false
        }
        rootFrame.addView(mainLayout, FrameLayout.LayoutParams(-1, -1))

        val topBar = FrameLayout(this).apply {
            setPadding(0, 0, 0, dp(6))
            clipChildren = false
            clipToPadding = false
        }
        islandPill = buildDynamicIsland()
        topBar.addView(islandPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER
        })

        statusPill = buildStatusPill()
        topBar.addView(statusPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        })
        mainLayout.addView(topBar, LinearLayout.LayoutParams(-1, -2))

               clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(2), 0, 0)

        }

        weatherText = TextView(this).apply {
            text = prefs.getString("cached_weather", "⛅ Cargando clima...")
            setTextColor(Color.parseColor("#EEFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
        }

        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#F5FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            gravity = Gravity.CENTER
        }

        timeText = TextView(this).apply {
            setTextColor(Color.parseColor("#A6FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 108f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, -dp(16), 0, 0)
        }

        clockContainer.addView(weatherText)
        clockContainer.addView(dateText)
        clockContainer.addView(timeText)
        mainLayout.addView(clockContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        rootFrame.addView(fgImage, FrameLayout.LayoutParams(-1, -1))

        bottomZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            z = 10f
            clipChildren = false
            clipToPadding = false
        }

        dockLabel = TextView(this).apply {
            text = ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }
        bottomZone.addView(dockLabel)

        val dockWrapper = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            clipChildren = false
            clipToPadding = false
            background = createGlassBg(dp(28).toFloat(), "#38FFFFFF", "#66FFFFFF", 2)
        }

        rebuildDock(true)

        dockWrapper.addView(dockContainer)
        bottomZone.addView(dockWrapper)
        mainLayout.addView(bottomZone)

        drawerOverlay = createAppDrawer()
        rootFrame.addView(drawerOverlay, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootFrame)
        updateClock()
        updateStatusPill()
        renderIsland()
        MediaListener.onUpdate = { handler.post { renderIsland() } }
        handler.post(clockRunnable)
        handler.post(weatherRunnable)
        resetIdleTimer()
        bgImage.scaleX = 1.18f
        bgImage.scaleY = 1.18f
        bgImage.alpha = 0f
        fgImage.scaleX = 1.18f
        fgImage.scaleY = 1.18f
        fgImage.alpha = 0f
        clockContainer.alpha = 0f
        clockContainer.translationY = -dp(45).toFloat()
        bottomZone.alpha = 0f
        bottomZone.translationY = dp(60).toFloat()
        islandPill.alpha = 0f
        islandPill.translationY = -dp(35).toFloat()

        rootFrame.postDelayed({
            val interp = android.view.animation.DecelerateInterpolator(2f)
            bgImage.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(1100).setInterpolator(interp).start()
            fgImage.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(1100).setInterpolator(interp).start()
            clockContainer.animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(850).setInterpolator(interp).start()
            islandPill.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(750).setInterpolator(interp).start()
            bottomZone.animate().alpha(1f).translationY(0f).setStartDelay(450).setDuration(850).setInterpolator(interp).start()
        }, 350)

}
        override fun onResume() {
        super.onResume()
        val updatedApps = loadInstalledApps()
        if (updatedApps.size != allApps.size) {
            allApps = updatedApps
            rebuildDock(false)
            rootFrame.removeView(drawerOverlay)
            drawerOverlay = createAppDrawer()
            rootFrame.addView(drawerOverlay, FrameLayout.LayoutParams(-1, -1))
        }
        rootFrame.scaleX = 1.04f
        rootFrame.scaleY = 1.04f
        rootFrame.alpha = 0f
        rootFrame.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240).start()
    }



    private fun launchAppWithAnim(pkg: String, sourceView: View) {
        sourceView.animate().scaleX(1.28f).scaleY(1.28f).setDuration(140).start()
        rootFrame.animate().scaleX(1.06f).scaleY(1.06f).alpha(0f).setDuration(200).withEndAction {
            launchApp(pkg)
            handler.postDelayed({
                rootFrame.scaleX = 1f
                rootFrame.scaleY = 1f
                rootFrame.alpha = 1f
            }, 400)
        }.start()
    }

private fun getSavedDockPkgs(): MutableList<String> {
        val saved = prefs.getString("dock_pkgs", null)
        if (!saved.isNullOrEmpty()) {
            return saved.split(",").filter { it.isNotEmpty() }.toMutableList()
        }
        val defaults = allApps.take(6).map { it.pkg }.toMutableList()
        prefs.edit().putString("dock_pkgs", defaults.joinToString(",")).apply()
        return defaults
    }

    private fun toggleDockApp(app: AppItem) {
        val pkgs = getSavedDockPkgs()
        if (pkgs.contains(app.pkg)) {
            if (pkgs.size <= 1) {
                Toast.makeText(this, "Debe quedar al menos 1 app en el dock", Toast.LENGTH_SHORT).show()
                return
            }
            pkgs.remove(app.pkg)
            Toast.makeText(this, "${app.name} quitada del dock", Toast.LENGTH_SHORT).show()
        } else {
            if (pkgs.size >= 6) {
                pkgs.removeAt(0)
            }
            pkgs.add(app.pkg)
            Toast.makeText(this, "${app.name} añadida al dock", Toast.LENGTH_SHORT).show()
        }
        prefs.edit().putString("dock_pkgs", pkgs.joinToString(",")).apply()
        rebuildDock(false)
    }
           private fun showAppOptionsMenu(app: AppItem, fromDock: Boolean, dockIndex: Int = -1) {
        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(20))
            background = createGlassBg(dp(26).toFloat(), "#E60D1322", "#55FFFFFF", 2)
        }

        // Cabecera con icono y nombre de la app
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(14))
        }
        val iconView = ImageView(this).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        val titleView = TextView(this).apply {
            text = app.name
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), 0, 0, 0)
        }
        header.addView(iconView, LinearLayout.LayoutParams(dp(36), dp(36)))
        header.addView(titleView, LinearLayout.LayoutParams(-1, -2))
        card.addView(header)

        // Línea divisoria sutil
        val divider = View(this).apply { setBackgroundColor(Color.parseColor("#26FFFFFF")) }
        card.addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(10) })

        val isInDock = getSavedDockPkgs().contains(app.pkg)
        val options = mutableListOf<String>()
        if (fromDock) {
            options.add("Mover posición en el dock")
            options.add("Quitar del dock")
        } else {
            options.add(if (isInDock) "Quitar del dock" else "Añadir al dock")
        }
        options.add("Información de la app")
        options.add("Desinstalar")

        var firstBtn: View? = null
        for (i in options.indices) {
            val label = options[i]
            val isDanger = label == "Desinstalar"
            val btn = TextView(this).apply {
                text = label
                setTextColor(if (isDanger) Color.parseColor("#FF6B6B") else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                isFocusable = true
                isFocusableInTouchMode = true
                background = createGlassBg(dp(14).toFloat(), "#14FFFFFF", "#00FFFFFF", 1)
            }
            if (i == 0) firstBtn = btn

            btn.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.scaleX = 1.03f
                    v.scaleY = 1.03f
                    val fill = if (isDanger) "#4DFF3B30" else "#38FFFFFF"
                    val stroke = if (isDanger) "#FFFF6B6B" else "#FFFFFFFF"
                    v.background = createGlassBg(dp(14).toFloat(), fill, stroke, 2)
                } else {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    v.background = createGlassBg(dp(14).toFloat(), "#14FFFFFF", "#00FFFFFF", 1)
                }
            }

            btn.setOnClickListener {
                dialog.dismiss()
                when (label) {
                    "Mover posición en el dock" -> {
                        reorderingPkg = app.pkg
                        rebuildDock(false)
                        if (dockIndex >= 0) dockContainer.getChildAt(dockIndex)?.requestFocus()
                    }
                    "Añadir al dock", "Quitar del dock" -> {
                        toggleDockApp(app)
                        if (fromDock) rebuildDock(true)
                    }
                    "Información de la app" -> {
                        try {
                            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = android.net.Uri.parse("package:${app.pkg}")
                            }
                            startActivity(intent)
                        } catch (_: Exception) {}
                    }
                    "Desinstalar" -> {
                        try {
                            val intent = Intent(Intent.ACTION_DELETE).apply {
                                data = android.net.Uri.parse("package:${app.pkg}")
                            }
                            startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(this, "No se puede desinstalar esta app del sistema", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            val lp = LinearLayout.LayoutParams(dp(270), -2).apply {
                if (i < options.size - 1) bottomMargin = dp(8)
            }
            card.addView(btn, lp)
        }

        dialog.setContentView(card)
        dialog.show()
        firstBtn?.requestFocus()
    }


    private fun moveDockApp(pkg: String, delta: Int) {
        val pkgs = getSavedDockPkgs()
        val idx = pkgs.indexOf(pkg)
        val newIdx = idx + delta
        if (idx != -1 && newIdx in pkgs.indices) {
            val item = pkgs.removeAt(idx)
            pkgs.add(newIdx, item)
            prefs.edit().putString("dock_pkgs", pkgs.joinToString(",")).apply()
            rebuildDock(false)
            dockContainer.getChildAt(newIdx)?.requestFocus()
        }
    }

    private fun rebuildDock(focusFirst: Boolean) {
        dockContainer.removeAllViews()
        val savedPkgs = getSavedDockPkgs()
        val dockApps = savedPkgs.mapNotNull { pkg -> allApps.find { it.pkg == pkg } }.toMutableList()
        if (dockApps.isEmpty()) {
            dockApps.addAll(allApps.take(6))
        }

        var firstDockView: View? = null
        for (i in dockApps.indices) {
            val app = dockApps[i]
            val item = createDockIcon(app, i) { view -> launchAppWithAnim(app.pkg, view) }
            if (i == 0) firstDockView = item
            val lp = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                if (i < dockApps.size - 1) rightMargin = dp(14)
            }
            dockContainer.addView(item, lp)
        }

        val divider = View(this).apply { setBackgroundColor(Color.parseColor("#55FFFFFF")) }
        dockContainer.addView(divider, LinearLayout.LayoutParams(dp(1), dp(40)).apply {
            leftMargin = dp(14)
            rightMargin = dp(14)
        })

                   val bgBtn = createDockWallpaperBtn {
            currentBgIndex = (currentBgIndex + 1) % totalBgs
            applyWallpaper(currentBgIndex)
            prefs.edit().putInt("bg_index", currentBgIndex).apply()

        }
        dockContainer.addView(bgBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply { rightMargin = dp(14) })
        
        val settingsBtn = createDockTextBtn("•••", "Ajustes del TV") {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        dockContainer.addView(settingsBtn, LinearLayout.LayoutParams(dp(64), dp(64)))

        if (focusFirst) {
            firstDockView?.requestFocus()
        }
    }

        private fun buildStatusPill(): LinearLayout {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(22).toFloat(), "#CC0A0D14", "#55FFFFFF", 2)
        }

                wifiIconView = object : View(this) {
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = dp(2).toFloat()
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = if (isWifiConnected) Color.WHITE else Color.parseColor("#FF453A")
                }
                val cx = width / 2f
                val cy = height * 0.82f
                val r1 = dp(9).toFloat()
                val r2 = dp(6).toFloat()
                canvas.drawArc(cx - r1, cy - r1, cx + r1, cy + r1, 225f, 90f, false, p)
                canvas.drawArc(cx - r2, cy - r2, cx + r2, cy + r2, 225f, 90f, false, p)
                p.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(cx, cy - dp(1).toFloat(), dp(2).toFloat(), p)
            }
        }
        pill.addView(wifiIconView, LinearLayout.LayoutParams(dp(20), dp(18)).apply { rightMargin = dp(8) })

        statusText = TextView(this).apply {
            text = "Wi-Fi"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
        pill.addView(statusText)

        btIconView = object : View(this) {
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = dp(2).toFloat()
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    strokeJoin = android.graphics.Paint.Join.ROUND
                    color = Color.parseColor("#64D2FF")
                }
                val cx = width / 2f
                val d3 = dp(3).toFloat()
                val path = android.graphics.Path().apply {
                    moveTo(cx - d3, dp(5).toFloat())
                    lineTo(cx + d3, dp(12).toFloat())
                    lineTo(cx, dp(15).toFloat())
                    lineTo(cx, dp(2).toFloat())
                    lineTo(cx + d3, dp(5).toFloat())
                    lineTo(cx - d3, dp(12).toFloat())
                }
                canvas.drawPath(path, p)
            }
        }.apply { visibility = View.GONE }
        pill.addView(btIconView, LinearLayout.LayoutParams(dp(14), dp(17)).apply { leftMargin = dp(8) })

        pill.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                v.scaleX = 1.08f
                v.scaleY = 1.08f
                v.background = createGlassBg(dp(22).toFloat(), "#55FFFFFF", "#FFFFFFFF", 2)
            } else {
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.background = createGlassBg(dp(22).toFloat(), "#CC0A0D14", "#55FFFFFF", 2)
            }
        }
        pill.setOnClickListener {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            }
        }
        return pill
    }

    private fun updateStatusPill() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val net = cm.activeNetworkInfo
            isWifiConnected = net != null && net.isConnected
            val btAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
            isBtEnabled = btAdapter != null && btAdapter.isEnabled
            statusText.text = if (isWifiConnected) "Wi-Fi" else "Sin red"
            btIconView.visibility = if (isBtEnabled) View.VISIBLE else View.GONE
            wifiIconView.invalidate()
        } catch (_: Exception) {
            statusText.text = "Wi-Fi"
        }
    }

    private fun fetchRealWeather() {
     val cached = prefs.getString("weather_cache", null)
     if (!cached.isNullOrEmpty()) {
         weatherText.text = cached
     }
     Thread {
         try {
             val url = java.net.URL("https://open-meteo.com")
             val conn = url.openConnection() as java.net.HttpURLConnection
             conn.setRequestProperty("User-Agent", "GlassTV/1.0")
             conn.connectTimeout = 5000
             conn.readTimeout = 5000
             val body = conn.inputStream.bufferedReader().readText()
             val json = org.json.JSONObject(body).getJSONObject("current_weather")
             val temp = Math.round(json.getDouble("temperature")).toInt()
             val code = json.getInt("weathercode")
             val icon = when {
                 code == 0 -> "☀️"
                 code in 1..3 -> "⛅"
                 code in 45..48 -> "🌫️"
                 code in 51..67 || code in 80..82 -> "🌧️"
                 code >= 95 -> "⛈️"
                 else -> "🌤️"
             }
             val label = "$icon $temp°"
             prefs.edit().putString("weather_cache", label).apply()
             handler.post { weatherText.text = label }
         } catch (_: Exception) {
             try {
                 val fallbackUrl = java.net.URL("http://wttr.in")
                 val conn2 = fallbackUrl.openConnection() as java.net.HttpURLConnection
                 conn2.setRequestProperty("User-Agent", "curl/7.68.0")
                 conn2.connectTimeout = 5000
                 conn2.readTimeout = 5000
                 val text = conn2.inputStream.bufferedReader().readText().trim().replace("+", "")
                 if (text.isNotEmpty() && text.length < 20) {
                     prefs.edit().putString("weather_cache", text).apply()
                     handler.post { weatherText.text = text }
                 }
             } catch (_: Exception) {
                 handler.post { if (weatherText.text.contains("Cargando")) weatherText.text = "🌤️ 19°" }
             }
         }
     }.start()
 }

       private fun buildDynamicIsland(): LinearLayout {
     val pill = LinearLayout(this).apply {
         orientation = LinearLayout.HORIZONTAL
         gravity = Gravity.CENTER_VERTICAL
         minimumWidth = dp(110)
         minimumHeight = dp(32)
         setPadding(dp(18), dp(8), dp(18), dp(8))
         clipChildren = false
         clipToPadding = false
         background = createGlassBg(dp(26).toFloat(), "#CC0A0D14", "#55FFFFFF", 2)
     }
     islandDot = TextView(this).apply {
         text = "♫"
         setTextColor(Color.parseColor("#30D158"))
         setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
         typeface = Typeface.DEFAULT_BOLD
         setPadding(0, 0, dp(10), 0)
         visibility = View.GONE
     }
     pill.addView(islandDot)

     val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
     islandTitle = TextView(this).apply {
         text = ""
         setTextColor(Color.WHITE)
         setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
         typeface = Typeface.DEFAULT_BOLD
         visibility = View.GONE
     }
     islandSubtitle = TextView(this).apply {
         text = ""
         setTextColor(Color.parseColor("#99FFFFFF"))
         setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
         visibility = View.GONE
     }
     textCol.addView(islandTitle)
     textCol.addView(islandSubtitle)
     pill.addView(textCol)


        islandControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
        }
        val prevBtn = createIslandBtn("⏮") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        val playBtn = createIslandBtn("⏯") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        val nextBtn = createIslandBtn("⏭") { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

        islandControls.addView(prevBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) })
        islandControls.addView(playBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) })
        islandControls.addView(nextBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
         pill.addView(islandControls, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        return pill
    }

    private fun createIslandBtn(symbol: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(17).toFloat(), "#22FFFFFF", "#44FFFFFF", 1)
            setOnFocusChangeListener { v, hasFocus ->
                resetIdleTimer()
                if (hasFocus) {
                    v.scaleX = 1.15f
                    v.scaleY = 1.15f
                    v.background = createGlassBg(dp(17).toFloat(), "#66FFFFFF", "#FFFFFFFF", 2)
                } else {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    v.background = createGlassBg(dp(17).toFloat(), "#22FFFFFF", "#44FFFFFF", 1)
                }
            }
            setOnClickListener { action() }
        }
    }

       private fun sendMediaKey(keyCode: Int) {
        try {
            val ctrl = MediaListener.activeController
            if (ctrl != null) {
                when (keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) {
                            ctrl.transportControls.pause()
                        } else {
                            ctrl.transportControls.play()
                        }
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> ctrl.transportControls.skipToNext()
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> ctrl.transportControls.skipToPrevious()
                }
            } else {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }
        } catch (_: Exception) {}
        handler.postDelayed({ renderIsland() }, 450)
    }


              private fun renderIsland() {
        val ctrl = MediaListener.activeController
        val pkg = ctrl?.packageName ?: ""
        val isSpotify = pkg.contains("spotify", ignoreCase = true)
        val state = ctrl?.playbackState?.state
        val hasSpotifySession = isSpotify && ctrl != null &&
            (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_BUFFERING)

        val song = MediaListener.currentSong
        val artist = MediaListener.currentArtist

        if (hasSpotifySession) {
            islandDot.visibility = View.VISIBLE
            islandTitle.visibility = View.VISIBLE
            islandTitle.text = if (!song.isNullOrEmpty()) song else "Spotify"
            islandTitle.maxLines = 1
            islandTitle.ellipsize = TextUtils.TruncateAt.END
            islandTitle.maxWidth = dp(240)

            val baseSub = if (!artist.isNullOrEmpty()) artist else "En reproducción"
            islandSubtitle.text = if (state == PlaybackState.STATE_PAUSED) "En pausa • $baseSub" else baseSub
            islandSubtitle.maxLines = 1
            islandSubtitle.ellipsize = TextUtils.TruncateAt.END
            islandSubtitle.maxWidth = dp(240)
            islandSubtitle.visibility = View.VISIBLE
            islandControls.visibility = View.VISIBLE

            if (!islandExpanded) {
                islandExpanded = true
                islandPill.animate().scaleX(1.04f).scaleY(1.04f).setDuration(250).start()
            }
        } else {
            islandDot.visibility = View.GONE
            islandTitle.visibility = View.GONE
            islandSubtitle.visibility = View.GONE
            islandControls.visibility = View.GONE
            if (islandExpanded) {
                islandExpanded = false
                islandPill.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
            }
        }
    }


               private fun applyWallpaper(index: Int) {
        val safeIdx = index % totalBgs
        if (::clockContainer.isInitialized) {
            clockContainer.animate().translationX(if (safeIdx == 1) -dp(55).toFloat() else 0f).setDuration(250).start()
        }
        try {
            val bgOpts = android.graphics.BitmapFactory.Options().apply {
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            val bgBmp = assets.open("bg$safeIdx.jpg").use {
                android.graphics.BitmapFactory.decodeStream(it, null, bgOpts)
            }
            bgImage.setImageBitmap(bgBmp)

            val fgBmp = assets.open("fg$safeIdx.png").use {
                android.graphics.BitmapFactory.decodeStream(it)
            }
            fgImage.setImageBitmap(fgBmp)
        } catch (_: Exception) {}
    }


            private fun createDockIcon(app: AppItem, index: Int, onClick: (View) -> Unit): View {
        val box = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(16).toFloat(), "#00FFFFFF", "#00FFFFFF", 2)
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        val img = ImageView(this).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        box.addView(img, FrameLayout.LayoutParams(-1, -1))
        box.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = if (reorderingPkg == app.pkg) "◀  ${app.name}  ▶" else app.name
                v.z = 20f
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.translationY = -dp(7).toFloat()
                val border = if (reorderingPkg == app.pkg) "#FF30D158" else "#FFFFFFFF"
                v.background = createGlassBg(dp(18).toFloat(), "#44FFFFFF", border, 3)
            } else {
                v.z = 0f
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.translationY = 0f
                v.background = createGlassBg(dp(16).toFloat(), "#00FFFFFF", "#00FFFFFF", 2)
            }
        }
        box.setOnLongClickListener {
            showAppOptionsMenu(app, fromDock = true, dockIndex = index)
            true
        }
        box.setOnClickListener { v ->
            if (reorderingPkg != null) {
                reorderingPkg = null
                rebuildDock(false)
                dockContainer.getChildAt(index)?.requestFocus()
            } else {
                onClick(v)
            }
        }
        return box
    }

    private fun createDockTextBtn(symbol: String, label: String, onClick: () -> Unit): View {
        val box = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(16).toFloat(), "#26FFFFFF", "#44FFFFFF", 1)
        }
        val tv = TextView(this).apply {
            text = symbol
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        box.addView(tv, FrameLayout.LayoutParams(-1, -1))
        box.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = label
                v.z = 20f
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.translationY = -dp(7).toFloat()
                v.background = createGlassBg(dp(18).toFloat(), "#66FFFFFF", "#FFFFFFFF", 3)
            } else {
                v.z = 0f
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.translationY = 0f
                v.background = createGlassBg(dp(16).toFloat(), "#26FFFFFF", "#44FFFFFF", 1)
            }
        }
        box.setOnClickListener { onClick() }
        return box
    }
        private fun createDockWallpaperBtn(onClick: () -> Unit): FrameLayout {
        val card = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(18).toFloat(), "#26FFFFFF", "#4DFFFFFF", 1)
        }
        val iconView = object : View(this) {
            private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val path = android.graphics.Path()
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                p.style = android.graphics.Paint.Style.STROKE
                p.strokeWidth = dp(2).toFloat()
                p.color = Color.WHITE
                canvas.drawRoundRect(
                    w * 0.22f, h * 0.26f, w * 0.78f, h * 0.74f,
                    dp(5).toFloat(), dp(5).toFloat(), p
                )
                p.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(w * 0.37f, h * 0.41f, w * 0.055f, p)
                path.reset()
                path.moveTo(w * 0.25f, h * 0.71f)
                path.lineTo(w * 0.45f, h * 0.50f)
                path.lineTo(w * 0.57f, h * 0.62f)
                path.lineTo(w * 0.65f, h * 0.54f)
                path.lineTo(w * 0.75f, h * 0.71f)
                path.close()
                canvas.drawPath(path, p)
            }
        }
        card.addView(iconView, FrameLayout.LayoutParams(-1, -1))
        card.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = "Cambiar fondo de pantalla"
                v.z = 20f
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.translationY = -dp(7).toFloat()
                v.background = createGlassBg(dp(18).toFloat(), "#66FFFFFF", "#FFFFFFFF", 3)
            } else {
                v.z = 0f
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.translationY = 0f
                v.background = createGlassBg(dp(18).toFloat(), "#26FFFFFF", "#4DFFFFFF", 1)
            }
        }
        card.setOnClickListener { onClick() }
        return card
    }


       private fun createAppDrawer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            z = 40f
            setBackgroundColor(Color.parseColor("#0A1326"))
            setPadding(dp(48), dp(30), dp(48), dp(30))
        }

        val header = TextView(this).apply {
            text = "Todas las apps"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(18))
        }
        container.addView(header)
        val scroll = ScrollView(this)
        val grid = GridLayout(this).apply { columnCount = 6 }
         for (i in allApps.indices) {
            val app = allApps[i]
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(12), dp(8), dp(12))
                isFocusable = true
                isFocusableInTouchMode = true
                background = createGlassBg(dp(16).toFloat(), "#1AFFFFFF", "#33FFFFFF", 1)
            }
            val icon = ImageView(this).apply { setImageDrawable(app.icon) }
            val name = TextView(this).apply {
                text = app.name
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, 0)
            }
            item.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
            item.addView(name, LinearLayout.LayoutParams(-1, -2))
            item.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.scaleX = 1.06f
                    v.scaleY = 1.06f
                    v.background = createGlassBg(dp(16).toFloat(), "#4DFFFFFF", "#FFFFFFFF", 2)
                } else {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    v.background = createGlassBg(dp(16).toFloat(), "#1AFFFFFF", "#33FFFFFF", 1)
                }
            }
             item.setOnClickListener { v -> launchAppWithAnim(app.pkg, v) }
             item.setOnLongClickListener {
                showAppOptionsMenu(app, fromDock = false)
                true
            }

                        item.setOnKeyListener { _, keyCode, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val total = allApps.size
                val col = i % 6
                val rowStart = (i / 6) * 6
                val rowEnd = (rowStart + 5).coerceAtMost(total - 1)
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (i < 6) {
                            closeAppDrawer()
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (i + 6 >= total) {
                            val target = col.coerceAtMost(total - 1)
                            grid.getChildAt(target)?.requestFocus()
                            scroll.smoothScrollTo(0, 0)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (i == rowStart) {
                            grid.getChildAt(rowEnd)?.requestFocus()
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (i == rowEnd) {
                            grid.getChildAt(rowStart)?.requestFocus()
                            true
                        } else false
                    }
                    else -> false
                }
            }

            val glp = GridLayout.LayoutParams().apply {
                width = dp(132)
                setMargins(dp(6), dp(6), dp(6), dp(6))
            }
            grid.addView(item, glp)
        }
        scroll.addView(grid)
        container.addView(scroll)
        return container
    }
              private fun openAppDrawer() {
        if (isDrawerOpen) return
        isDrawerOpen = true
        statusPill.isFocusable = false
        drawerOverlay.visibility = View.VISIBLE
        drawerOverlay.translationY = rootFrame.height.toFloat().coerceAtLeast(dp(720).toFloat())
        drawerOverlay.animate().translationY(0f).setDuration(320).start()
        bottomZone.animate().alpha(0f).setDuration(200).start()
        drawerOverlay.postDelayed({
            val scroll = drawerOverlay.getChildAt(1) as? ScrollView
            val grid = scroll?.getChildAt(0) as? GridLayout
            grid?.getChildAt(0)?.requestFocus()
        }, 120)
    }

    private fun closeAppDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false
        statusPill.isFocusable = true
        val targetY = rootFrame.height.toFloat().coerceAtLeast(dp(720).toFloat())
        drawerOverlay.animate().translationY(targetY).setDuration(280).withEndAction {
            drawerOverlay.visibility = View.GONE
        }.start()
        bottomZone.animate().alpha(1f).setDuration(250).start()
        rebuildDock(true)
    }

private fun updateClock() {
val now = Date()
timeText.text = SimpleDateFormat("h:mm", Locale.getDefault()).format(now)
val rawDate = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "CO")).format(now)
dateText.text = rawDate.substring(0, 1).uppercase() + rawDate.substring(1)
}
private fun resetIdleTimer() {
if (isIdle) {
isIdle = false
bottomZone.animate().alpha(1f).setDuration(400).start()
islandPill.animate().alpha(1f).setDuration(400).start()
statusPill.animate().alpha(1f).setDuration(400).start()
}
handler.removeCallbacks(idleRunnable)
handler.postDelayed(idleRunnable, 120000)
}
private fun enterIdleMode() {
if (drawerOverlay.visibility == View.VISIBLE) return
isIdle = true
bottomZone.animate().alpha(0f).setDuration(600).start()
islandPill.animate().alpha(0f).setDuration(600).start()
statusPill.animate().alpha(0f).setDuration(600).start()
}
override fun dispatchKeyEvent(event: KeyEvent): Boolean {
if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.keyCode in listOf(
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN
                )
            ) {
                try { navTone?.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 35) } catch (_: Exception) {}
            }

if (reorderingPkg != null) {
when (event.keyCode) {
KeyEvent.KEYCODE_DPAD_LEFT -> {
moveDockApp(reorderingPkg!!, -1)
return true
}
KeyEvent.KEYCODE_DPAD_RIGHT -> {
moveDockApp(reorderingPkg!!, 1)
return true
}
KeyEvent.KEYCODE_BACK -> {
reorderingPkg = null
rebuildDock(false)
return true
}
}
}
if (isIdle) {
resetIdleTimer()
return true
}
resetIdleTimer()
 if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !isDrawerOpen && bottomZone.hasFocus()) {
                openAppDrawer()
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK && isDrawerOpen) {
                closeAppDrawer()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
