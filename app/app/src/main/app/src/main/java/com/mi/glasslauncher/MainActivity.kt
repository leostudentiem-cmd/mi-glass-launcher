package com.mi.glasslauncher

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            setBackgroundColor(0xFF0A0D14.toInt())
            addJavascriptInterface(TvBridge(), "AndroidTV")
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onBackPressed() {
        // Evita cerrar el launcher al presionar Atrás en el control Kalley
    }

    inner class TvBridge {
        @JavascriptInterface
        fun getInstalledApps(): String {
            val pm = packageManager
            val appsArray = JSONArray()
            val seenPackages = mutableSetOf<String>()

            val intents = listOf(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            )

            for (intent in intents) {
                val resolveInfos = pm.queryIntentActivities(intent, 0)
                for (info in resolveInfos) {
                    val pkg = info.activityInfo.packageName
                    if (pkg == packageName || seenPackages.contains(pkg)) continue
                    seenPackages.add(pkg)

                    val appObj = JSONObject().apply {
                        put("name", info.loadLabel(pm).toString())
                        put("package", pkg)
                        put("icon", drawableToBase64(info.loadIcon(pm)))
                    }
                    appsArray.put(appObj)
                }
            }
            return appsArray.toString()
        }

        @JavascriptInterface
        fun launchApp(pkg: String) {
            val launchIntent = pmLaunchIntent(pkg)
            if (launchIntent != null) {
                startActivity(launchIntent)
            }
        }

        @JavascriptInterface
        fun openSettings() {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }

        private fun pmLaunchIntent(pkg: String): Intent? {
            return packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
        }

        private fun drawableToBase64(drawable: Drawable): String {
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 85, stream)
            return "data:image/png;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        }
    }
}
