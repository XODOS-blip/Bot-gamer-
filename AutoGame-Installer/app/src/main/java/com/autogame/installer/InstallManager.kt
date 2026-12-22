package com.autogame.installer

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Orchestrates the sequential installation queue.
 * Opens Play Store links and coordinates with the AccessibilityService.
 */
class InstallManager(private val context: Context) {

    companion object {
        private const val TAG = "InstallManager"
        private const val INSTALL_TIMEOUT_MS = 180_000L // 3 minutes per app
        private const val POLL_INTERVAL_MS = 2_000L
        private const val POST_OPEN_DELAY_MS = 2_500L
    }

    enum class QueueState {
        IDLE,
        RUNNING,
        PAUSED,
        CANCELLED
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var queueJob: Job? = null

    val queue = InstallQueue()

    private val _queueState = MutableStateFlow(QueueState.IDLE)
    val queueState: StateFlow<QueueState> = _queueState.asStateFlow()

    private var currentItemId: String? = null

    fun start() {
        if (_queueState.value == QueueState.RUNNING) return
        if (queue.isEmpty()) return

        _queueState.value = QueueState.RUNNING
        queueJob = scope.launch {
            processQueue()
        }
    }

    fun pause() {
        if (_queueState.value == QueueState.RUNNING) {
            _queueState.value = QueueState.PAUSED
            Log.d(TAG, "Cola pausada")
        }
    }

    fun resume() {
        if (_queueState.value == QueueState.PAUSED) {
            _queueState.value = QueueState.RUNNING
            if (queueJob == null || queueJob?.isActive != true) {
                queueJob = scope.launch { processQueue() }
            }
            Log.d(TAG, "Cola reanudada")
        }
    }

    fun cancel() {
        _queueState.value = QueueState.CANCELLED
        queueJob?.cancel()
        queueJob = null
        currentItemId?.let { id ->
            val item = queue.getById(id)
            if (item != null && item.status != InstallStatus.INSTALLED) {
                queue.updateStatus(id, InstallStatus.CANCELLED)
            }
        }
        currentItemId = null
        // Mark remaining waiting items as cancelled
        queue.items.filter { it.status == InstallStatus.WAITING }.forEach {
            queue.updateStatus(it.id, InstallStatus.CANCELLED)
        }
        _queueState.value = QueueState.IDLE
        Log.d(TAG, "Cola cancelada")
    }

    private suspend fun processQueue() {
        while (currentCoroutineContext().isActive) {
            when (_queueState.value) {
                QueueState.PAUSED -> {
                    delay(500)
                    continue
                }
                QueueState.CANCELLED, QueueState.IDLE -> break
                QueueState.RUNNING -> { /* proceed */ }
            }

            val next = queue.getNextWaiting()
            if (next == null) {
                _queueState.value = QueueState.IDLE
                currentItemId = null
                Log.d(TAG, "Cola completada")
                break
            }

            currentItemId = next.id
            processItem(next)
        }
    }

