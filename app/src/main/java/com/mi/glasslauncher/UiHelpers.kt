package com.mi.glasslauncher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue

class AppItem(val name: String, val pkg: String, val icon: Drawable, val score: Int)

fun Context.dp(value: Int): Int {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()
}

fun Context.createGlassBg(radius: Float, fillHex: String, strokeHex: String, strokeDp: Int): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radius
        setColor(Color.parseColor(fillHex))
        setStroke(dp(strokeDp), Color.parseColor(strokeHex))
    }
}

fun Context.launchApp(pkg: String) {
    val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
        ?: packageManager.getLaunchIntentForPackage(pkg)
    if (intent != null) startActivity(intent)
}

fun Context.loadInstalledApps(): Array<AppItem> {
    val pm = packageManager
    val seen = HashSet<String>()
    val hidden = arrayOf("settings", "ajustes", "configuracion", "consola", "shell", "glass tv", "conexión de au", "conexion de au", "reproductor mu")
    val priority = arrayOf("smarttube", "youtube", "disney", "max", "hbo", "prime", "netflix", "spotify", "magis", "stremio", "plex")
    val list = ArrayList<AppItem>()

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
