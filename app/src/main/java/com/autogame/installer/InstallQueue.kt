package com.autogame.installer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Thread-safe queue that holds the list of games to install.
 * Emits state updates so the UI can react.
 */
class InstallQueue {

    private val _items = CopyOnWriteArrayList<InstallItem>()
    private val _state = MutableStateFlow<List<InstallItem>>(emptyList())
    val state: StateFlow<List<InstallItem>> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = _history.asStateFlow()

    val items: List<InstallItem>
        get() = _items.toList()

    val size: Int
        get() = _items.size

    fun isEmpty(): Boolean = _items.isEmpty()

    fun add(item: InstallItem): Boolean {
        if (_items.any { it.packageName == item.packageName }) {
            return false
        }
        _items.add(item)
        emit()
        log("Agregado: ${item.packageName}")
        return true
    }

    fun remove(id: String) {
        val removed = _items.removeAll { it.id == id }
        if (removed) {
            emit()
            log("Eliminado de la cola")
        }
    }

    fun clear() {
        _items.clear()
        emit()
        log("Cola limpiada")
    }

    fun updateStatus(id: String, status: InstallStatus, errorMessage: String? = null) {
        val index = _items.indexOfFirst { it.id == id }
        if (index >= 0) {
            val old = _items[index]
            _items[index] = old.copy(status = status, errorMessage = errorMessage)
            emit()
            val msg = when (status) {
                InstallStatus.PREPARING -> "Preparando ${old.packageName}"
                InstallStatus.OPENING_PLAY -> "Abriendo Play Store: ${old.packageName}"
                InstallStatus.INSTALLING -> "Instalando ${old.packageName}…"
                InstallStatus.INSTALLED -> "✓ Instalado: ${old.packageName}"
                InstallStatus.NEEDS_CONFIRMATION -> "⚠ Requiere confirmación: ${old.packageName}"
                InstallStatus.ERROR -> "✗ Error: ${old.packageName} — ${errorMessage ?: "desconocido"}"
                InstallStatus.CANCELLED -> "Cancelado: ${old.packageName}"
                else -> null
            }
            msg?.let { log(it) }
        }
    }

    fun getNextWaiting(): InstallItem? {
        return _items.firstOrNull { it.status == InstallStatus.WAITING }
    }

    fun getById(id: String): InstallItem? {
        return _items.find { it.id == id }
    }

    fun resetToWaiting(id: String) {
        updateStatus(id, InstallStatus.WAITING)
    }

    fun countByStatus(status: InstallStatus): Int {
        return _items.count { it.status == status }
    }

    fun completedCount(): Int {
        return _items.count {
            it.status == InstallStatus.INSTALLED ||
                it.status == InstallStatus.ERROR ||
                it.status == InstallStatus.CANCELLED
        }
    }

    private fun emit() {
        _state.value = _items.toList()
    }

    private fun log(message: String) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        val entry = "[$timestamp] $message"
        val current = _history.value.toMutableList()
        current.add(0, entry)
        if (current.size > 50) {
            current.removeAt(current.lastIndex)
        }
        _history.value = current
    }

    fun clearHistory() {
        _history.value = emptyList()
    }
}
