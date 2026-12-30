package io.github.fernandorodriguezg.patadeperro.data

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow

/** Stores the settings encrypted. Create only one per file. Reading and writing can throw `IOException`. */
class SettingsStore internal constructor(context: Context, name: String, scope: CoroutineScope) {
    constructor(context: Context) : this(context, "settings", CoroutineScope(Dispatchers.IO + SupervisorJob()))

    private val store = DataStoreFactory.create(
        serializer = SettingsSerializer(SecretBox(KeystoreKey(name)::getOrCreate)),
        corruptionHandler = ReplaceFileCorruptionHandler { Settings() },
        scope = scope,
        produceFile = { context.dataStoreFile(name) },
    )

    val settings: Flow<Settings> = store.data

    suspend fun update(change: (Settings) -> Settings) {
        store.updateData { change(it) }
    }
}
