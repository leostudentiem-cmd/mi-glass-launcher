package com.mi.glasslauncher

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Base64
import android.view.KeyEvent
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            setBackgroundColor(0xFF0D101B.toInt())
            isFocusable = true
            isFocusableInTouchMode = true
            addJavascriptInterface(TvBridge(), "AndroidTV")
        }

        setContentView(webView)
        webView.requestFocus()
        webView.loadDataWithBaseURL("file:///android_asset/", buildFullHtml(), "text/html", "UTF-8", null)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val key = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> "ArrowLeft"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "ArrowRight"
                KeyEvent.KEYCODE_DPAD_UP -> "ArrowUp"
                KeyEvent.KEYCODE_DPAD_DOWN -> "ArrowDown"
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "Enter"
                KeyEvent.KEYCODE_BACK -> "Back"
                else -> null
            }
            if (key != null) {
                webView.evaluateJavascript("if(typeof handleTvKey==='function') handleTvKey('$key');", null)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    inner class TvBridge {
        @JavascriptInterface
        fun launchApp(pkg: String) {
            val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) startActivity(intent)
        }

        @JavascriptInterface
        fun openSettings() {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
    }

    private fun buildFullHtml(): String {
        val pm = packageManager
        val seen = mutableSetOf<String>()
        val hidden = listOf("settings", "ajustes", "configuracion", "consola", "shell", "glass tv")
        val priority = listOf("disney", "youtube", "max", "hbo", "prime", "netflix", "spotify", "magis", "stremio", "plex")

        data class AppInfo(val name: String, val pkg: String, val icon: String, val score: Int)
        val apps = mutableListOf<AppInfo>()

        val intents = listOf(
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
                if (hidden.any { low.contains(it) }) continue
                val idx = priority.indexOfFirst { low.contains(it) }
                apps.add(AppInfo(name, pkg, drawableToBase64(info.loadIcon(pm)), if (idx == -1) 999 else idx))
            }
        }
        apps.sortBy { it.score }

        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val dateStr = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "CO")).format(Date())

        val dockHtml = StringBuilder()
        apps.take(6).forEach {
            dockHtml.append("""<div class="dock-item" data-pkg="${it.pkg}" data-name="${it.name}"><img src="${it.icon}"></div>""")
        }
        dockHtml.append("""<div class="dock-divider"></div>""")
        dockHtml.append("""<div class="dock-item" data-action="drawer" data-name="Todas las aplicaciones"><span class="dock-sys-icon">APPS</span></div>""")
        dockHtml.append("""<div class="dock-item" data-action="settings" data-name="Ajustes del TV"><span class="dock-sys-icon">...</span></div>""")

        val rowApps = if (apps.size > 6) apps.drop(6).take(4) else apps.take(4)
        val rowHtml = StringBuilder()
        rowApps.forEach {
            rowHtml.append("""<div class="banner-card" data-pkg="${it.pkg}"><img src="${it.icon}"><div class="banner-info"><span class="banner-sub">App</span><span class="banner-name">${it.name}</span></div></div>""")
        }

        val drawerHtml = StringBuilder()
        apps.forEach {
            drawerHtml.append("""<div class="drawer-card" data-pkg="${it.pkg}"><img src="${it.icon}"><span>${it.name}</span></div>""")
        }

        val closeTags = "</" + "script></" + "body></" + "html>"

        return """
        <!DOCTYPE html>
        <html lang="es">
        <head>
        <meta charset="UTF-8">
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }
          body {
            background: linear-gradient(180deg, rgba(18,24,48,0.30) 0%, rgba(10,14,26,0.22) 55%, rgba(8,11,20,0.88) 100%), url('bg.jpg') center/cover no-repeat, #0d101b;
            color: #fff; font-family: sans-serif; height: 100vh; overflow: hidden;
            display: flex; flex-direction: column; justify-content: space-between; padding: 34px 48px 26px 48px;
          }
          .hero-clock { display: flex; flex-direction: column; align-items: center; margin-top: 8px; transition: transform 0.6s ease; }
          body.idle .hero-clock { transform: translateY(130px) scale(1.12); }
          .weather { font-size: 16px; color: rgba(255,255,255,0.92); margin-bottom: 4px; }
          .date { font-size: 18px; color: rgba(255,255,255,0.94); text-transform: capitalize; margin-bottom: -12px; }
          .big-time { font-size: 118px; font-weight: 700; letter-spacing: -3px; line-height: 1; color: rgba(255,255,255,0.56); }
          .bottom-zone { display: flex; flex-direction: column; gap: 14px; transition: opacity 0.6s ease; }
          body.idle .bottom-zone { opacity: 0; pointer-events: none; }
          .row-title { font-size: 14px; font-weight: 600; padding-left: 6px; }
          .cards-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
          .banner-card {
            height: 82px; border-radius: 18px; background: rgba(255,255,255,0.16);
            border: 1px solid rgba(255,255,255,0.28); border-top: 1.5px solid rgba(255,255,255,0.55);
            display: flex; align-items: center; gap: 14px; padding: 0 16px;
          }
          .banner-card.focused { transform: scale(1.05); background: rgba(255,255,255,0.36); border: 2px solid #fff; }
          .banner-card img { width: 48px; height: 48px; border-radius: 12px; }
          .banner-info { display: flex; flex-direction: column; overflow: hidden; }
          .banner-sub { font-size: 10px; font-weight: 700; text-transform: uppercase; color: rgba(255,255,255,0.72); }
          .banner-name { font-size: 15px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
          .dock-container { display: flex; flex-direction: column; align-items: center; }
          .dock-active-name { font-size: 13px; font-weight: 600; height: 18px; margin-bottom: 6px; }
          .dock {
            display: flex; align-items: center; gap: 12px; padding: 10px 18px; border-radius: 26px;
            background: rgba(255,255,255,0.18); border: 1px solid rgba(255,255,255,0.3); border-top: 1.5px solid rgba(255,255,255,0.6);
          }
          .dock-item {
            width: 56px; height: 56px; border-radius: 15px; background: rgba(255,255,255,0.12);
            border: 1px solid rgba(255,255,255,0.22); display: flex; align-items: center; justify-content: center;
          }
          .dock-item.focused { transform: scale(1.16) translateY(-5px); background: rgba(255,255,255,0.40); border: 2px solid #fff; }
          .dock-item img { width: 42px; height: 42px; border-radius: 10px; }
          .dock-divider { width: 1px; height: 34px; background: rgba(255,255,255,0.28); }
          .dock-sys-icon { font-size: 15px; font-weight: bold; }
          .drawer {
            position: fixed; inset: 30px 48px; border-radius: 28px; background: rgba(14,18,30,0.95);
            border: 1px solid rgba(255,255,255,0.25); padding: 28px 36px; display: none; flex-direction: column; z-index: 50;
          }
          .drawer.open { display: flex; }
          .drawer-header { display: flex; justify-content: space-between; margin-bottom: 20px; font-size: 18px; font-weight: 600; }
          .drawer-grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: 16px; overflow-y: auto; padding: 6px; }
          .drawer-card {
            background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.16);
            border-radius: 18px; padding: 14px 8px; display: flex; flex-direction: column; align-items: center; gap: 8px;
          }
          .drawer-card.focused { transform: scale(1.06); background: rgba(255,255,255,0.28); border: 2px solid #fff; }
          .drawer-card img { width: 50px; height: 50px; border-radius: 12px; }
          .drawer-card span { font-size: 12px; text-align: center; max-width: 100px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
        </style>
Usa el código con precaución.
18 C
$dateStr
$timeStr


Accesos rapidos
$rowHtml


$dockHtml



Todas las aplicacionesPresiona ATRAS o ARRIBA para cerrar
$drawerHtml


var focusArea = 'dock', rowIndex = 0, dockIndex = 0, drawerIndex = 0, idleTimer = null;
function resetIdle() {
document.body.classList.remove('idle');
clearTimeout(idleTimer);
idleTimer = setTimeout(function() { document.body.classList.add('idle'); }, 120000);
}
function renderFocus() {
var prev = document.querySelectorAll('.focused');
for (var i = 0; i < prev.length; i++) prev[i].classList.remove('focused');
var r = document.querySelectorAll('.banner-card');
var d = document.querySelectorAll('.dock-item');
var g = document.querySelectorAll('.drawer-card');
var lbl = document.getElementById('dockLabel');
lbl.textContent = '';
if (focusArea === 'dock' && d[dockIndex]) { d[dockIndex].classList.add('focused'); lbl.textContent = d[dockIndex].getAttribute('data-name') || ''; }
else if (focusArea === 'row' && r[rowIndex]) { r[rowIndex].classList.add('focused'); }
else if (focusArea === 'drawer' && g[drawerIndex]) { g[drawerIndex].classList.add('focused'); g[drawerIndex].scrollIntoView({block:'nearest'}); }
}
function handleTvKey(key) {
var wasIdle = document.body.classList.contains('idle');
resetIdle();
if (wasIdle) return;
var r = document.querySelectorAll('.banner-card');
var d = document.querySelectorAll('.dock-item');
var g = document.querySelectorAll('.drawer-card');
if (focusArea === 'dock') {
if (key === 'ArrowRight' && dockIndex < d.length - 1) dockIndex++;
if (key === 'ArrowLeft' && dockIndex > 0) dockIndex--;
if (key === 'ArrowUp' && r.length > 0) focusArea = 'row';
if (key === 'Enter' && d[dockIndex]) {
var act = d[dockIndex].getAttribute('data-action');
if (act === 'settings') AndroidTV.openSettings();
else if (act === 'drawer') { document.getElementById('drawer').classList.add('open'); focusArea = 'drawer'; drawerIndex = 0; }
else if (d[dockIndex].getAttribute('data-pkg')) AndroidTV.launchApp(d[dockIndex].getAttribute('data-pkg'));
}
} else if (focusArea === 'row') {
if (key === 'ArrowRight' && rowIndex < r.length - 1) rowIndex++;
if (key === 'ArrowLeft' && rowIndex > 0) rowIndex--;
if (key === 'ArrowDown') focusArea = 'dock';
if (key === 'Enter' && r[rowIndex]) AndroidTV.launchApp(r[rowIndex].getAttribute('data-pkg'));
} else if (focusArea === 'drawer') {
if (key === 'ArrowRight' && drawerIndex < g.length - 1) drawerIndex++;
if (key === 'ArrowLeft' && drawerIndex > 0) drawerIndex--;
if (key === 'ArrowDown' && drawerIndex + 6 < g.length) drawerIndex += 6;
if (key === 'Back') { document.getElementById('drawer').classList.remove('open'); focusArea = 'dock'; }
if (key === 'ArrowUp') { if (drawerIndex >= 6) drawerIndex -= 6; else { document.getElementById('drawer').classList.remove('open'); focusArea = 'dock'; } }
if (key === 'Enter' && g[drawerIndex]) AndroidTV.launchApp(g[drawerIndex].getAttribute('data-pkg'));
}
renderFocus();
}
renderFocus();
resetIdle();
$closeTags
""".trimIndent()
}
private fun drawableToBase64(drawable: Drawable): String {
val size = 84
val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
val canvas = Canvas(bitmap)
drawable.setBounds(0, 0, canvas.width, canvas.height)
drawable.draw(canvas)
val stream = ByteArrayOutputStream()
bitmap.compress(Bitmap.CompressFormat.PNG, 80, stream)
return "data:image/png;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
}
}
