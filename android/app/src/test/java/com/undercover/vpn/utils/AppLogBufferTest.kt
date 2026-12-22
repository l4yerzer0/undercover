package com.undercover.vpn.utils

import com.undercover.vpn.compose.screen.log.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AppLogBufferTest {

    @Test
    fun filtersColorOsAndOpenGlErrorNoise() {
        val oplusLine =
            "12-17 18:19:10.765 E/OplusBracketLog(12345): [OplusViewMirrorManager] updateHostViewRootIfNeeded, not support android.view.ViewRootImpl@f844739"
        val glLine =
            "12-17 18:19:10.841 E/OpenGLRenderer(12345): Unable to match the desired swap behavior."

        assertNull(AppLogBuffer.parseLogcatLine(oplusLine))
        assertNull(AppLogBuffer.parseLogcatLine(glLine))
    }

    @Test
    fun retainsAppAndFatalErrors() {
        val xrayWarn =
            "12-17 18:19:31.923 W/XrayManager(12345): core: Xray 26.11.9 started"
        val platformErr =
            "12-17 18:19:32.479 E/PlatformInterface(12345): getConnectionOwnerUid failed"
        val fatalOplus =
            "12-17 18:19:32.500 F/OplusCrash(12345): fatal assertion"

        val parsedXray = AppLogBuffer.parseLogcatLine(xrayWarn)
        assertNotNull(parsedXray)
        assertEquals(LogLevel.WARNING, parsedXray!!.level)

        val parsedPlatform = AppLogBuffer.parseLogcatLine(platformErr)
        assertNotNull(parsedPlatform)
        assertEquals(LogLevel.ERROR, parsedPlatform!!.level)

        val parsedFatal = AppLogBuffer.parseLogcatLine(fatalOplus)
        assertNotNull(parsedFatal)
        assertEquals(LogLevel.ERROR, parsedFatal!!.level)
    }

    @Test
    fun skipsOwnAppLogBufferTag() {
        val ownLine =
            "12-17 18:19:31.769 I/AppLogBuffer(12345): [BoxService] onStartCommand"
        assertNull(AppLogBuffer.parseLogcatLine(ownLine))
    }
}
