package com.autogame.installer

import java.util.UUID

enum class InstallStatus {
    WAITING,
    PREPARING,
    OPENING_PLAY,
    INSTALLING,
    INSTALLED,
    NEEDS_CONFIRMATION,
    ERROR,
    CANCELLED
}

data class InstallItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val packageName: String,
    var status: InstallStatus = InstallStatus.WAITING,
    var errorMessage: String? = null,
    var progress: Int = 0
) {
    companion object {
        private val PLAY_PACKAGE_REGEX = Regex(
            """(?:https?://)?(?:play\.google\.com/store/apps/details\?id=|market://details\?id=)([a-zA-Z0-9._]+)""",
            RegexOption.IGNORE_CASE
        )

        fun fromUrl(url: String): InstallItem? {
            val trimmed = url.trim()
            val match = PLAY_PACKAGE_REGEX.find(trimmed) ?: return null
            val packageName = match.groupValues[1]
            if (packageName.isBlank()) return null
            return InstallItem(
                url = trimmed,
                packageName = packageName
            )
        }

        fun isValidPlayUrl(url: String): Boolean {
            return PLAY_PACKAGE_REGEX.containsMatchIn(url.trim())
        }
    }
}
