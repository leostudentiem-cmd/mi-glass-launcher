package com.mi.glasslauncher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    class AppItem(val name: String, val pkg: String, val icon: Drawable, val score: Int)

    private lateinit var rootFrame: FrameLayout
    private lateinit var bgImage: ImageView
    private lateinit var clockContainer: LinearLayout
    private lateinit var bottomZone: LinearLayout
    private lateinit var dockLabel: TextView
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView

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

        bgImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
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
            setPadding(dp(48), dp(36), dp(48), dp(28))
            clipChildren = false
            clipToPadding = false
        }
        rootFrame.addView(mainLayout, FrameLayout.LayoutParams(-1, -1))

        // Reloj gigante centrado (12 horas)
        clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(24), 0, 0)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 112f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, -dp(12), 0, 0)
        }

        clockContainer.addView(weatherText)
        clockContainer.addView(dateText)
        clockContainer.addView(timeText)
        mainLayout.addView(clockContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        // Zona inferior: Solo Dock minimalista sin recortes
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

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#55FFFFFF"))
        }
        dockContainer.addView(divider, LinearLayout.LayoutParams(dp(1), dp(40)).apply {
            leftMargin = dp(14)
            rightMargin = dp(14)
        })

        val bgBtn = createDockTextBtn("BG", "Cambiar fondo de pantalla") {
            currentBgIndex = (currentBgIndex + 1) % totalBgs
            applyWallpaper(currentBgIndex)
            prefs.edit().putInt("bg_index", currentBgIndex).apply()
        }
        dockContainer.addView(bgBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply {
            rightMargin = dp(14)
        })

        val allAppsBtn = createDockTextBtn("APPS", "Todas las aplicaciones") {
            drawerOverlay.visibility = View.VISIBLE
            drawerOverlay.requestFocus()
        }
        dockContainer.addView(allAppsBtn, LinearLayout.LayoutParams(dp(64), dp(64)).apply {
            rightMargin = dp(14)
        })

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
        handler.post(clockRunnable)
        resetIdleTimer()
        firstDockView?.requestFocus()
    }

    private fun applyWallpaper(index: Int) {
        try {
            val stream = assets.open("bg$index.jpg")
            bgImage.setImageDrawable(Drawable.createFromStream(stream, null))
        } catch (_: Exception) {
            try {
                val fallback = assets.open("bg.jpg")
                bgImage.setImageDrawable(Drawable.createFromStream(fallback, null))
            } catch (_: Exception) {}
        }
    }

    private fun createDockIcon(drawable: Drawable, label: String, onClick: () -> Unit): View {
        val box = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(3), dp(3), dp(3), dp(3))
            background = createGlassBg(dp(16).toFloat(), "#00FFFFFF", "#00FFFFFF", 2)
        }
        val img = ImageView(this).apply {
            setImageDrawable(drawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        box.addView(img, FrameLayout.LayoutParams(-1, -1))

        box.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = label
                v.bringToFront()
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.translationY = -dp(7).toFloat()
                v.background = createGlassBg(dp(18).toFloat(), "#44FFFFFF", "#FFFFFFFF", 3)
            } else {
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
                v.bringToFront()
                v.scaleX = 1.18f
