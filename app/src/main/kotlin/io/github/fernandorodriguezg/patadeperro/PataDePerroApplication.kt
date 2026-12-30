package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.RequiresPermission
import io.github.fernandorodriguezg.patadeperro.data.SettingsStore
import io.github.fernandorodriguezg.patadeperro.data.StreamTarget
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                form.fill(store.settings.first().stream)
            } catch (exception: IOException) {
                Log.e(TAG, "Could not read the settings", exception)
            }
        }
    }

    /** Remembers what is in the form, so that the user does not have to type it again. */
    fun saveForm() {
        val target = form.toTarget()
        scope.launch {
            try {
                store.update { it.copy(stream = target) }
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
