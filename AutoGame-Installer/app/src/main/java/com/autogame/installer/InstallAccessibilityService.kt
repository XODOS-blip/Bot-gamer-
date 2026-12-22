package com.autogame.installer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * AccessibilityService focused on Google Play Store (com.android.vending).
 *
 * It watches window content changes while a target package is being installed
 * and uses AccessibilityBot to click safe Install / Update buttons.
 *
 * Communication with InstallManager is done via static volatile fields
 * (simple and sufficient for this single-process app).
 */
class InstallAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "InstallA11yService"
        private const val PLAY_STORE_PACKAGE = "com.android.vending"

        // Set by InstallManager when starting an install
        @Volatile
        var currentTargetPackage: String? = null

        @Volatile
        var currentItemId: String? = null

        // Reported back by the service
        @Volatile
        var lastReportedStatus: InstallStatus? = null

        @Volatile
        var lastReportedItemId: String? = null

        @Volatile
        var lastErrorMessage: String? = null

        // Debounce: avoid repeated clicks
        @Volatile
        private var lastActionTimeMs: Long = 0
        private const val ACTION_COOLDOWN_MS = 3_000L

        fun clearReport() {
            lastReportedStatus = null
            lastReportedItemId = null
            lastErrorMessage = null
        }

        fun report(status: InstallStatus, itemId: String?, message: String? = null) {
            lastReportedStatus = status
            lastReportedItemId = itemId
            lastErrorMessage = message
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_VIEW_CLICKED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
            packageNames = arrayOf(PLAY_STORE_PACKAGE)
        }
        serviceInfo = info
        Log.i(TAG, "Servicio de Accesibilidad conectado")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != PLAY_STORE_PACKAGE) return

        val target = currentTargetPackage
        val itemId = currentItemId
        if (target == null || itemId == null) return

        // Only react to relevant event types
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                handlePlayStoreWindow()
            }
        }
    }

    private fun handlePlayStoreWindow() {
        val now = System.currentTimeMillis()
        if (now - lastActionTimeMs < ACTION_COOLDOWN_MS) return

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return

        try {
            val result = AccessibilityBot.scanAndAct(root)

            when {
                result.alreadyInstalled -> {
                    report(InstallStatus.INSTALLED, currentItemId, result.message)
                    Log.d(TAG, "Detectado como ya instalado")
                }
                result.needsUserConfirmation -> {
                    report(InstallStatus.NEEDS_CONFIRMATION, currentItemId, result.message)
                    Log.d(TAG, "Requiere confirmación del usuario: ${result.message}")
                    // Do NOT click further; user must act
                }
                result.actionTaken -> {
                    lastActionTimeMs = now
                    Log.d(TAG, "Acción realizada: ${result.buttonFound}")
                    // Stay in INSTALLING state; InstallManager will poll for package
                }
                else -> {
                    // No actionable button yet – keep waiting
                    Log.v(TAG, "Sin acción: ${result.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error manejando ventana de Play Store", e)
            report(InstallStatus.ERROR, currentItemId, e.message)
        } finally {
            try {
                root.recycle()
            } catch (_: Exception) {
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Servicio de Accesibilidad interrumpido")
    }

    override fun onDestroy() {
        super.onDestroy()
        currentTargetPackage = null
        currentItemId = null
        clearReport()
        Log.i(TAG, "Servicio de Accesibilidad destruido")
    }
}
