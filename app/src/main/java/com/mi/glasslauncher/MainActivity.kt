package com.mi.glasslauncher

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
    private lateinit var clockContainer: LinearLayout
    private lateinit var bottomZone: LinearLayout
    private lateinit var dockLabel: TextView
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView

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

        val apps = loadInstalledApps()

        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0D101B"))
        }

        val bgImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            try {
                val stream = assets.open("bg.jpg")
                setImageDrawable(Drawable.createFromStream(stream, null))
            } catch (_: Exception) {}
        }
        rootFrame.addView(bgImage, FrameLayout.LayoutParams(-1, -1))

        val scrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#44121830"), Color.parseColor("#220A0E1A"), Color.parseColor("#DD080B14"))
            )
        }
        rootFrame.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(44), dp(28), dp(44), dp(22))
        }
        rootFrame.addView(mainLayout, FrameLayout.LayoutParams(-1, -1))

        clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val weatherText = TextView(this).apply {
            text = "18 C"
            setTextColor(Color.parseColor("#EEFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
        }

        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#F0FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
        }

        timeText = TextView(this).apply {
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 96f)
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
        }

        val rowTitle = TextView(this).apply {
            text = "Accesos rapidos"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, 0, dp(10))
        }
        bottomZone.addView(rowTitle)

        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val rowApps = if (apps.size > 6) apps.drop(6).take(4) else apps.take(4)
        for (i in rowApps.indices) {
            val app = rowApps[i]
            val card = createBannerCard(app)
            val lp = LinearLayout.LayoutParams(0, dp(74), 1f).apply {
                if (i < rowApps.size - 1) rightMargin = dp(14)
            }
            rowLayout.addView(card, lp)
        }
        bottomZone.addView(rowLayout, LinearLayout.LayoutParams(-1, -2))

        dockLabel = TextView(this).apply {
            text = ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(4))
        }
        bottomZone.addView(dockLabel)

        val dockWrapper = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        val dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = createGlassBg(dp(24).toFloat(), "#38FFFFFF", "#55FFFFFF", 2)
        }

        var firstDockView: View? = null
        val dockApps = apps.take(6)
        for (i in dockApps.indices) {
            val app = dockApps[i]
            val item = createDockIcon(app.icon, app.name) { launchApp(app.pkg) }
            if (i == 0) firstDockView = item
            val lp = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                if (i < dockApps.size - 1) rightMargin = dp(10)
            }
            dockContainer.addView(item, lp)
        }

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#55FFFFFF"))
        }
        dockContainer.addView(divider, LinearLayout.LayoutParams(dp(1), dp(32)).apply {
            leftMargin = dp(10)
            rightMargin = dp(10)
        })

        val allAppsBtn = createDockTextBtn("APPS", "Todas las aplicaciones") {
            drawerOverlay.visibility = View.VISIBLE
            drawerOverlay.requestFocus()
        }
        dockContainer.addView(allAppsBtn, LinearLayout.LayoutParams(dp(52), dp(52)).apply {
            rightMargin = dp(10)
        })

        val settingsBtn = createDockTextBtn("...", "Ajustes del TV") {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        dockContainer.addView(settingsBtn, LinearLayout.LayoutParams(dp(52), dp(52)))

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

    private fun createBannerCard(app: AppItem): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(16).toFloat(), "#2EFFFFFF", "#44FFFFFF", 2)
        }

        val iconView = ImageView(this).apply { setImageDrawable(app.icon) }
        card.addView(iconView, LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(12) })

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sub = TextView(this).apply {
            text = "APP"
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val title = TextView(this).apply {
            text = app.name
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(sub)
        textCol.addView(title)
        card.addView(textCol)

        card.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = ""
                v.scaleX = 1.05f
                v.scaleY = 1.05f
                v.background = createGlassBg(dp(16).toFloat(), "#58FFFFFF", "#FFFFFFFF", 3)
            } else {
                v.scaleX = 1.0f
                v.scaleY = 1.0f
                v.background = createGlassBg(dp(16).toFloat(), "#2EFFFFFF", "#44FFFFFF", 2)
            }
        }
        card.setOnClickListener { launchApp(app.pkg) }
        return card
    }

    private fun createDockIcon(drawable: Drawable, label: String, onClick: () -> Unit): View {
        val box = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = createGlassBg(dp(14).toFloat(), "#22FFFFFF", "#38FFFFFF", 1)
        }
        val img = ImageView(this).apply { setImageDrawable(drawable) }
        val lp = FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER)
        box.addView(img, lp)

        box.setOnFocusChangeListener { v, hasFocus ->
            resetIdleTimer()
            if (hasFocus) {
                dockLabel.text = label
                v.scaleX = 1.15f
                v.scaleY = 1.15f
                v.translationY = -dp(4).toFloat()
v.background = createGlassBg(dp(14).toFloat(), "#66FFFFFF", "#FFFFFFFF", 3)
} else {
v.scaleX = 1.0f
v.scaleY = 1.0f
v.translationY = 0f
v.background = createGlassBg(dp(14).toFloat(), "#22FFFFFF", "#38FFFFFF", 1)
}
}
box.setOnClickListener { onClick() }
return box
}
private fun createDockTextBtn(symbol: String, label: String, onClick: () -> Unit): View {
val box = FrameLayout(this).apply {
isFocusable = true
isFocusableInTouchMode = true
background = createGlassBg(dp(14).toFloat(), "#22FFFFFF", "#38FFFFFF", 1)
}
val tv = TextView(this).apply {
text = symbol
setTextColor(Color.WHITE)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
typeface = Typeface.DEFAULT_BOLD
gravity = Gravity.CENTER
}
box.addView(tv, FrameLayout.LayoutParams(-1, -1))
box.setOnFocusChangeListener { v, hasFocus ->
resetIdleTimer()
if (hasFocus) {
dockLabel.text = label
v.scaleX = 1.15f
v.scaleY = 1.15f
v.translationY = -dp(4).toFloat()
v.background = createGlassBg(dp(14).toFloat(), "#66FFFFFF", "#FFFFFFFF", 3)
} else {
v.scaleX = 1.0f
v.scaleY = 1.0f
v.translationY = 0f
v.background = createGlassBg(dp(14).toFloat(), "#22FFFFFF", "#38FFFFFF", 1)
}
}
box.setOnClickListener { onClick() }
return box
}
private fun createAppDrawer(apps: Array): LinearLayout {
val container = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
visibility = View.GONE
setBackgroundColor(Color.parseColor("#EE0E121E"))
setPadding(dp(44), dp(30), dp(44), dp(30))
}
val header = TextView(this).apply {
text = "Todas las aplicaciones  (Presiona ATRAS para volver)"
setTextColor(Color.WHITE)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
typeface = Typeface.DEFAULT_BOLD
setPadding(0, 0, 0, dp(18))
}
container.addView(header)
val scroll = ScrollView(this)
val grid = GridLayout(this).apply {
columnCount = 6
}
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
item.addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)))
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
private fun createGlassBg(radius: Float, fillHex: String, strokeHex: String, strokeDp: Int): GradientDrawable {
return GradientDrawable().apply {
shape = GradientDrawable.RECTANGLE
cornerRadius = radius
setColor(Color.parseColor(fillHex))
setStroke(dp(strokeDp), Color.parseColor(strokeHex))
}
}
private fun loadInstalledApps(): Array {
val pm = packageManager
val seen = HashSet()
val hidden = arrayOf("settings", "ajustes", "configuracion", "consola", "shell", "glass tv")
val priority = arrayOf("disney", "youtube", "max", "hbo", "prime", "netflix", "spotify", "magis", "stremio", "plex")
val list = ArrayList()
val intents = arrayOf(
Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
)
for (intent in intents) {
for (info in pm.queryIntentActivities(intent, 0)) {
val pkg = info.activityInfo.packageName
if (pkg == packageName || seen.contains(pkg)) continue
seen.add(pkg)
val name = info.loadLabel(pm).toString()
val low = "$name $pkg".lowercase()
var isHidden = false
for (h in hidden) {
if (low.contains(h)) isHidden = true
}
if (isHidden) continue
var score = 999
for (p in priority.indices) {
if (score == 999 && low.contains(priority[p])) score = p
}
list.add(AppItem(name, pkg, info.loadIcon(pm), score))
}
}
val arr = list.toTypedArray()
arr.sortBy { it.score }
return arr
}
private fun launchApp(pkg: String) {
val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
?: packageManager.getLaunchIntentForPackage(pkg)
if (intent != null) startActivity(intent)
}
private fun updateClock() {
val now = Date()
timeText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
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
clockContainer.animate().translationY(dp(110).toFloat()).scaleX(1.12f).scaleY(1.12f).setDuration(600).start()
}
override fun dispatchKeyEvent(event: KeyEvent): Boolean {
if (event.action == KeyEvent.ACTION_DOWN) {
if (isIdle) {
resetIdleTimer()
return true
}
resetIdleTimer()
if (event.keyCode == KeyEvent.KEYCODE_BACK) {
if (drawerOverlay.visibility == View.VISIBLE) {
drawerOverlay.visibility = View.GONE
return true
}
return true
}
}
return super.dispatchKeyEvent(event)
}
private fun dp(value: Int): Int {
return TypedValue.applyDimension(
TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
).toInt()
}
}
