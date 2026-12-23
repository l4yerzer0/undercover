package com.undercover.vpn.routing

import android.util.Log
import com.undercover.vpn.database.RoutingChannel
import com.undercover.vpn.database.Settings
import com.undercover.vpn.database.UserProfile
import com.undercover.vpn.database.UserProfileManager
import com.undercover.vpn.shared.parser.XrayConfigGenerator
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates per-app and per-domain routing rules from the UI settings and injects them
 * into the profile on its way to the core.
 *
 * The profile on disk is never touched directly: rules are added to an in-memory copy at
 * every start and reload, so the user's JSON stays theirs and nothing
 * accumulates across restarts. That also lets the ByeDPI outbound carry a port
 * that is only known at runtime.
 */
object RoutingConfig {
    private const val TAG = "RoutingConfig"
    private const val BYEDPI_ADDRESS = "127.0.0.1"
    const val TAG_SECONDARY_OUT = "proxy-secondary"
    const val TAG_SECONDARY_DNS = "cloudflare-doh-secondary"
    const val UNKNOWN_TCP_OWNER_PACKAGE = "__undercover_unknown_tcp__"

    val RU_DOMAINS_PRESET = listOf(
        "ru",
        "su",
        "xn--p1ai", // .рф
        "by",
        "kz",
        "yandex.ru",
        "yandex.net",
        "ya.ru",
        "vk.com",
        "vkuser.net",
        "vk-cdn.net",
        "vkvideo.ru",
        "mycdn.me",
        "userapi.com",
        "ok.ru",
        "mail.ru",
        "imgsmail.ru",
        "gosuslugi.ru",
        "mos.ru",
        "sberbank.ru",
        "sber.ru",
        "tbank.ru",
        "tinkoff.ru",
        "alfabank.ru",
        "vtb.ru",
        "ozon.ru",
        "ozonusercontent.com",
        "wildberries.ru",
        "wb.ru",
        "wbstatic.net",
        "avito.ru",
        "avito.st",
        "kinopoisk.ru",
        "rutube.ru",
        "dzen.ru",
        "2gis.ru",
        "2gis.com",
        "hh.ru",
        "cian.ru",
        "auto.ru",
        "pochta.ru",
        "nalog.gov.ru",
        "pfr.gov.ru",
        "rambler.ru",
        "lenta.ru",
        "rbc.ru",
        "ria.ru",
        "kp.ru",
        "kommersant.ru",
        "kinopoisk-ru.clstorage.net",
        "yastatic.net",
    )

    val YOUTUBE_DOMAINS_PRESET = listOf(
        "youtube.com",
        "googlevideo.com",
        "ytimg.com",
        "youtu.be",
        "ggpht.com",
        "yt.be",
        "youtubeeducation.com",
        "youtubekids.com",
    )

    val DISCORD_DOMAINS_PRESET = listOf(
        "discord.com",
        "discordapp.com",
        "discord.gg",
        "discord.media",
        "discordapp.net",
        "discordstatus.com",
        "dis.gd",
    )

    val AI_DOMAINS_PRESET = listOf(
        // Google Gemini web, AI Studio, Antigravity & Android Gemini app backends
        "gemini.google.com",
        "bard.google.com",
        "aistudio.google.com",
        "makersuite.google.com",
        "ai.google.dev",
        "generativelanguage.googleapis.com",
        "alkalimakersuite-pa.clients6.google.com",
        "proactivebackend-pa.googleapis.com",
        "robinfrontend-pa.googleapis.com",
        "assistant-s3-pa.googleapis.com",
        "geller-pa.googleapis.com",
        "waa-pa.clients6.google.com",
        "aisandbox-pa.googleapis.com",
        "aida.googleapis.com",
        "cloudcode-pa.googleapis.com",
        "daily-cloudcode-pa.googleapis.com",
        "deepmind.com",
        "deepmind.google",
        "notebooklm.google.com",
        "notebooklm.google",
        "labs.google",
        "labs.google.com",
        "jules.google.com",
        "opal.google",
        "antigravity.google",
        // OpenAI, Anthropic, Perplexity, Grok, Copilot
        "openai.com",
        "chatgpt.com",
        "oaistatic.com",
        "oaiusercontent.com",
        "anthropic.com",
        "claude.ai",
        "claude.com",
        "perplexity.ai",
        "copilot.microsoft.com",
        "grok.com",
        "x.ai",
    )

