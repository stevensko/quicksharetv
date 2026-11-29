package com.quickshare.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            if (QuickSharePrefs.isAutoStartOnBootEnabled(context)) {
                Log.i(TAG, "Auto-starting QuickShareService after boot ($action)")
                runCatching {
                    QuickShareService.startReceiver(context)
                }.onFailure {
                    Log.e(TAG, "Failed to start QuickShareService on boot", it)
                }
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
