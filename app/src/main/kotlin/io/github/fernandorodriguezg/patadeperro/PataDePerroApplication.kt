package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.annotation.RequiresPermission
import io.github.fernandorodriguezg.patadeperro.streaming.StreamEngine
import io.github.fernandorodriguezg.patadeperro.streaming.StreamSettings

/** Holds what the activity and the service share. Android creates it once per process. */
class PataDePerroApplication : Application() {
    val engine by lazy { StreamEngine(this) }
    val form = LiveForm()

    /** Goes live, with the service that keeps the stream running when the user leaves the app. */
    @RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
    fun startStream(address: String, settings: StreamSettings) {
        if (engine.startStream(address, settings)) {
            startForegroundService(StreamService.startIntent(this))
        }
    }
}

val Context.app: PataDePerroApplication
    get() = applicationContext as PataDePerroApplication