    // Google domains that must stay on the VPN proxy before RU direct rules (.ru / geosite-ru / geoip-ru)
    // so Google.ru redirects and Russian GGC edge IPs do not trigger "unsupported country" in Gemini.
    val GOOGLE_GEO_PROTECTED_DOMAINS = listOf(
        "google.ru",
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "googleusercontent.com",
        "google.dev",
        "g.co",
    )

    const val GEMINI_ANDROID_PACKAGE = "com.google.android.apps.bard"

    val FALLBACK_RU_APPS = listOf(
        "ru.sberbankmobile",
        "com.idamob.tinkoff.android",
        "ru.vtb24.mobilebanking.android",
        "ru.alfabank.mobile.android",
        "ru.rostel",
        "ru.gosuslugi.pos",
        "ru.ozon.app.android",
        "com.wildberries.ru",
        "com.avito.android",
        "com.vkontakte.android",
        "ru.yandex.taxi",
        "ru.yandex.eda",
        "ru.yandex.market",
        "ru.yandex.searchplugin",
        "ru.kinopoisk",
        "ru.rutube.app",
        "ru.dublgis.dgismobile",
        "ru.oneme.app",
    )

    private val GENERATED_RULE_SET_TAGS = RuleSetManager.SPECS.map { it.tag }.toSet()

    data class ResolvedChannel(
        val slotIndex: Int,
        val channel: RoutingChannel,
        val configJson: String?,
        val usesXray: Boolean,
    ) {
        val outboundTag: String = "proxy-channel-$slotIndex"
        val dnsTag: String = "cloudflare-doh-channel-$slotIndex"
    }

    /**
     * Legacy dual-server entry point delegating to [applyMulti].
     */
    fun apply(
        configJson: String,
        byeDpiPort: Int?,
        userProfile: UserProfile? = null,
        secondaryConfigJson: String? = null,
        secondaryNodeTag: String? = null,
        secondaryUsesXray: Boolean = false,
    ): String {
        val activeProfile = userProfile ?: runBlocking { UserProfileManager.getActiveProfile() }
        val resolvedChannels = if (Settings.isProMode && activeProfile.dualServerEnabled &&
            (secondaryUsesXray || !secondaryConfigJson.isNullOrBlank())
        ) {
            listOf(
                ResolvedChannel(
                    slotIndex = 1,
                    channel = com.undercover.vpn.database.RoutingChannel(
                        id = "chan_1",
                        serverId = activeProfile.secondaryServerId,
                        nodeTag = secondaryNodeTag,
                        apps = activeProfile.secondaryApps,
                        domains = activeProfile.secondaryDomains,
                    ),
                    configJson = secondaryConfigJson,
                    usesXray = secondaryUsesXray,
                ),
            )
        } else {
            emptyList()
        }
        return applyMulti(configJson, byeDpiPort, activeProfile, resolvedChannels)
    }

