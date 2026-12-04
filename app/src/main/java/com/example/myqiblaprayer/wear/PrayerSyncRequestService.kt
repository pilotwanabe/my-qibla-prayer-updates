package com.example.myqiblaprayer.wear

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/**
 * The watch sends [WatchSyncManager.REQUEST_PATH] when it is opened before a
 * schedule has arrived. Publish immediately so the Data Layer pushes it.
 */
class PrayerSyncRequestService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WatchSyncManager.REQUEST_PATH) return
        runBlocking {
            runCatching { WatchSyncManager.publish(applicationContext) }
                .onFailure { error -> Log.w(TAG, "Watch requested a sync and the push failed", error) }
        }
    }

    private companion object {
        const val TAG = "PrayerSyncRequest"
    }
}
