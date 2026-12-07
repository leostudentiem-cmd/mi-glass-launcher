package com.mi.glasslauncher

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService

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
        try {
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {}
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
