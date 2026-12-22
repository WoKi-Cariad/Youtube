package de.woki92.ytwrapper

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.sessionDataStore by preferencesDataStore(name = "session")

/** F9: remembers the last YouTube page for [Config.SESSION_RESTORE_MS]. All I/O is off the main thread. */
class SessionStore(private val context: Context) {

    suspend fun lastUrl(): String? {
        val prefs = context.sessionDataStore.data.first()
        val url = prefs[KEY_URL] ?: return null
        val savedAt = prefs[KEY_SAVED_AT] ?: return null
        val fresh = System.currentTimeMillis() - savedAt < Config.SESSION_RESTORE_MS
        return url.takeIf { fresh && it.startsWith(Config.YOUTUBE_ORIGIN) }
    }

    suspend fun save(url: String?) {
        if (url == null || !url.startsWith(Config.YOUTUBE_ORIGIN)) return
        context.sessionDataStore.edit {
            it[KEY_URL] = url
            it[KEY_SAVED_AT] = System.currentTimeMillis()
        }
    }

    private companion object {
        val KEY_URL = stringPreferencesKey("last_url")
        val KEY_SAVED_AT = longPreferencesKey("saved_at")
    }
}