    /**
     * Returns [configJson] with generated outbounds, category rule-sets, and route rules for N channels.
     */
    fun applyMulti(
        configJson: String,
        byeDpiPort: Int?,
        userProfile: UserProfile? = null,
        channels: List<ResolvedChannel> = emptyList(),
        keepSubscriptionRouting: Boolean = false,
        xrayAuth: XrayConfigGenerator.XrayBridgeAuth? = null,
        isProMode: Boolean? = null,
        byeDpiAuth: com.undercover.vpn.byedpi.ByeDpiManager.ByeDpiAuth? = null,
    ): String {
        val activeProfile = userProfile ?: runBlocking { UserProfileManager.getActiveProfile() }
        val isPro = isProMode ?: try { Settings.isProMode } catch (_: Throwable) { false }

        val directApps = activeProfile.directApps
        val byeDpiApps = if (byeDpiPort != null) activeProfile.byeDpiApps else emptySet()

        val customDirectDomains = activeProfile.directDomains
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
        val presetDirectDomains = if (activeProfile.routingDirectRuSites) RU_DOMAINS_PRESET else emptyList()
        val hasAnyDirectDomains = customDirectDomains.isNotEmpty() || presetDirectDomains.isNotEmpty()

        val allRuleSetSpecs = LinkedHashMap<String, RuleSetManager.RuleSetSpec>()
        val directRuleSetTags = mutableListOf<String>()

        if (activeProfile.routingDirectRuSites) {
            listOf(RuleSetManager.TAG_GEOSITE_RU, RuleSetManager.TAG_GEOIP_RU).forEach { tag ->
                RuleSetManager.specForTag(tag)?.let { spec ->
                    if (RuleSetManager.isAvailable(spec.tag)) {
                        allRuleSetSpecs[spec.tag] = spec
                        directRuleSetTags.add(spec.tag)
                    }
                }
            }
        }

        var fallbackRuApps: List<String> = emptyList()
        if (activeProfile.routingDirectRuApps) {
            val ruAppsSpec = RuleSetManager.specForTag(RuleSetManager.TAG_RU_APPS)
            if (ruAppsSpec != null && RuleSetManager.isAvailable(ruAppsSpec.tag)) {
                allRuleSetSpecs[ruAppsSpec.tag] = ruAppsSpec
                directRuleSetTags.add(ruAppsSpec.tag)
            } else {
                fallbackRuApps = FALLBACK_RU_APPS
            }
        }

        val byeDpiDomains = mutableListOf<String>()
        if (byeDpiPort != null) {
            val fallbackVpnYoutube = com.undercover.vpn.byedpi.ByeDpiRuntimeState.isYouTubeVpnFallback
            val fallbackVpnDiscord = com.undercover.vpn.byedpi.ByeDpiRuntimeState.isDiscordVpnFallback
            if (activeProfile.routingByeDpiYouTube && !fallbackVpnYoutube) {
                byeDpiDomains.addAll(YOUTUBE_DOMAINS_PRESET)
            }
            if (activeProfile.routingByeDpiDiscord && !fallbackVpnDiscord) {
                byeDpiDomains.addAll(DISCORD_DOMAINS_PRESET)
            }
            byeDpiDomains.addAll(activeProfile.byeDpiDomains)
        }

        val effectiveDirectApps = (directApps + fallbackRuApps).distinct()
        val activeChannels = if (isPro) {
            channels.filter { it.usesXray || !it.configJson.isNullOrBlank() }
        } else {
            emptyList()
        }

        return try {
            val config = JSONObject(configJson)
            stripGenerated(config)
            stripExposedInbounds(config)

            if (!keepSubscriptionRouting) {
                stripForeignRouting(config)
            }

            // Route direct apps completely outside the VPN interface at Android kernel level
            // via tun.exclude_package -> VpnService.addDisallowedApplication. This hides the VPN
            // transport flag and prevents leaks.
            var excludePackageApplied = false
            val tunAddressCidrs = mutableListOf<String>()
            if (effectiveDirectApps.isNotEmpty()) {
                val inbounds = config.optJSONArray("inbounds")
                if (inbounds != null) {
                    for (i in 0 until inbounds.length()) {
                        val inb = inbounds.optJSONObject(i) ?: continue
                        if (inb.optString("type") == "tun") {
                            val addrVal = inb.opt("address")
                            if (addrVal is JSONArray) {
                                for (k in 0 until addrVal.length()) {
                                    val c = addrVal.optString(k)
                                    if (c.isNotBlank()) tunAddressCidrs.add(c)
                                }
                            } else if (addrVal is String && addrVal.isNotBlank()) {
                                tunAddressCidrs.add(addrVal)
                            }
                            val inc = inb.optJSONArray("include_package")
                            if (inc == null || inc.length() == 0) {
                                val existingExc = inb.optJSONArray("exclude_package")
                                val excList = mutableListOf<String>()
                                if (existingExc != null) {
                                    for (j in 0 until existingExc.length()) {
                                        val p = existingExc.optString(j)
                                        if (p.isNotBlank()) excList.add(p)
                                    }
                                }
                                for (app in effectiveDirectApps) {
                                    if (!excList.contains(app)) {
                                        excList.add(app)
                                    }
                                }
                                inb.put("exclude_package", JSONArray(excList))
                                excludePackageApplied = true
                            }
                            break
                        }
                    }
                }
            }

            // If an Xray bridge session is active with dynamic port & credentials, update primary socks outbounds
            if (xrayAuth != null) {
                config.optJSONArray("outbounds")?.let { outbounds ->
                    for (i in 0 until outbounds.length()) {
                        val ob = outbounds.optJSONObject(i) ?: continue
                        if (ob.optString("type") == "socks") {
                            val server = ob.optString("server")
                            if (server == "127.0.0.1" || server == "localhost") {
                                ob.put("server_port", xrayAuth.basePort)
                                ob.put("username", xrayAuth.username)
                                ob.put("password", xrayAuth.password)
                            }
                        }
                    }
                }
            }

            if (effectiveDirectApps.isNotEmpty() || hasAnyDirectDomains || directRuleSetTags.isNotEmpty()) {
                ensureDirectOutbound(config)
            }
            if ((byeDpiApps.isNotEmpty() || byeDpiDomains.isNotEmpty()) && byeDpiPort != null) {
                ensureByeDpiOutbound(config, byeDpiPort, byeDpiAuth)
            }

            data class PreparedChannel(
                val resolved: ResolvedChannel,
                val apps: List<String>,
                val domains: List<String>,
                val ruleSetTags: List<String>,
            )

            val preparedChannels = activeChannels.map { rc ->
                val chDomains = rc.channel.domains.toMutableList()
                val chRuleSets = mutableListOf<String>()
                for (catName in rc.channel.categories) {
                    val cat = RoutingCategory.fromName(catName) ?: continue
                    var anySpecAvailable = false
                    for (tag in cat.ruleSetTags) {
                        val spec = RuleSetManager.specForTag(tag)
                        if (spec != null && RuleSetManager.isAvailable(spec.tag)) {
                            allRuleSetSpecs[spec.tag] = spec
                            chRuleSets.add(spec.tag)
                            anySpecAvailable = true
                        }
                    }
                    if ((!anySpecAvailable || cat == RoutingCategory.AI) && cat.fallbackDomains.isNotEmpty()) {
                        chDomains.addAll(cat.fallbackDomains)
                    }
                }
                ensureChannelOutbound(config, rc, xrayAuth)
                if (chDomains.isNotEmpty() || chRuleSets.isNotEmpty()) {
                    ensureChannelDns(config, rc)
                }
                PreparedChannel(
                    resolved = rc,
                    apps = rc.channel.apps.toList(),
                    domains = chDomains.distinct(),
                    ruleSetTags = chRuleSets.distinct(),
                )
            }

            val route = config.optJSONObject("route") ?: JSONObject().also { config.put("route", it) }
            val rules = route.optJSONArray("rules") ?: JSONArray().also { route.put("rules", it) }

            val mainProxyTag = resolveMainProxyOutboundTag(config, route)
            val useAiGeoProtection = activeProfile.routingDirectRuSites && mainProxyTag != null
            var aiRuleSetAvailable = false
            if (useAiGeoProtection) {
                RuleSetManager.specForTag(RuleSetManager.TAG_GEOSITE_AI)?.let { spec ->
                    if (RuleSetManager.isAvailable(spec.tag)) {
                        allRuleSetSpecs[spec.tag] = spec
                        aiRuleSetAvailable = true
                    }
                }
            }

            if (allRuleSetSpecs.isNotEmpty()) {
                val ruleSets = route.optJSONArray("rule_set") ?: JSONArray().also { route.put("rule_set", it) }
                for (spec in allRuleSetSpecs.values) {
                    val path = RuleSetManager.filePath(spec.tag) ?: continue
                    ruleSets.put(
                        JSONObject()
                            .put("tag", spec.tag)
                            .put("type", "local")
                            .put("format", "binary")
                            .put("path", path),
                    )
                }
            }

            val generated = mutableListOf<JSONObject>()
            val dnsObj = config.optJSONObject("dns")
            fun ensureDnsRules(): JSONArray? {
                val dns = dnsObj ?: return null
                return dns.optJSONArray("rules") ?: JSONArray().also { dns.put("rules", it) }
            }

            // 1. Channel explicit rules (apps, domains, categories) — highest user priority
            for (pc in preparedChannels) {
                val tag = pc.resolved.outboundTag
                if (pc.apps.isNotEmpty()) {
                    generated += JSONObject()
                        .put("package_name", JSONArray(pc.apps))
                        .put("action", "route")
                        .put("outbound", tag)
                }
                if (pc.domains.isNotEmpty()) {
                    generated += JSONObject()
                        .put("domain_suffix", JSONArray(pc.domains))
                        .put("action", "route")
                        .put("outbound", tag)
                    ensureDnsRules()?.put(
                        JSONObject()
                            .put("domain_suffix", JSONArray(pc.domains))
                            .put("server", pc.resolved.dnsTag),
                    )
                }
                if (pc.ruleSetTags.isNotEmpty()) {
                    generated += JSONObject()
                        .put("rule_set", JSONArray(pc.ruleSetTags))
                        .put("action", "route")
                        .put("outbound", tag)
                    ensureDnsRules()?.put(
                        JSONObject()
                            .put("rule_set", JSONArray(pc.ruleSetTags))
                            .put("server", pc.resolved.dnsTag),
                    )
                }
            }

            // 2. ByeDPI rules
            if (byeDpiDomains.isNotEmpty()) {
                val distinctByeDomains = byeDpiDomains.distinct()
                generated += JSONObject()
                    .put("domain_suffix", JSONArray(distinctByeDomains))
                    .put("network", "udp")
                    .put("port", 443)
                    .put("action", "reject")
                generated += JSONObject()
                    .put("domain_suffix", JSONArray(distinctByeDomains))
                    .put("action", "route")
                    .put("outbound", RoutingSection.BYEDPI.outboundTag)
            }
            if (byeDpiApps.isNotEmpty()) {
                generated += JSONObject()
                    .put("package_name", JSONArray(byeDpiApps.toList()))
                    .put("network", "udp")
                    .put("port", 443)
                    .put("action", "reject")
                generated += JSONObject()
                    .put("package_name", JSONArray(byeDpiApps.toList()))
                    .put("action", "route")
                    .put("outbound", RoutingSection.BYEDPI.outboundTag)
            }

            // 3. User-specified custom direct domains (take precedence over automatic presets)
            if (customDirectDomains.isNotEmpty()) {
                generated += JSONObject()
                    .put("domain_suffix", JSONArray(customDirectDomains))
                    .put("action", "route")
                    .put("outbound", RoutingSection.DIRECT.outboundTag)
            }

            // 4. Protect AI / Gemini / Google domains from leaking to direct-out via .ru / geosite-ru / geoip-ru
            if (useAiGeoProtection) {
                val proxyOutbound = mainProxyTag
                val customDirectSet = customDirectDomains.toSet()
                if (!effectiveDirectApps.contains(GEMINI_ANDROID_PACKAGE)) {
                    generated += JSONObject()
                        .put("package_name", JSONArray(listOf(GEMINI_ANDROID_PACKAGE)))
                        .put("action", "route")
                        .put("outbound", proxyOutbound)
                }
                if (aiRuleSetAvailable) {
                    generated += JSONObject()
                        .put("rule_set", JSONArray(listOf(RuleSetManager.TAG_GEOSITE_AI)))
                        .put("action", "route")
                        .put("outbound", proxyOutbound)
                }
                val protectedDomains = (AI_DOMAINS_PRESET + GOOGLE_GEO_PROTECTED_DOMAINS)
                    .distinct()
                    .filter { it !in customDirectSet }
                if (protectedDomains.isNotEmpty()) {
                    generated += JSONObject()
                        .put("domain_suffix", JSONArray(protectedDomains))
                        .put("action", "route")
                        .put("outbound", proxyOutbound)
                }
            }

            // 5. Direct rules (apps, RU rule-sets, RU preset domains)
            if (effectiveDirectApps.isNotEmpty()) {
                if (excludePackageApplied) {
                    // Apps already excluded from TUN via VpnService.addDisallowedApplication
                    // should never send traffic into TUN; reject forced SO_BINDTODEVICE probes,
                    // including TCP sockets whose UID could not be resolved (INVALID_UID) and
                    // packets originating from non-TUN source IPs.
                    val rejectPackages = effectiveDirectApps + UNKNOWN_TCP_OWNER_PACKAGE
                    generated.add(
                        0,
                        JSONObject()
                            .put("package_name", JSONArray(rejectPackages))
                            .put("action", "reject"),
                    )
                    if (tunAddressCidrs.isNotEmpty()) {
                        generated.add(
                            0,
                            JSONObject()
                                .put("source_ip_cidr", JSONArray(tunAddressCidrs))
                                .put("invert", true)
                                .put("action", "reject"),
                        )
                    }
                } else {
                    generated += JSONObject()
                        .put("package_name", JSONArray(effectiveDirectApps))
                        .put("action", "route")
                        .put("outbound", RoutingSection.DIRECT.outboundTag)
                }
            }
            if (directRuleSetTags.isNotEmpty()) {
                generated += JSONObject()
                    .put("rule_set", JSONArray(directRuleSetTags.distinct()))
                    .put("action", "route")
                    .put("outbound", RoutingSection.DIRECT.outboundTag)
            }
            if (presetDirectDomains.isNotEmpty()) {
                generated += JSONObject()
                    .put("domain_suffix", JSONArray(presetDirectDomains.distinct()))
                    .put("action", "route")
                    .put("outbound", RoutingSection.DIRECT.outboundTag)
            }

            val insertAt = leadingPreambleLength(rules)
            generated.forEachIndexed { offset, rule ->
                insertAt(rules, insertAt + offset, rule)
            }

            Log.i(
                TAG,
                "routing applied (isPro=$isPro): directApps=${effectiveDirectApps.size} " +
                    "byedpiApps=${byeDpiApps.size} channels=${preparedChannels.size}",
            )
            config.toString()
        } catch (e: Exception) {
            Log.e(TAG, "failed to inject routing rules, running profile unmodified", e)
            configJson
        }
    }

