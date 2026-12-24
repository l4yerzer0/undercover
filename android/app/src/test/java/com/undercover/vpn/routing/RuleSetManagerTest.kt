package com.undercover.vpn.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleSetManagerTest {

    @Test
    fun parsesRuAppPackagesFromRuleSetJson() {
        val json = """
            {
              "version": 1,
              "rules": [
                {
                  "package_name": [
                    "ru.sberbankmobile",
                    "com.idamob.tinkoff.android",
                    "  ru.ozon.app.android  ",
                    ""
                  ]
                },
                {
                  "package_name": "ru.gosuslugi.pos"
                },
                {
                  "domain_suffix": ["ru"]
                }
              ]
            }
        """.trimIndent()

        val result = RuleSetManager.parseRuAppPackagesJson(json)
        assertEquals(
            setOf(
                "ru.sberbankmobile",
                "com.idamob.tinkoff.android",
                "ru.ozon.app.android",
                "ru.gosuslugi.pos",
            ),
            result,
        )
    }

    @Test
    fun parsesNestedLogicalRuAppPackagesFromRuleSetJson() {
        val json = """
            {
              "version": 1,
              "rules": [
                {
                  "type": "logical",
                  "mode": "or",
                  "rules": [
                    {
                      "package_name": [
                        "ru.mts.mymts",
                        "com.programmisty.emiasapp"
                      ]
                    },
                    {
                      "package_name": "ru.gazprombank.android.mobilebank.app"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = RuleSetManager.parseRuAppPackagesJson(json)
        assertEquals(
            setOf(
                "ru.mts.mymts",
                "com.programmisty.emiasapp",
                "ru.gazprombank.android.mobilebank.app",
            ),
            result,
        )
    }

    @Test
    fun returnsEmptySetForBlankOrMissingRules() {
        assertTrue(RuleSetManager.parseRuAppPackagesJson("").isEmpty())
        assertTrue(RuleSetManager.parseRuAppPackagesJson("{}").isEmpty())
    }
}
