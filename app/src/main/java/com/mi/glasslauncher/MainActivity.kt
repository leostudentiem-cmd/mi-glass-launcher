package com.mi.glasslauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaListener : NotificationListenerService() {
    companion object {
        var currentSong: String? = null
        var currentArtist: String? = null
        var isPlaying: Boolean = false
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
            isPlaying = state?.state == PlaybackState.STATE_PLAYING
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
            isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        } else {
            currentSong = null
            currentArtist = null
            isPlaying = false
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

class MainActivity : AppCompatActivity() {

    private lateinit var rootFrame: FrameLayout
    private lateinit var bgImage: ImageView
    private lateinit var clockContainer: LinearLayout
    private lateinit var bottomZone: LinearLayout
    private lateinit var dockLabel: TextView
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView

    private lateinit var islandPill: LinearLayout
    private lateinit var islandTitle: TextView
    private lateinit var islandArtist: TextView
    private lateinit var islandControls: LinearLayout
    private lateinit var islandPlayBtn: TextView
    private var islandExpanded = false

    private var currentBgIndex = 0
    private val totalBgs = 4
    private val handler = Handler(Looper.getMainLooper())
    private var isIdle = false
    private val idleRunnable = Runnable { enterIdleMode() }

    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 10000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("glass_prefs", Context.MODE_PRIVATE)
        currentBgIndex = prefs.getInt("bg_index", 0)
        val apps = loadInstalledApps()

        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0D101B"))
            clipChildren = false
            clipToPadding = false
        }

        bgImage = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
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

        // Isla Dinamica arriba
        val islandWrapper = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
            clipChildren = false
            clipToPadding = false
        }
        islandPill = buildDynamicIsland()
        islandWrapper.addView(islandPill)
        mainLayout.addView(islandWrapper, LinearLayout.LayoutParams(-1, -2))
        clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }

        val weatherText = TextView(this).apply {
            text = "18°"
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
            setPadding(0, -dp(12), 0, 0)
        }

        clockContainer.addView(weatherText)
        clockContainer.addView(dateText)
        clockContainer.addView(timeText)
        mainLayout.addView(clockContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        bottomZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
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
        val dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            clipChildren = false
            clipToPadding = false
            background = createGlassBg(dp(28).toFloat(), "#38FFFFFF", "#66FFFFFF", 2)
        }

        var firstDockView: View? = null
        val dockApps = apps.take(6)
        for (i in dockApps.indices) {
            val app = dockApps[i]
            val item = createDockIcon(app.icon, app.name) { launchApp(app.pkg) }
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

        val bgBtn = createDockTextBtn("BG", "Cambiar fondo de pantalla") {
            currentBgIndex = (currentBgIndex + 1) % totalBgs
            applyWallpaper(currentBgIndex)
            prefs.edit().putInt("bg_index", currentBgIndex).apply()
        }
        dockContainer.addView(bgBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply { rightMargin = dp(14) })

        val allAppsBtn = createDockTextBtn("APPS", "Todas las aplicaciones") {
            drawerOverlay.visibility = View.VISIBLE
            drawerOverlay.requestFocus()
        }
        dockContainer.addView(allAppsBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply { rightMargin = dp(14) })

        val settingsBtn = createDockTextBtn("•••", "Ajustes del TV") {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        dockContainer.addView(settingsBtn, LinearLayout.LayoutParams(dp(64), dp(64)))

        dockWrapper.addView(dockContainer)
        bottomZone.addView(dockWrapper)
        mainLayout.addView(bottomZone)

        drawerOverlay = createAppDrawer(apps)
        rootFrame.addView(drawerOverlay, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootFrame)
        updateClock()
        MediaListener.onUpdate = { handler.post { renderIsland() } }
        renderIsland()
        handler.post(clockRunnable)
        resetIdleTimer()
        firstDockView?.requestFocus()
    }

    private fun buildDynamicIsland(): LinearLayout {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = createGlassBg(dp(26).toFloat(), "#CC0A0D14", "#55FFFFFF", 2)
        }
        val dot = TextView(this).apply {
            text = "♫"
            setTextColor(Color.parseColor("#30D158"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }
        pill.addView(dot)

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        islandTitle = TextView(this).apply {
            text = "Glass TV"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        islandArtist = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        textCol.addView(islandTitle)
        textCol.addView(islandArtist)
        pill.addView(textCol, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })

        islandControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        val prevBtn = createIslandBtn("⏮") { MediaListener.activeController?.transportControls?.skipToPrevious() }
        islandPlayBtn = createIslandBtn("⏯") {
            if (MediaListener.isPlaying) MediaListener.activeController?.transportControls?.pause()
            else MediaListener.activeController?.transportControls?.play()
        }
        val nextBtn = createIslandBtn("⏭") { MediaListener.activeController?.transportControls?.skipToNext() }

        islandControls.addView(prevBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) } as ViewGroup.LayoutParams)
        islandControls.addView(islandPlayBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) } as ViewGroup.LayoutParams)
        islandControls.addView(nextBtn, LinearLayout.LayoutParams(dp(34), dp(34)) as ViewGroup.LayoutParams)
        pill.addView(islandControls)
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

    private fun renderIsland() {
        val song = MediaListener.currentSong
        val artist = MediaListener.currentArtist
        if (!song.isNullOrEmpty()) {
            islandTitle.text = song
            islandTitle.maxWidth = dp(240)
            islandArtist.text = if (!artist.isNullOrEmpty()) artist else "Reproduciendo"
            islandArtist.maxWidth = dp(240)
            islandArtist.visibility = View.VISIBLE
            islandControls.visibility = View.VISIBLE
            islandPlayBtn.text = if (MediaListener.isPlaying) "⏸" else "▶"
            if (!islandExpanded) {
                islandExpanded = true
                islandPill.animate().scaleX(1.04f).scaleY(1.04f).setDuration(250).start()
            }
        } else {
            islandTitle.text = "Glass TV"
            islandArtist.visibility = View.GONE
            islandControls.visibility = View.GONE
            if (islandExpanded) {
                islandExpanded = false
                islandPill.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
            }
        }
    }
    private fun applyWallpaper(index: Int) {
        try {
            bgImage.setImageDrawable(Drawable.createFromStream(assets.open("bg$index.jpg"), null))
        } catch (_: Exception) {}
    }

    private fun createDockIcon(drawable: Drawable, label: String, onClick: () -> Unit): View {
        val box = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(16).toFloat(), "#00FFFFFF", "#00FFFFFF", 2)
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        val img = ImageView(this).apply {
            setImageDrawable(drawable)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        box.addView(img, FrameLayout.LayoutParams(-1, -1))
        box.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = label
                v.z = 20f
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.translationY = -dp(7).toFloat()
                v.background = createGlassBg(dp(18).toFloat(), "#44FFFFFF", "#FFFFFFFF", 3)
            } else {
                v.z = 0f
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.translationY = 0f
                v.background = createGlassBg(dp(16).toFloat(), "#00FFFFFF", "#00FFFFFF", 2)
            }
        }
        box.setOnClickListener { onClick() }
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

    private fun createAppDrawer(apps: Array<AppItem>): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#F00E121E"))
            setPadding(dp(48), dp(30), dp(48), dp(30))
        }
        val header = TextView(this).apply {
            text = "Todas las aplicaciones  (Presiona ATRÁS para volver)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(18))
        }
        container.addView(header)
        val scroll = ScrollView(this)
        val grid = GridLayout(this).apply { columnCount = 6 }
        for (app in apps) {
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
            item.setOnClickListener { launchApp(app.pkg) }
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
            clockContainer.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(400).start()
        }
        handler.removeCallbacks(idleRunnable)
        handler.postDelayed(idleRunnable, 120000)
    }

    private fun enterIdleMode() {
        if (drawerOverlay.visibility == View.VISIBLE) return
        isIdle = true
        bottomZone.animate().alpha(0f).setDuration(600).start()
        clockContainer.animate().translationY(dp(90).toFloat()).scaleX(1.12f).scaleY(1.12f).setDuration(600).start()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (isIdle) {
                resetIdleTimer()
                return true
            }
            resetIdleTimer()
            if (event.keyCode == KeyEvent.KEYCODE_BACK && drawerOverlay.visibility == View.VISIBLE) {
                drawerOverlay.visibility = View.GONE
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