    private fun isGeneratedOutbound(tag: String): Boolean {
        return tag in RoutingSection.entries.map { it.outboundTag } ||
            tag == TAG_SECONDARY_OUT ||
            tag.startsWith("proxy-channel-")
    }

    private fun isGeneratedDns(tag: String): Boolean {
        return tag == TAG_SECONDARY_DNS || tag.startsWith("cloudflare-doh-channel-")
    }

    /**
     * Removes rules, rule_sets, and outbounds generated on an earlier run.
     */
    internal fun stripGenerated(config: JSONObject) {
        config.optJSONObject("route")?.let { route ->
            route.optJSONArray("rules")?.let { rules ->
                removeMatching(rules) { rule ->
                    val outbound = rule.optString("outbound")
                    val hasTarget = rule.has("package_name") || rule.has("domain_suffix") || rule.has("rule_set") || rule.has("source_ip_cidr")
                    if (!hasTarget) return@removeMatching false
                    val isOurRoute = isGeneratedOutbound(outbound)
                    val isOurAiProtection = rule.optString("action") == "route" && isGeneratedAiProtectionRule(rule)
                    val isOurReject = rule.optString("action") == "reject" && (
                        (rule.optString("network") == "udp" && rule.optInt("port") == 443) ||
                            (rule.has("package_name") && rule.length() == 2) ||
                            (rule.has("source_ip_cidr") && rule.optBoolean("invert", false) && rule.length() == 3)
                        )
                    isOurRoute || isOurAiProtection || isOurReject
                }
            }
            route.optJSONArray("rule_set")?.let { ruleSets ->
                removeMatching(ruleSets) { it.optString("tag") in GENERATED_RULE_SET_TAGS }
            }
        }

        config.optJSONObject("dns")?.let { dns ->
            dns.optJSONArray("servers")?.let { servers ->
                removeMatching(servers) { isGeneratedDns(it.optString("tag")) }
            }
            dns.optJSONArray("rules")?.let { rules ->
                removeMatching(rules) { isGeneratedDns(it.optString("server")) }
            }
        }

        config.optJSONArray("outbounds")?.let { outbounds ->
            removeMatching(outbounds) { isGeneratedOutbound(it.optString("tag")) }
        }

        config.optJSONArray("inbounds")?.let { inbounds ->
            for (i in 0 until inbounds.length()) {
                val inb = inbounds.optJSONObject(i) ?: continue
                if (inb.optString("type") == "tun") {
                    inb.remove("exclude_package")
                }
            }
        }
    }

