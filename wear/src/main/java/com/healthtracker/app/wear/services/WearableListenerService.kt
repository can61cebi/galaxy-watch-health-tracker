// wear/src/main/java/com/healthtracker/app/wear/services/WearableListenerService.kt
package com.healthtracker.app.wear.services

import android.util.Log
import com.google.android.gms.wearable.*

/**
 * Wearable Listener Service - Sistem tarafından yönetilen listener
 * Telefondan gelen mesajları dinler
 */
class WearableListenerService : com.google.android.gms.wearable.WearableListenerService() {

    companion object {
        private const val TAG = "WearableListener"
    }

    private lateinit var communicationService: DataCommunicationService

    override fun onCreate() {
        super.onCreate()
        communicationService = DataCommunicationService(this)
        Log.d(TAG, "WearableListenerService başlatıldı")
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        Log.d(TAG, "Mesaj alındı: ${messageEvent.path}")
        communicationService.onMessageReceived(messageEvent)
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        Log.d(TAG, "Data değişikliği algılandı")
        communicationService.onDataChanged(dataEvents)
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        super.onCapabilityChanged(capabilityInfo)
        Log.d(TAG, "Capability değişti: ${capabilityInfo.name}")
    }

    override fun onPeerConnected(peer: Node) {
        super.onPeerConnected(peer)
        Log.d(TAG, "Peer bağlandı: ${peer.displayName} (${peer.id})")
    }

    override fun onPeerDisconnected(peer: Node) {
        super.onPeerDisconnected(peer)
        Log.d(TAG, "Peer bağlantısı kesildi: ${peer.displayName} (${peer.id})")
    }

    override fun onDestroy() {
        communicationService.cleanup()
        super.onDestroy()
        Log.d(TAG, "WearableListenerService durduruldu")
    }
}
