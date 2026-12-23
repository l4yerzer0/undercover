package com.undercover.vpn.shared.ui.theme.studio

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ThemeSpecCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun toJson(spec: CustomThemeSpec): String = json.encodeToString(spec.clamped())

    fun fromJson(raw: String?): CustomThemeSpec? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<CustomThemeSpec>(raw).clamped()
        }.getOrNull()
    }

    fun listToJson(list: List<CustomThemeSpec>): String = json.encodeToString(list.map { it.clamped() })

    fun listFromJson(raw: String?): List<CustomThemeSpec> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CustomThemeSpec>>(raw).map { it.clamped() }
        }.getOrDefault(emptyList())
    }
}
