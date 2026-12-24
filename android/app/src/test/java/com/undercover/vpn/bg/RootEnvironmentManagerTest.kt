package com.undercover.vpn.bg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RootEnvironmentManagerTest {

    @Test
    fun resolvesInstallCommandForSupportedManagers() {
        assertEquals(
            "magisk --install-module '/cache/mod.zip'",
            RootEnvironmentManager.resolveInstallCommand(RootManager.MAGISK, "/cache/mod.zip"),
        )
        assertEquals(
            "ksud module install '/cache/mod.zip'",
            RootEnvironmentManager.resolveInstallCommand(RootManager.KERNELSU, "/cache/mod.zip"),
        )
        assertEquals(
            "apd module install '/cache/mod.zip'",
            RootEnvironmentManager.resolveInstallCommand(RootManager.APATCH, "/cache/mod.zip"),
        )
        assertNull(RootEnvironmentManager.resolveInstallCommand(RootManager.UNKNOWN, "/cache/mod.zip"))
    }

    @Test
    fun parsesLatestZipAssetUrlFromGithubReleaseJson() {
        val json = """
            {
              "tag_name": "v1.9.3",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "name": "LSPosed-v1.9.3-zygisk-release.zip",
                  "browser_download_url": "https://example.com/LSPosed-v1.9.3-zygisk-release.zip"
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            "https://example.com/LSPosed-v1.9.3-zygisk-release.zip",
            RootEnvironmentManager.parseLatestZipAssetUrl(json),
        )
        assertNull(RootEnvironmentManager.parseLatestZipAssetUrl("{}"))
        assertNull(RootEnvironmentManager.parseLatestZipAssetUrl(""))
    }
}
