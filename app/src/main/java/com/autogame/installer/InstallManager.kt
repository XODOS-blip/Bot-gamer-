mport kotlinx.coroutines.isActive
package com.autogame.installer

mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
import android.content.Context
mport kotlinx.coroutines.isActive
import android.content.Intent
mport kotlinx.coroutines.isActive
import android.content.pm.PackageManager
mport kotlinx.coroutines.isActive
import android.net.Uri
mport kotlinx.coroutines.isActive
import android.provider.Settings
mport kotlinx.coroutines.isActive
import android.util.Log
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.CoroutineScope
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.SupervisorJob
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.StateFlow
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.asStateFlow
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
mport kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
/**
mport kotlinx.coroutines.isActive
 * Orchestrates the sequential installation queue.
mport kotlinx.coroutines.isActive
 * Opens Play Store links and coordinates with the AccessibilityService.
mport kotlinx.coroutines.isActive
 */
mport kotlinx.coroutines.isActive
class InstallManager(private val context: Context) {
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    companion object {
mport kotlinx.coroutines.isActive
        private const val TAG = "InstallManager"
mport kotlinx.coroutines.isActive
        private const val INSTALL_TIMEOUT_MS = 180_000L // 3 minutes per app
mport kotlinx.coroutines.isActive
        private const val POLL_INTERVAL_MS = 2_000L
mport kotlinx.coroutines.isActive
        private const val POST_OPEN_DELAY_MS = 2_500L
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    enum class QueueState {
mport kotlinx.coroutines.isActive
        IDLE,
mport kotlinx.coroutines.isActive
        RUNNING,
mport kotlinx.coroutines.isActive
        PAUSED,
mport kotlinx.coroutines.isActive
        CANCELLED
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
mport kotlinx.coroutines.isActive
    private var queueJob: Job? = null
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    val queue = InstallQueue()
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private val _queueState = MutableStateFlow(QueueState.IDLE)
mport kotlinx.coroutines.isActive
    val queueState: StateFlow<QueueState> = _queueState.asStateFlow()
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private var currentItemId: String? = null
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun start() {
mport kotlinx.coroutines.isActive
        if (_queueState.value == QueueState.RUNNING) return
mport kotlinx.coroutines.isActive
        if (queue.isEmpty()) return
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
        _queueState.value = QueueState.RUNNING
mport kotlinx.coroutines.isActive
        queueJob = scope.launch {
mport kotlinx.coroutines.isActive
            processQueue()
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun pause() {
mport kotlinx.coroutines.isActive
        if (_queueState.value == QueueState.RUNNING) {
mport kotlinx.coroutines.isActive
            _queueState.value = QueueState.PAUSED
mport kotlinx.coroutines.isActive
            Log.d(TAG, "Cola pausada")
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun resume() {
mport kotlinx.coroutines.isActive
        if (_queueState.value == QueueState.PAUSED) {
mport kotlinx.coroutines.isActive
            _queueState.value = QueueState.RUNNING
mport kotlinx.coroutines.isActive
            if (queueJob == null || queueJob?.isActive != true) {
mport kotlinx.coroutines.isActive
                queueJob = scope.launch { processQueue() }
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
            Log.d(TAG, "Cola reanudada")
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun cancel() {
mport kotlinx.coroutines.isActive
        _queueState.value = QueueState.CANCELLED
mport kotlinx.coroutines.isActive
        queueJob?.cancel()
mport kotlinx.coroutines.isActive
        queueJob = null
mport kotlinx.coroutines.isActive
        currentItemId?.let { id ->
mport kotlinx.coroutines.isActive
            val item = queue.getById(id)
mport kotlinx.coroutines.isActive
            if (item != null && item.status != InstallStatus.INSTALLED) {
mport kotlinx.coroutines.isActive
                queue.updateStatus(id, InstallStatus.CANCELLED)
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
        currentItemId = null
mport kotlinx.coroutines.isActive
        // Mark remaining waiting items as cancelled
mport kotlinx.coroutines.isActive
        queue.items.filter { it.status == InstallStatus.WAITING }.forEach {
mport kotlinx.coroutines.isActive
            queue.updateStatus(it.id, InstallStatus.CANCELLED)
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
        _queueState.value = QueueState.IDLE
mport kotlinx.coroutines.isActive
        Log.d(TAG, "Cola cancelada")
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private suspend fun processQueue() {
mport kotlinx.coroutines.isActive
        while (currentCoroutineContext().isActive) {
mport kotlinx.coroutines.isActive
            when (_queueState.value) {
mport kotlinx.coroutines.isActive
                QueueState.PAUSED -> {
mport kotlinx.coroutines.isActive
                    delay(500)
mport kotlinx.coroutines.isActive
                    continue
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive
                QueueState.CANCELLED, QueueState.IDLE -> break
mport kotlinx.coroutines.isActive
                QueueState.RUNNING -> { /* proceed */ }
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            val next = queue.getNextWaiting()
mport kotlinx.coroutines.isActive
            if (next == null) {
mport kotlinx.coroutines.isActive
                _queueState.value = QueueState.IDLE
mport kotlinx.coroutines.isActive
                currentItemId = null
mport kotlinx.coroutines.isActive
                Log.d(TAG, "Cola completada")
mport kotlinx.coroutines.isActive
                break
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            currentItemId = next.id
mport kotlinx.coroutines.isActive
            processItem(next)
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private suspend fun processItem(item: InstallItem) {
mport kotlinx.coroutines.isActive
        try {
mport kotlinx.coroutines.isActive
            queue.updateStatus(item.id, InstallStatus.PREPARING)
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            // Check if already installed
mport kotlinx.coroutines.isActive
            if (isPackageInstalled(item.packageName)) {
mport kotlinx.coroutines.isActive
                queue.updateStatus(item.id, InstallStatus.INSTALLED)
mport kotlinx.coroutines.isActive
                return
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            queue.updateStatus(item.id, InstallStatus.OPENING_PLAY)
mport kotlinx.coroutines.isActive
            openPlayStore(item.url)
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            delay(POST_OPEN_DELAY_MS)
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            // Notify accessibility service that we are waiting for this package
mport kotlinx.coroutines.isActive
            InstallAccessibilityService.currentTargetPackage = item.packageName
mport kotlinx.coroutines.isActive
            InstallAccessibilityService.currentItemId = item.id
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            queue.updateStatus(item.id, InstallStatus.INSTALLING)
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            // Poll until installed, timeout, or needs confirmation / error
mport kotlinx.coroutines.isActive
            val startTime = System.currentTimeMillis()
mport kotlinx.coroutines.isActive
            var needsConfirmationReported = false
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            while (currentCoroutineContext().isActive && _queueState.value == QueueState.RUNNING) {
mport kotlinx.coroutines.isActive
                if (isPackageInstalled(item.packageName)) {
mport kotlinx.coroutines.isActive
                    queue.updateStatus(item.id, InstallStatus.INSTALLED)
mport kotlinx.coroutines.isActive
                    InstallAccessibilityService.currentTargetPackage = null
mport kotlinx.coroutines.isActive
                    InstallAccessibilityService.currentItemId = null
mport kotlinx.coroutines.isActive
                    return
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
                // Check if accessibility service reported a status change
mport kotlinx.coroutines.isActive
                val serviceStatus = InstallAccessibilityService.lastReportedStatus
mport kotlinx.coroutines.isActive
                val serviceItemId = InstallAccessibilityService.lastReportedItemId
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
                if (serviceItemId == item.id && serviceStatus != null) {
mport kotlinx.coroutines.isActive
                    when (serviceStatus) {
mport kotlinx.coroutines.isActive
                        InstallStatus.NEEDS_CONFIRMATION -> {
mport kotlinx.coroutines.isActive
                            if (!needsConfirmationReported) {
mport kotlinx.coroutines.isActive
                                queue.updateStatus(item.id, InstallStatus.NEEDS_CONFIRMATION)
mport kotlinx.coroutines.isActive
                                needsConfirmationReported = true
mport kotlinx.coroutines.isActive
                                // Wait for user to confirm; keep polling for install
mport kotlinx.coroutines.isActive
                            }
mport kotlinx.coroutines.isActive
                        }
mport kotlinx.coroutines.isActive
                        InstallStatus.ERROR -> {
mport kotlinx.coroutines.isActive
                            queue.updateStatus(
mport kotlinx.coroutines.isActive
                                item.id,
mport kotlinx.coroutines.isActive
                                InstallStatus.ERROR,
mport kotlinx.coroutines.isActive
                                InstallAccessibilityService.lastErrorMessage
mport kotlinx.coroutines.isActive
                            )
mport kotlinx.coroutines.isActive
                            InstallAccessibilityService.clearReport()
mport kotlinx.coroutines.isActive
                            return
mport kotlinx.coroutines.isActive
                        }
mport kotlinx.coroutines.isActive
                        InstallStatus.INSTALLED -> {
mport kotlinx.coroutines.isActive
                            queue.updateStatus(item.id, InstallStatus.INSTALLED)
mport kotlinx.coroutines.isActive
                            InstallAccessibilityService.clearReport()
mport kotlinx.coroutines.isActive
                            return
mport kotlinx.coroutines.isActive
                        }
mport kotlinx.coroutines.isActive
                        else -> {}
mport kotlinx.coroutines.isActive
                    }
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
                if (System.currentTimeMillis() - startTime > INSTALL_TIMEOUT_MS) {
mport kotlinx.coroutines.isActive
                    if (isPackageInstalled(item.packageName)) {
mport kotlinx.coroutines.isActive
                        queue.updateStatus(item.id, InstallStatus.INSTALLED)
mport kotlinx.coroutines.isActive
                    } else {
mport kotlinx.coroutines.isActive
                        queue.updateStatus(
mport kotlinx.coroutines.isActive
                            item.id,
mport kotlinx.coroutines.isActive
                            InstallStatus.ERROR,
mport kotlinx.coroutines.isActive
                            "Tiempo de espera agotado. Puede requerir confirmación manual."
mport kotlinx.coroutines.isActive
                        )
mport kotlinx.coroutines.isActive
                    }
mport kotlinx.coroutines.isActive
                    InstallAccessibilityService.currentTargetPackage = null
mport kotlinx.coroutines.isActive
                    InstallAccessibilityService.currentItemId = null
mport kotlinx.coroutines.isActive
                    return
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
                delay(POLL_INTERVAL_MS)
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
            // If we exited because of pause/cancel
mport kotlinx.coroutines.isActive
            if (_queueState.value != QueueState.RUNNING) {
mport kotlinx.coroutines.isActive
                if (!isPackageInstalled(item.packageName) &&
mport kotlinx.coroutines.isActive
                    item.status != InstallStatus.INSTALLED
mport kotlinx.coroutines.isActive
                ) {
mport kotlinx.coroutines.isActive
                    // Leave status as-is or mark cancelled if cancelled
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
        } catch (e: Exception) {
mport kotlinx.coroutines.isActive
            Log.e(TAG, "Error procesando ${item.packageName}", e)
mport kotlinx.coroutines.isActive
            queue.updateStatus(item.id, InstallStatus.ERROR, e.message)
mport kotlinx.coroutines.isActive
            InstallAccessibilityService.currentTargetPackage = null
mport kotlinx.coroutines.isActive
            InstallAccessibilityService.currentItemId = null
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    private fun openPlayStore(url: String) {
mport kotlinx.coroutines.isActive
        try {
mport kotlinx.coroutines.isActive
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
mport kotlinx.coroutines.isActive
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
mport kotlinx.coroutines.isActive
                setPackage("com.android.vending")
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
            context.startActivity(intent)
mport kotlinx.coroutines.isActive
        } catch (e: Exception) {
mport kotlinx.coroutines.isActive
            // Fallback without package restriction
mport kotlinx.coroutines.isActive
            try {
mport kotlinx.coroutines.isActive
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
mport kotlinx.coroutines.isActive
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
mport kotlinx.coroutines.isActive
                }
mport kotlinx.coroutines.isActive
                context.startActivity(fallback)
mport kotlinx.coroutines.isActive
            } catch (e2: Exception) {
mport kotlinx.coroutines.isActive
                Log.e(TAG, "No se pudo abrir Play Store", e2)
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun isPackageInstalled(packageName: String): Boolean {
mport kotlinx.coroutines.isActive
        return try {
mport kotlinx.coroutines.isActive
            context.packageManager.getPackageInfo(packageName, 0)
mport kotlinx.coroutines.isActive
            true
mport kotlinx.coroutines.isActive
        } catch (e: PackageManager.NameNotFoundException) {
mport kotlinx.coroutines.isActive
            false
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun isAccessibilityServiceEnabled(): Boolean {
mport kotlinx.coroutines.isActive
        val expected = "${context.packageName}/${InstallAccessibilityService::class.java.canonicalName}"
mport kotlinx.coroutines.isActive
        val enabled = Settings.Secure.getString(
mport kotlinx.coroutines.isActive
            context.contentResolver,
mport kotlinx.coroutines.isActive
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
mport kotlinx.coroutines.isActive
        ) ?: return false
mport kotlinx.coroutines.isActive
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun openAccessibilitySettings() {
mport kotlinx.coroutines.isActive
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
mport kotlinx.coroutines.isActive
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
        context.startActivity(intent)
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive

mport kotlinx.coroutines.isActive
    fun retry(id: String) {
mport kotlinx.coroutines.isActive
        val item = queue.getById(id) ?: return
mport kotlinx.coroutines.isActive
        if (item.status == InstallStatus.ERROR ||
mport kotlinx.coroutines.isActive
            item.status == InstallStatus.CANCELLED ||
mport kotlinx.coroutines.isActive
            item.status == InstallStatus.NEEDS_CONFIRMATION
mport kotlinx.coroutines.isActive
        ) {
mport kotlinx.coroutines.isActive
            queue.resetToWaiting(id)
mport kotlinx.coroutines.isActive
            if (_queueState.value == QueueState.IDLE) {
mport kotlinx.coroutines.isActive
                start()
mport kotlinx.coroutines.isActive
            }
mport kotlinx.coroutines.isActive
        }
mport kotlinx.coroutines.isActive
    }
mport kotlinx.coroutines.isActive
}