    /**
     * Strips foreign listening inbounds (mixed, socks, http, etc.) so that imported configs
     * cannot expose open proxy ports on loopback or 0.0.0.0 that untrusted apps could probe.
     */
    internal fun stripExposedInbounds(config: JSONObject) {
        val inbounds = config.optJSONArray("inbounds") ?: return
        val hasTun = (0 until inbounds.length()).any { inbounds.optJSONObject(it)?.optString("type") == "tun" }
        if (hasTun) {
            removeMatching(inbounds) { inb ->
                val type = inb.optString("type")
                type != "tun"
            }
            for (i in 0 until inbounds.length()) {
                val inb = inbounds.optJSONObject(i) ?: continue
                if (inb.optString("type") == "tun") {
                    val platform = inb.optJSONObject("platform")
                    if (platform != null && platform.has("http_proxy")) {
                        platform.remove("http_proxy")
                        if (platform.length() == 0) {
                            inb.remove("platform")
                        }
                    }
                }
            }
        }
        config.optJSONObject("experimental")?.optJSONObject("clash_api")?.let { clashApi ->
            clashApi.remove("external_controller")
            clashApi.remove("external_ui")
            clashApi.remove("external_ui_download_url")
            clashApi.remove("external_ui_download_detour")
        }
    }

    /**
     * Cleans up subscription-provided routing and rule-sets so that the Undercover
     * client's rules and ByeDPI engine take full precedence without conflicts,
     * broken remote rule-set downloads, or hijacked DNS routing.
     */
    private fun stripForeignRouting(config: JSONObject) {
        config.optJSONObject("route")?.let { route ->
            route.optJSONArray("rules")?.let { rules ->
                removeMatching(rules) { rule ->
                    !isInfrastructurePreamble(rule)
                }
            }
            // Strip any foreign rule_sets that might be unreachable or broken
            route.remove("rule_set")

            // Ensure route.final points to an existing main outbound
            if (!route.has("final") || route.optString("final").isEmpty()) {
                val outbounds = config.optJSONArray("outbounds")
                val mainTag = findMainOutboundTag(outbounds)
                if (mainTag != null) {
                    route.put("final", mainTag)
                }
            }
        }

        // Clean dns.rules referencing rule_sets (they would cause Libbox validation errors)
        config.optJSONObject("dns")?.let { dns ->
            dns.optJSONArray("rules")?.let { rules ->
                removeMatching(rules) { it.has("rule_set") }
            }
        }
    }

