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
                intArrayOf(Color.parseColor("#44121830"), Color.parseColor("#180A0E1A"), Color.parseColor("#D9080B14"))
            )
        }
        rootFrame.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(26), dp(48), dp(22))
            clipChildren = false
            clipToPadding = false
        }
        rootFrame.addView(mainLayout, FrameLayout.LayoutParams(-1, -1))

        // Reloj gigante centrado (12 horas)
        clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val weatherText = TextView(this).apply {
            text = "18°"
            setTextColor(Color.parseColor("#EEFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
        }

        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#F5FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
        }

        timeText = TextView(this).apply {
            setTextColor(Color.parseColor("#9EFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 100f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, -dp(12), 0, 0)
        }

        clockContainer.addView(weatherText)
        clockContainer.addView(dateText)
        clockContainer.addView(timeText)
        mainLayout.addView(clockContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        // Zona inferior sin recortes
        bottomZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val rowTitle = TextView(this).apply {
            text = "Accesos rápidos"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, 0, dp(12))
        }
        bottomZone.addView(rowTitle)

        // Fila de 4 tarjetas estilo cristal (sin recortar al escalar)
        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val rowApps = if (apps.size > 6) apps.drop(6).take(4) else apps.take(4)
        for (i in rowApps.indices) {
            val app = rowApps[i]
            val card = createBannerCard(app)
            val lp = LinearLayout.LayoutParams(0, dp(80), 1f).apply {
                if (i < rowApps.size - 1) rightMargin = dp(16)
            }
            rowLayout.addView(card, lp)
        }
        bottomZone.addView(rowLayout, LinearLayout.LayoutParams(-1, -2))

        // Nombre flotante con buen aire respecto a las tarjetas de arriba
        dockLabel = TextView(this).apply {
            text = ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(6))
        }
        bottomZone.addView(dockLabel)

        // Dock centrado de cristal sin recortes
        val dockWrapper = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        val dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(11), dp(18), dp(11))
            clipChildren = false
            clipToPadding = false
            background = createGlassBg(dp(26).toFloat(), "#38FFFFFF", "#66FFFFFF", 2)
        }

        var firstDockView: View? = null
        val dockApps = apps.take(6)
        for (i in dockApps.indices) {
            val app = dockApps[i]
            val item = createDockIcon(app.icon, app.name) { launchApp(app.pkg) }
            if (i == 0) firstDockView = item
            val lp = LinearLayout.LayoutParams(dp(58), dp(58)).apply {
                if (i < dockApps.size - 1) rightMargin = dp(12)
            }
            dockContainer.addView(item, lp)
        }

        // Divisor vertical
        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#55FFFFFF"))
        }
        dockContainer.addView(divider, LinearLayout.LayoutParams(dp(1), dp(36)).apply {
            leftMargin = dp(12)
            rightMargin = dp(12)
        })

        // Boton Cambiar Fondo (BG)
        val bgBtn = createDockTextBtn("BG", "Cambiar fondo de pantalla") {
            currentBgIndex = (currentBgIndex + 1) % totalBgs
            applyWallpaper(currentBgIndex)
            prefs.edit().putInt("bg_index", currentBgIndex).apply()
        }
        dockContainer.addView(bgBtn, LinearLayout.LayoutParams(dp(58), dp(58)).apply {
            rightMargin = dp(12)
        })

        // Boton Todas las Apps
        val allAppsBtn = createDockTextBtn("APPS", "Todas las aplicaciones") {
            drawerOverlay.visibility = View.VISIBLE
            drawerOverlay.requestFocus()
        }
        dockContainer.addView(allAppsBtn, LinearLayout.LayoutParams(dp(58), dp(58)).apply {
            rightMargin = dp(12)
        })

        // Boton Ajustes
        val settingsBtn = createDockTextBtn("•••", "Ajustes del TV") {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        dockContainer.addView(settingsBtn, LinearLayout.LayoutParams(dp(58), dp(58)))

        dockWrapper.addView(dockContainer)
        bottomZone.addView(dockWrapper)
        mainLayout.addView(bottomZone)

        // Cajon modal de Todas las Apps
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

    private fun createBannerCard(app: AppItem): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(18).toFloat(), "#2EFFFFFF", "#4DFFFFFF", 2)
        }

        val iconView = ImageView(this).apply { setImageDrawable(app.icon) }
        card.addView(iconView, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(14) })

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sub = TextView(this).apply {
            text = "APLICACIÓN"
            setTextColor(Color.parseColor("#B3FFFFFF"))
