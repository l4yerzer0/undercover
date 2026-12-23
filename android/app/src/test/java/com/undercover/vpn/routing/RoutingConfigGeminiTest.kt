package com.undercover.vpn.routing

import com.undercover.vpn.database.RoutingChannel
import com.undercover.vpn.database.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingConfigGeminiTest {

    private fun baseConfig(): String = JSONObject().apply {
        put(
            "dns",
            JSONObject().apply {
                put(
                    "servers",
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("tag", "cloudflare-doh")
                                put("type", "https")
                                put("server", "1.1.1.1")
                                put("detour", "proxy")
                            },
                        )
                    },
                )
                put("final", "cloudflare-doh")
            },
        )
        put(
            "inbounds",
            JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "tun")
                        put("tag", "tun-in")
                        put("address", JSONArray(listOf("172.19.0.1/30")))
                    },
                )
            },
        )
        put(
            "outbounds",
            JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "vless")
                        put("tag", "proxy")
                        put("server", "example.com")
                        put("server_port", 443)
                    },
                )
            },
        )
        put(
            "route",
            JSONObject().apply {
                put("rules", JSONArray())
                put("final", "proxy")
            },
        )
    }.toString()

    @Test
    fun geminiAndGoogleDomainsRoutedToProxyBeforeRuDirectRules() {
        val profile = UserProfile(name = "RU User").apply {
            routingDirectRuSites = true
            routingDirectRuApps = false
        }

        val modified = RoutingConfig.applyMulti(
            configJson = baseConfig(),
            byeDpiPort = null,
            userProfile = profile,
            isProMode = false,
        )

        val rules = JSONObject(modified).getJSONObject("route").getJSONArray("rules")
        var geminiProxyIdx = -1
        var geminiAppProxyIdx = -1
        var ruDirectIdx = -1

        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            val outbound = r.optString("outbound")
            val domains = r.optJSONArray("domain_suffix")
            val pkgs = r.optJSONArray("package_name")

            if (outbound == "proxy" && pkgs != null && pkgs.optString(0) == RoutingConfig.GEMINI_ANDROID_PACKAGE) {
                geminiAppProxyIdx = i
            }
            if (outbound == "proxy" && domains != null) {
                val list = (0 until domains.length()).map { domains.getString(it) }
                if (list.contains("gemini.google.com") &&
                    list.contains("robinfrontend-pa.googleapis.com") &&
                    list.contains("google.ru") &&
                    list.contains("generativelanguage.googleapis.com")
                ) {
                    geminiProxyIdx = i
                }
            }
            if (outbound == RoutingSection.DIRECT.outboundTag && domains != null) {
                val list = (0 until domains.length()).map { domains.getString(it) }
                if (list.contains("ru")) {
                    ruDirectIdx = i
                }
            }
        }

        assertTrue("Gemini Android app must be forced to proxy", geminiAppProxyIdx >= 0)
        assertTrue("Gemini/Google domains must be forced to proxy", geminiProxyIdx >= 0)
        assertTrue("RU direct domains rule must exist", ruDirectIdx >= 0)
        assertTrue("Gemini/Google proxy rule must precede RU direct rule", geminiProxyIdx < ruDirectIdx)
        assertTrue("Gemini app proxy rule must precede RU direct rule", geminiAppProxyIdx < ruDirectIdx)
    }

    @Test
    fun repeatedApplyMultiDoesNotDuplicateGeminiProtectionRules() {
        val profile = UserProfile(name = "RU User").apply {
            routingDirectRuSites = true
            routingDirectRuApps = false
        }

        val first = RoutingConfig.applyMulti(
            configJson = baseConfig(),
            byeDpiPort = null,
            userProfile = profile,
            keepSubscriptionRouting = true,
            isProMode = false,
        )
        val second = RoutingConfig.applyMulti(
            configJson = first,
            byeDpiPort = null,
            userProfile = profile,
            keepSubscriptionRouting = true,
            isProMode = false,
        )

        val rules1 = JSONObject(first).getJSONObject("route").getJSONArray("rules")
        val rules2 = JSONObject(second).getJSONObject("route").getJSONArray("rules")
        assertEquals(rules1.length(), rules2.length())
    }

    @Test
    fun proChannelAiCreatesDnsRulesEvenWhenDnsRulesArrayWasAbsent() {
        val channelConfig = JSONObject().apply {
            put(
                "outbounds",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "vless")
                            put("tag", "us-node")
                            put("server", "us.example.com")
                            put("server_port", 443)
                        },
                    )
                },
            )
        }.toString()

        val channel = RoutingConfig.ResolvedChannel(
            slotIndex = 1,
            channel = RoutingChannel(
                id = "ai_chan",
                serverId = 2L,
                nodeTag = "us-node",
                categories = setOf("AI"),
            ),
            configJson = channelConfig,
            usesXray = false,
        )

        val profile = UserProfile(name = "Pro User").apply {
            routingDirectRuSites = true
            routingDirectRuApps = false
        }

        val modified = RoutingConfig.applyMulti(
            configJson = baseConfig(),
            byeDpiPort = null,
            userProfile = profile,
            channels = listOf(channel),
            isProMode = true,
        )

        val root = JSONObject(modified)
        val dnsRules = root.getJSONObject("dns").optJSONArray("rules")
        assertTrue("dns.rules must be created for AI channel", dnsRules != null && dnsRules.length() > 0)
        val firstDnsRule = dnsRules!!.getJSONObject(0)
        assertEquals(channel.dnsTag, firstDnsRule.getString("server"))
        val dnsDomains = firstDnsRule.getJSONArray("domain_suffix")
        val domainList = (0 until dnsDomains.length()).map { dnsDomains.getString(it) }
        assertTrue(domainList.contains("gemini.google.com"))
        assertTrue(domainList.contains("robinfrontend-pa.googleapis.com"))
    }
}