    private fun isInfrastructurePreamble(rule: JSONObject): Boolean {
        val action = rule.optString("action")
        if (action == "sniff" || action == "hijack-dns" || action == "resolve") return true
        if (rule.optString("protocol") == "dns") return true
        if (rule.has("inbound") && !rule.has("domain") && !rule.has("domain_suffix") &&
            !rule.has("rule_set") && !rule.has("ip_cidr") && !rule.has("geoip") && !rule.has("geosite")
        ) {
            return true
        }
        return false
    }

    private fun resolveMainProxyOutboundTag(config: JSONObject, route: JSONObject): String? {
        val routeFinal = route.optString("final").takeIf {
            it.isNotBlank() &&
                it != "direct" &&
                it != RoutingSection.DIRECT.outboundTag &&
                it != "block" &&
                it != "block-out"
        }
        return routeFinal ?: findMainOutboundTag(config.optJSONArray("outbounds"))
    }

    private fun isGeneratedAiProtectionRule(rule: JSONObject): Boolean {
        val pkgs = rule.optJSONArray("package_name")
        if (pkgs != null && pkgs.length() == 1 && pkgs.optString(0) == GEMINI_ANDROID_PACKAGE) {
            return true
        }
        val ruleSets = rule.optJSONArray("rule_set")
        if (ruleSets != null && ruleSets.length() == 1 && ruleSets.optString(0) == RuleSetManager.TAG_GEOSITE_AI) {
            return true
        }
        val domains = rule.optJSONArray("domain_suffix")
        if (domains != null) {
            var hasGemini = false
            var hasRobin = false
            for (i in 0 until domains.length()) {
                when (domains.optString(i)) {
                    "gemini.google.com" -> hasGemini = true
                    "robinfrontend-pa.googleapis.com" -> hasRobin = true
                }
            }
            if (hasGemini && hasRobin) return true
        }
        return false
    }

