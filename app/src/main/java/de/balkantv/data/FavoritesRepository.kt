package de.balkantv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.balkanTvDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "balkan_tv_preferences"
)

data class PlaybackSettings(
    val autoPlayLastChannel: Boolean = true,
    val autoRetryOnError: Boolean = true,
    val upscalerEnabled: Boolean = true,
    val lastChannelUrl: String? = null
)

/**
 * Persists favorite channels and playback preferences locally via Jetpack DataStore.
 */
class FavoritesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.balkanTvDataStore)

    private object Keys {
        val FAVORITE_URLS = stringSetPreferencesKey("favorite_channel_urls")
        val AUTO_PLAY_LAST = booleanPreferencesKey("auto_play_last_channel")
        val AUTO_RETRY = booleanPreferencesKey("auto_retry_on_error")
        val UPSCALER_ENABLED = booleanPreferencesKey("cas_upscaler_enabled")
        val LAST_CHANNEL_URL = stringPreferencesKey("last_channel_url")
    }

    val favoriteUrls: Flow<Set<String>> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[Keys.FAVORITE_URLS] ?: emptySet() }

    val playbackSettings: Flow<PlaybackSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            PlaybackSettings(
                autoPlayLastChannel = prefs[Keys.AUTO_PLAY_LAST] ?: true,
                autoRetryOnError = prefs[Keys.AUTO_RETRY] ?: true,
                upscalerEnabled = prefs[Keys.UPSCALER_ENABLED] ?: true,
                lastChannelUrl = prefs[Keys.LAST_CHANNEL_URL]
            )
        }

    suspend fun toggleFavorite(streamUrl: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_URLS] ?: emptySet()
            prefs[Keys.FAVORITE_URLS] = if (streamUrl in current) {
                current - streamUrl
            } else {
                current + streamUrl
            }
        }
    }

    suspend fun clearFavorites() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.FAVORITE_URLS)
        }
    }

    suspend fun setAutoPlayLastChannel(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_PLAY_LAST] = enabled
        }
    }

    suspend fun setAutoRetryOnError(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_RETRY] = enabled
        }
    }

    suspend fun setUpscalerEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.UPSCALER_ENABLED] = enabled
        }
    }

    suspend fun setLastChannelUrl(streamUrl: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_CHANNEL_URL] = streamUrl
        }
    }
}