    private suspend fun processItem(item: InstallItem) {
        try {
            queue.updateStatus(item.id, InstallStatus.PREPARING)

            // Check if already installed
            if (isPackageInstalled(item.packageName)) {
                queue.updateStatus(item.id, InstallStatus.INSTALLED)
                return
            }

            queue.updateStatus(item.id, InstallStatus.OPENING_PLAY)
            openPlayStore(item.url)

            delay(POST_OPEN_DELAY_MS)

            // Notify accessibility service that we are waiting for this package
            InstallAccessibilityService.currentTargetPackage = item.packageName
            InstallAccessibilityService.currentItemId = item.id

            queue.updateStatus(item.id, InstallStatus.INSTALLING)

            // Poll until installed, timeout, or needs confirmation / error.
            // Pausing keeps this same item active; it must not be skipped on resume.
            var activeElapsedMs = 0L
            var lastTickMs = System.currentTimeMillis()
            var needsConfirmationReported = false

            while (currentCoroutineContext().isActive) {
                when (_queueState.value) {
                    QueueState.PAUSED -> {
                        delay(500)
                        lastTickMs = System.currentTimeMillis()
                        continue
                    }
                    QueueState.CANCELLED, QueueState.IDLE -> return
                    QueueState.RUNNING -> Unit
                }

                val now = System.currentTimeMillis()
                activeElapsedMs += now - lastTickMs
                lastTickMs = now

                if (isPackageInstalled(item.packageName)) {
                    queue.updateStatus(item.id, InstallStatus.INSTALLED)
                    InstallAccessibilityService.currentTargetPackage = null
                    InstallAccessibilityService.currentItemId = null
                    return
                }

                // Check if accessibility service reported a status change
                val serviceStatus = InstallAccessibilityService.lastReportedStatus
                val serviceItemId = InstallAccessibilityService.lastReportedItemId

                if (serviceItemId == item.id && serviceStatus != null) {
                    when (serviceStatus) {
                        InstallStatus.NEEDS_CONFIRMATION -> {
                            if (!needsConfirmationReported) {
                                queue.updateStatus(item.id, InstallStatus.NEEDS_CONFIRMATION)
                                needsConfirmationReported = true
                                // Wait for user to confirm; keep polling for install
                            }
                        }
                        InstallStatus.ERROR -> {
                            queue.updateStatus(
                                item.id,
                                InstallStatus.ERROR,
                                InstallAccessibilityService.lastErrorMessage
                            )
                            InstallAccessibilityService.clearReport()
                            InstallAccessibilityService.currentTargetPackage = null
                            InstallAccessibilityService.currentItemId = null
                            return
                        }
                        InstallStatus.INSTALLED -> {
                            queue.updateStatus(item.id, InstallStatus.INSTALLED)
                            InstallAccessibilityService.clearReport()
                            InstallAccessibilityService.currentTargetPackage = null
                            InstallAccessibilityService.currentItemId = null
                            return
                        }
                        else -> {}
                    }
                }

                if (activeElapsedMs > INSTALL_TIMEOUT_MS) {
                    if (isPackageInstalled(item.packageName)) {
                        queue.updateStatus(item.id, InstallStatus.INSTALLED)
                    } else {
                        queue.updateStatus(
                            item.id,
                            InstallStatus.ERROR,
                            "Tiempo de espera agotado. Puede requerir confirmación manual."
                        )
                    }
                    InstallAccessibilityService.currentTargetPackage = null
                    InstallAccessibilityService.currentItemId = null
                    InstallAccessibilityService.clearReport()
                    return
                }

                delay(POLL_INTERVAL_MS)
            }

            // If we exited because of pause/cancel
            if (_queueState.value != QueueState.RUNNING) {
                if (!isPackageInstalled(item.packageName) &&
                    item.status != InstallStatus.INSTALLED
                ) {
                    // Leave status as-is or mark cancelled if cancelled
                }
            }
        } catch (e: CancellationException) {
            // Cancellation is an intentional user action; do not turn it into an error.
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error procesando ${item.packageName}", e)
            queue.updateStatus(item.id, InstallStatus.ERROR, e.message)
            InstallAccessibilityService.currentTargetPackage = null
            InstallAccessibilityService.currentItemId = null
            InstallAccessibilityService.clearReport()
        }
    }

    private fun openPlayStore(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.android.vending")
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback without package restriction
            try {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (e2: Exception) {
                Log.e(TAG, "No se pudo abrir Play Store", e2)
            }
        }
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val expected = "${context.packageName}/${InstallAccessibilityService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun retry(id: String) {
        val item = queue.getById(id) ?: return
        if (item.status == InstallStatus.ERROR ||
            item.status == InstallStatus.CANCELLED ||
            item.status == InstallStatus.NEEDS_CONFIRMATION
        ) {
            queue.resetToWaiting(id)
            if (_queueState.value == QueueState.IDLE) {
                start()
            }
        }
    }
}
