package com.brahm.dualspeaker

import android.content.Context
import android.media.*
import androidx.media3.common.AudioAttributes
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer

/** Two players, each asked to use a different Android output device. */
class AudioEngine(context: Context, private val onError: (String) -> Unit) {
    private val manager = context.getSystemService(AudioManager::class.java)
    val main = ExoPlayer.Builder(context).build()
    private val second = ExoPlayer.Builder(context).build()
    var dual = false
        private set

    init {
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        main.setAudioAttributes(attrs, true)
        main.setHandleAudioBecomingNoisy(true)
        second.setAudioAttributes(attrs, false)
        main.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(play: Boolean, reason: Int) { if (dual) second.playWhenReady = play }
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) { sync() }
            override fun onPlayerError(error: PlaybackException) = onError("Cannot play: ${error.errorCodeName}")
        })
    }

    fun outputs(): List<AudioDeviceInfo> = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    fun watch(changed: () -> Unit) = manager.registerAudioDeviceCallback(object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>) = changed()
        override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>) { main.pause(); changed() }
    }, Handler(Looper.getMainLooper()))

    /** Returns true only if Android exposes two separate outputs matching the selection. */
    fun route(addresses: List<String>): Boolean {
        val found = addresses.mapNotNull { a -> outputs().firstOrNull { it.address.equals(a, true) } }
        dual = found.size == 2 && found[0].id != found[1].id
        main.setPreferredAudioDevice(if (dual) found[0] else null)
        second.setPreferredAudioDevice(if (dual) found[1] else null)
        if (dual) sync() else second.pause()
        return dual
    }

    fun load(uris: List<Uri>) {
        val items = uris.map { MediaItem.fromUri(it) }
        for (p in listOf(main, second)) { p.setMediaItems(items); p.prepare() }
    }

    private fun sync() {
        if (!dual || main.mediaItemCount == 0) return
        second.seekTo(main.currentMediaItemIndex, main.currentPosition)
        second.playWhenReady = main.playWhenReady
    }

    fun toggle() { if (main.isPlaying) main.pause() else { sync(); main.play() } }
    fun next() { main.seekToNextMediaItem(); sync() }
    fun previous() { main.seekToPreviousMediaItem(); sync() }
    fun seek(ms: Long) { main.seekTo(ms); sync() }
    fun volume(v: Float) { main.volume = v; second.volume = v }
    fun release() { main.release(); second.release() }
}
