package com.autogame.installer

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Helper that inspects the accessibility node tree of Google Play Store
 * and performs allowed actions (clicking Install / Update buttons).
 *
 * IMPORTANT LIMITATIONS (by design, respecting Android security):
 * - Cannot bypass Google account confirmation dialogs that require explicit user action.
 * - Cannot dismiss system-protected permission dialogs automatically in a way that
 *   circumvents security policies.
 * - Cannot enter passwords or complete purchase flows.
 * - Only interacts with clearly identifiable "Install", "Update", "Aceptar", etc. buttons
 *   that are not behind authentication walls.
 */
object AccessibilityBot {

    private const val TAG = "AccessibilityBot"

    // Common button texts in multiple languages
    private val INSTALL_TEXTS = listOf(
        "install", "instalar", "installer", "installieren", "installa",
        "установить", "インストール", "설치", "instaliraj", "yükle"
    )

    private val UPDATE_TEXTS = listOf(
        "update", "actualizar", "mettre à jour", "aktualisieren", "aggiorna",
        "обновить", "更新", "업데이트"
    )

    private val OPEN_TEXTS = listOf(
        "open", "abrir", "ouvrir", "öffnen", "apri", "открыть", "開く", "열기"
    )

    private val ACCEPT_TEXTS = listOf(
        "accept", "aceptar", "accepter", "akzeptieren", "accetta",
        "принять", "同意", "동의"
    )

    private val CONTINUE_TEXTS = listOf(
        "continue", "continuar", "continuer", "weiter", "continua", "продолжить"
    )

    private val GOT_IT_TEXTS = listOf(
        "got it", "entendido", "ok", "aceptar", "d'accord"
    )

    // Texts that indicate a protected confirmation the user must complete
    private val PROTECTED_CONFIRMATION_TEXTS = listOf(
        "confirm", "confirmar", "purchase", "comprar", "buy", "pagar",
        "password", "contraseña", "sign in", "iniciar sesión", "verify",
        "verifica", "payment", "pago", "card", "tarjeta"
    )

    data class ScanResult(
        val actionTaken: Boolean = false,
        val needsUserConfirmation: Boolean = false,
        val alreadyInstalled: Boolean = false,
        val buttonFound: String? = null,
        val message: String? = null
    )

    /**
     * Scans the given root node and attempts a single safe action.
     * Returns what happened so the service can report status.
     */
    fun scanAndAct(root: AccessibilityNodeInfo?): ScanResult {
        if (root == null) return ScanResult(message = "Raíz nula")

        try {
            // 1. Check if already installed (Open button visible, no Install)
            if (hasButtonWithText(root, OPEN_TEXTS) &&
                !hasButtonWithText(root, INSTALL_TEXTS) &&
                !hasButtonWithText(root, UPDATE_TEXTS)
            ) {
                return ScanResult(alreadyInstalled = true, message = "Ya instalado (botón Abrir)")
            }

            // 2. Detect protected confirmation screens
            if (containsProtectedText(root)) {
                return ScanResult(
                    needsUserConfirmation = true,
                    message = "Pantalla de confirmación protegida detectada"
                )
            }

            // 3. Try to click Install
            val installNode = findClickableByTexts(root, INSTALL_TEXTS)
            if (installNode != null) {
                val clicked = performClick(installNode)
                installNode.recycle()
                if (clicked) {
                    Log.d(TAG, "Clic en Instalar")
                    return ScanResult(actionTaken = true, buttonFound = "Install")
                }
            }

            // 4. Try Update
            val updateNode = findClickableByTexts(root, UPDATE_TEXTS)
            if (updateNode != null) {
                val clicked = performClick(updateNode)
                updateNode.recycle()
                if (clicked) {
                    Log.d(TAG, "Clic en Actualizar")
                    return ScanResult(actionTaken = true, buttonFound = "Update")
                }
            }

            // 5. Try simple Accept / Continue / Got it (non-protected)
            val acceptNode = findClickableByTexts(root, ACCEPT_TEXTS + CONTINUE_TEXTS + GOT_IT_TEXTS)
            if (acceptNode != null) {
                // Extra safety: only if it does NOT look like a purchase dialog
                if (!containsProtectedText(root)) {
                    val clicked = performClick(acceptNode)
                    acceptNode.recycle()
                    if (clicked) {
                        Log.d(TAG, "Clic en Aceptar/Continuar")
                        return ScanResult(actionTaken = true, buttonFound = "Accept/Continue")
                    }
                } else {
                    acceptNode.recycle()
                    return ScanResult(
                        needsUserConfirmation = true,
                        message = "Confirmación protegida junto a botón Aceptar"
                    )
                }
            }

            return ScanResult(message = "No se encontró botón accionable")
        } catch (e: Exception) {
            Log.e(TAG, "Error en scanAndAct", e)
            return ScanResult(message = "Error: ${e.message}")
        }
    }

    private fun hasButtonWithText(root: AccessibilityNodeInfo, texts: List<String>): Boolean {
        return findClickableByTexts(root, texts) != null
    }

    private fun findClickableByTexts(
        root: AccessibilityNodeInfo,
        texts: List<String>
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                val nodeText = (node.text?.toString() ?: "") +
                    " " + (node.contentDescription?.toString() ?: "")
                val lower = nodeText.lowercase().trim()

                if (lower.isNotEmpty()) {
                    for (t in texts) {
                        if (lower == t || lower.contains(t)) {
                            // Prefer the clickable node or its clickable parent
                            val clickable = findClickableAncestor(node)
                            if (clickable != null) {
                                return AccessibilityNodeInfo.obtain(clickable)
                            }
                        }
                    }
                }

                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (e: Exception) {
                // Ignore individual node errors
            }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                return current
            }
            current = current.parent
            depth++
        }
        return if (node.isClickable && node.isEnabled) node else null
    }

    private fun performClick(node: AccessibilityNodeInfo): Boolean {
        return try {
            if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                // Try parent
                val parent = node.parent
                if (parent != null && parent.isClickable) {
                    val result = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    parent.recycle()
                    result
                } else {
                    false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al hacer clic", e)
            false
        }
    }

    private fun containsProtectedText(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var checked = 0

        while (queue.isNotEmpty() && checked < 80) {
            val node = queue.removeFirst()
            checked++
            try {
                val text = ((node.text?.toString() ?: "") +
                    " " + (node.contentDescription?.toString() ?: "")).lowercase()
                for (p in PROTECTED_CONFIRMATION_TEXTS) {
                    if (text.contains(p)) return true
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {
            }
        }
        return false
    }
}