    private fun findMainOutboundTag(outbounds: JSONArray?): String? {
        if (outbounds == null) return null
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val tag = ob.optString("tag")
            val type = ob.optString("type")
            if (type == "selector" || tag == "proxy") return tag
        }
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val tag = ob.optString("tag")
            val type = ob.optString("type")
            if (type !in setOf("direct", "block", "dns") && !isGeneratedOutbound(tag)) {
                return tag
            }
        }
        return null
    }

    private fun removeMatching(array: JSONArray, predicate: (JSONObject) -> Boolean) {
        for (index in array.length() - 1 downTo 0) {
            val item = array.optJSONObject(index) ?: continue
            if (predicate(item)) array.remove(index)
        }
    }

    private fun ensureDirectOutbound(config: JSONObject) {
        val outbounds = outbounds(config)
        if (findByTag(outbounds, RoutingSection.DIRECT.outboundTag) != null) return
        outbounds.put(
            JSONObject()
                .put("type", "direct")
                .put("tag", RoutingSection.DIRECT.outboundTag),
        )
    }

    private fun ensureByeDpiOutbound(
        config: JSONObject,
        port: Int,
        auth: com.undercover.vpn.byedpi.ByeDpiManager.ByeDpiAuth? = null,
    ) {
        val outbounds = outbounds(config)
        val outbound = findByTag(outbounds, RoutingSection.BYEDPI.outboundTag)
            ?: JSONObject().also { outbounds.put(it) }
        outbound.put("type", "socks")
        outbound.put("tag", RoutingSection.BYEDPI.outboundTag)
        outbound.put("server", BYEDPI_ADDRESS)
        outbound.put("server_port", port)
        outbound.put("version", "5")
        if (auth != null) {
            outbound.put("username", auth.username)
            outbound.put("password", auth.password)
        }
    }

    private fun ensureChannelOutbound(
        config: JSONObject,
        resolved: ResolvedChannel,
        xrayAuth: XrayConfigGenerator.XrayBridgeAuth? = null,
    ) {
        val outbounds = outbounds(config)
        if (findByTag(outbounds, resolved.outboundTag) != null) return

        if (resolved.usesXray) {
            val outbound = JSONObject()
            outbound.put("type", "socks")
            outbound.put("tag", resolved.outboundTag)
            outbound.put("server", BYEDPI_ADDRESS)
            val port = (xrayAuth?.basePort ?: XrayConfigGenerator.LOCAL_SOCKS_PORT) + resolved.slotIndex
            outbound.put("server_port", port)
            outbound.put("version", "5")
            if (xrayAuth != null) {
                outbound.put("username", xrayAuth.username)
                outbound.put("password", xrayAuth.password)
            }
            outbounds.put(outbound)
        } else if (!resolved.configJson.isNullOrBlank()) {
            try {
                val secRoot = JSONObject(resolved.configJson)
                val secOutbounds = secRoot.optJSONArray("outbounds")
                var nodeOutbound: JSONObject? = null
                val targetTag = resolved.channel.nodeTag
                if (secOutbounds != null) {
                    for (i in 0 until secOutbounds.length()) {
                        val ob = secOutbounds.optJSONObject(i) ?: continue
                        val tag = ob.optString("tag")
                        val type = ob.optString("type").lowercase()
                        if (type in setOf("direct", "block", "dns", "selector", "urltest")) continue
                        if (targetTag != null && tag == targetTag) {
                            nodeOutbound = ob
                            break
                        }
                        if (nodeOutbound == null) {
                            nodeOutbound = ob
                        }
                    }
                }
                if (nodeOutbound != null) {
                    val cloned = JSONObject(nodeOutbound.toString())
                    cloned.put("tag", resolved.outboundTag)
                    outbounds.put(cloned)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to copy channel outbound ${resolved.outboundTag}", e)
            }
        }
    }

    private fun ensureChannelDns(config: JSONObject, resolved: ResolvedChannel) {
        val dns = config.optJSONObject("dns") ?: return
        val servers = dns.optJSONArray("servers") ?: return
        var found = false
        for (i in 0 until servers.length()) {
            if (servers.optJSONObject(i)?.optString("tag") == resolved.dnsTag) {
                found = true
                break
            }
        }
        if (!found) {
            servers.put(
                JSONObject()
                    .put("tag", resolved.dnsTag)
                    .put("type", "https")
                    .put("server", "1.1.1.1")
                    .put("server_port", 443)
                    .put("detour", resolved.outboundTag),
            )
        }
    }

    /** Number of leading rules that only sniff or hijack DNS. */
    private fun leadingPreambleLength(rules: JSONArray): Int {
        var index = 0
        while (index < rules.length()) {
            val action = rules.optJSONObject(index)?.optString("action")
            if (action != "sniff" && action != "hijack-dns") break
            index++
        }
        return index
    }

    private fun insertAt(array: JSONArray, index: Int, value: JSONObject) {
        val tail = (index until array.length()).map { array.get(it) }
        while (array.length() > index) {
            array.remove(array.length() - 1)
        }
        array.put(value)
        tail.forEach { array.put(it) }
    }

    private fun outbounds(config: JSONObject): JSONArray =
        config.optJSONArray("outbounds") ?: JSONArray().also { config.put("outbounds", it) }

    private fun findByTag(array: JSONArray, tag: String): JSONObject? =
        (0 until array.length())
            .mapNotNull { array.optJSONObject(it) }
            .firstOrNull { it.optString("tag") == tag }
}
