package com.undercover.vpn.shared.ui.theme.studio

import java.util.Base64

object ThemeShareLink {
    const val SCHEME = "undercover"
    const val HOST = "theme"
    private const val PREFIX = "$SCHEME://$HOST?data="

    fun encode(spec: CustomThemeSpec): String {
        // Strip device-local paths so shared theme links stay compact and portable
        val portable = spec.clamped().copy(
            typography = spec.typography.copy(customFontPath = ""),
            background = spec.background.copy(imagePath = ""),
        )
        val rawJson = ThemeSpecCodec.toJson(portable).toByteArray(Charsets.UTF_8)
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(rawJson)
        return "$PREFIX$b64"
    }

    fun decode(link: String?): CustomThemeSpec? {
        if (link.isNullOrBlank()) return null
        val trimmed = link.trim()
        val dataPart = when {
            trimmed.startsWith(PREFIX) -> trimmed.removePrefix(PREFIX).substringBefore('&')
            trimmed.contains("data=") -> trimmed.substringAfter("data=").substringBefore('&')
            else -> return null
        }
        if (dataPart.isBlank()) return null
        return runCatching {
            val bytes = Base64.getUrlDecoder().decode(dataPart)
            ThemeSpecCodec.fromJson(String(bytes, Charsets.UTF_8))
        }.getOrNull()
    }
}
