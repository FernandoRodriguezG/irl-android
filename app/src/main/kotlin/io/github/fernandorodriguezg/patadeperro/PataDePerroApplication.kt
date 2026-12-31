package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fernandorodriguezg.patadeperro.data.AdaptiveBitrateMode
import io.github.fernandorodriguezg.patadeperro.data.Settings
import io.github.fernandorodriguezg.patadeperro.data.SettingsStore
import io.github.fernandorodriguezg.patadeperro.data.StreamTarget
import io.github.fernandorodriguezg.patadeperro.data.VideoQuality
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.protocol.AdaptiveBitrate
import io.github.fernandorodriguezg.patadeperro.protocol.MoblinLinkException
import io.github.fernandorodriguezg.patadeperro.streaming.LiveStatus
import io.github.fernandorodriguezg.patadeperro.streaming.StreamEngine
import io.github.fernandorodriguezg.patadeperro.streaming.StreamSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

/** Holds what the activity and the service share. Android creates it once per process. */
class PataDePerroApplication : Application() {
    val engine by lazy { StreamEngine(this) }
    val form = LiveForm()
    var quality by mutableStateOf(VideoQuality())
        private set
    /** An opened link that waits for the answer of the user. */
    var link by mutableStateOf<LinkImport?>(null)
        private set
    var linkProblem by mutableStateOf<String?>(null)
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                val settings = store.settings.first()
                form.fill(settings.stream)
                quality = settings.quality
                applyStabilization()
            } catch (exception: IOException) {
                Log.e(TAG, "Could not read the settings", exception)
            }
        }
    }

    /** Remembers what is in the form, so that the user does not have to type it again. */
    fun saveForm() {
        form.hideSecrets()
        val target = form.toTarget()
        save { it.copy(stream = target) }
    }

    /** Shows what a `moblin://` link would change. */
    fun openLink(text: String) {
        closeLink()
        try {
            link = LinkImport.parse(text, quality)
        } catch (exception: MoblinLinkException) {
            linkProblem = exception.message
        }
    }

    fun acceptLink() {
        val accepted = link
        closeLink()
        if (engine.live.value.status != LiveStatus.OFF) {
            linkProblem = getString(R.string.link_live)
        } else if (accepted != null) {
            val address = accepted.address
            form.fill(StreamTarget(address.server, address.key, form.isPortrait, address.passphrase))
            saveForm()
            changeQuality(accepted.quality)
        }
    }

    fun closeLink() {
        link = null
        linkProblem = null
    }

    fun changeQuality(quality: VideoQuality) {
        this.quality = quality
        applyStabilization()
        save { it.copy(quality = quality) }
    }

    private fun applyStabilization() = engine.adjustCamera { it.copy(isStabilized = quality.isStabilized) }

    /** What the user chose, for the next stream. */
    fun streamSettings() = StreamSettings(
        size = VideoSize(quality.height * 16 / 9, quality.height),
        isPortrait = form.isPortrait,
        fps = quality.fps,
        videoBitrate = quality.bitrate,
        adaptiveBitrate = when (quality.adaptiveBitrate) {
            AdaptiveBitrateMode.OFF -> null
            AdaptiveBitrateMode.SLOW -> AdaptiveBitrate.Speed.SLOW
            AdaptiveBitrateMode.FAST -> AdaptiveBitrate.Speed.FAST
        },
    )

    private fun save(change: (Settings) -> Settings) {
        scope.launch {
            try {
                store.update(change)
            } catch (exception: IOException) {
                Log.e(TAG, "Could not save the settings", exception)
            }
        }
    }

    /** Deletes the server and the stream key from the form and from storage. */
    fun forgetStream() {
        form.fill(StreamTarget())
        saveForm()
    }

    /** Goes live, with the service that keeps the stream running when the user leaves the app. */
    @RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
    fun startStream(address: String, settings: StreamSettings) {
        if (engine.startStream(address, settings)) {
            startForegroundService(StreamService.startIntent(this))
        }
    }
}

private const val TAG = "PataDePerro"

val Context.app: PataDePerroApplication
    get() = applicationContext as PataDePerroApplication
