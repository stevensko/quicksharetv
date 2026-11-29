package com.quickshare.tv

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists Auto-Accept All and Favorite (Trusted) device names in SharedPreferences
 * and exposes reactive [StateFlow]s shared between [QuickShareService] and [MainActivity].
 */
object TrustedDevicesStore {
    private const val PREFS_NAME = "quick_share_trusted_devices"
    private const val KEY_AUTO_ACCEPT_ALL = "auto_accept_all"
    private const val KEY_FAVORITE_DEVICES = "favorite_devices"

    private val initLock = Any()

    @Volatile
    private var initialized = false

    private val _autoAcceptAll = MutableStateFlow(false)
    val autoAcceptAll: StateFlow<Boolean> = _autoAcceptAll.asStateFlow()

    private val _favoriteDevices = MutableStateFlow<Set<String>>(emptySet())
    val favoriteDevices: StateFlow<Set<String>> = _favoriteDevices.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            _autoAcceptAll.value = prefs.getBoolean(KEY_AUTO_ACCEPT_ALL, false)
            val saved = prefs.getStringSet(KEY_FAVORITE_DEVICES, emptySet())
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()
            _favoriteDevices.value = saved
            initialized = true
        }
    }

    fun isAutoAcceptAll(context: Context): Boolean {
        ensureInitialized(context)
        return _autoAcceptAll.value
    }

    fun setAutoAcceptAll(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        _autoAcceptAll.value = enabled
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
                putBoolean(KEY_AUTO_ACCEPT_ALL, enabled)
            }
    }

    fun isFavorite(context: Context, deviceName: String): Boolean {
        ensureInitialized(context)
        val normalized = deviceName.trim()
        if (normalized.isEmpty()) return false
        return _favoriteDevices.value.any { it.equals(normalized, ignoreCase = true) }
    }

    fun shouldAutoAccept(context: Context, senderName: String): Boolean {
        ensureInitialized(context)
        return _autoAcceptAll.value || isFavorite(context, senderName)
    }

    fun addFavorite(context: Context, deviceName: String) {
        ensureInitialized(context)
        val normalized = deviceName.trim()
        if (normalized.isEmpty()) return
        synchronized(initLock) {
            val updated = _favoriteDevices.value
                .filterNot { it.equals(normalized, ignoreCase = true) }
                .toMutableSet()
                .apply { add(normalized) }
            _favoriteDevices.value = updated
            persistFavorites(context, updated)
        }
    }

    fun removeFavorite(context: Context, deviceName: String) {
        ensureInitialized(context)
        val normalized = deviceName.trim()
        synchronized(initLock) {
            val updated = _favoriteDevices.value
                .filterNot { it.equals(normalized, ignoreCase = true) }
                .toSet()
            _favoriteDevices.value = updated
            persistFavorites(context, updated)
        }
    }

    fun clearAllFavorites(context: Context) {
        ensureInitialized(context)
        synchronized(initLock) {
            _favoriteDevices.value = emptySet()
            persistFavorites(context, emptySet())
        }
    }

    private fun persistFavorites(context: Context, devices: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                putStringSet(KEY_FAVORITE_DEVICES, devices.toSet())
            }
    }
}
