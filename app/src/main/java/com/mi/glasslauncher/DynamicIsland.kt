package com.mi.glasslauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

class DynamicIslandController(private val ctx: Context) {

    val rootPill: LinearLayout
    private val titleView: TextView
    private val artistView: TextView
    private val controlsBox: LinearLayout
    private val playPauseBtn: TextView
    private var activeController: MediaController? = null
    private var isExpanded = false

        private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()
    private fun glass(r: Float, f: String, s: String, w: Int) = android.graphics.drawable.GradientDrawable().apply { cornerRadius = r; setColor(Color.parseColor(f)); setStroke(dp(w), Color.parseColor(s)) }

    init {
        rootPill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = glass(dp(26).toFloat(), "#CC0A0D14", "#55FFFFFF", 2)
        }

        val dot = TextView(ctx).apply {
            text = "♫"
            setTextColor(Color.parseColor("#30D158"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }
        rootPill.addView(dot)

        val textCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titleView = TextView(ctx).apply {
            text = "Glass TV"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        artistView = TextView(ctx).apply {
            text = ""
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        textCol.addView(titleView)
        textCol.addView(artistView)
        rootPill.addView(textCol, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })

        controlsBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }

        val prevBtn = createMediaBtn("⏮") { activeController?.transportControls?.skipToPrevious() }
        playPauseBtn = createMediaBtn("⏯") {
            val state = activeController?.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) activeController?.transportControls?.pause()
            else activeController?.transportControls?.play()
        }
        val nextBtn = createMediaBtn("⏭") { activeController?.transportControls?.skipToNext() }

        controlsBox.addView(prevBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) } as ViewGroup.LayoutParams)
        controlsBox.addView(playPauseBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(6) } as ViewGroup.LayoutParams)
        controlsBox.addView(nextBtn, LinearLayout.LayoutParams(dp(34), dp(34)) as ViewGroup.LayoutParams)
        rootPill.addView(controlsBox)
    }

    private fun createMediaBtn(symbol: String, action: () -> Unit): TextView {
        return TextView(ctx).apply {
            text = symbol
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            background = glass(dp(17).toFloat(), "#22FFFFFF", "#44FFFFFF", 1)
            setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.scaleX = 1.15f
                    v.scaleY = 1.15f
                    v.background = glass(dp(17).toFloat(), "#66FFFFFF", "#FFFFFFFF", 2)
                } else {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    v.background = glass(dp(17).toFloat(), "#22FFFFFF", "#44FFFFFF", 1)
                }
            }
            setOnClickListener { action() }
        }
    }

    fun refresh() {
        try {
            val mgr = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(ctx, MediaListener::class.java)
            val sessions = mgr.getActiveSessions(comp)
            activeController = if (sessions.isNotEmpty()) sessions[0] else null
            val meta = activeController?.metadata
            val song = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)

            if (!song.isNullOrEmpty()) {
                titleView.text = song
                titleView.maxWidth = dp(240)
                artistView.text = if (!artist.isNullOrEmpty()) artist else "Reproduciendo"
                artistView.maxWidth = dp(240)
                artistView.visibility = View.VISIBLE
                controlsBox.visibility = View.VISIBLE
                val playing = activeController?.playbackState?.state == PlaybackState.STATE_PLAYING
                playPauseBtn.text = if (playing) "⏸" else "▶"
                if (!isExpanded) {
                    isExpanded = true
                    rootPill.animate().scaleX(1.04f).scaleY(1.04f).setDuration(250).start()
                }
            } else {
                collapse()
            }
        } catch (_: Exception) {
            collapse()
        }
    }

    private fun collapse() {
        titleView.text = "Glass TV"
        artistView.visibility = View.GONE
        controlsBox.visibility = View.GONE
        if (isExpanded) {
            isExpanded = false
            rootPill.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
        }
    }
}
