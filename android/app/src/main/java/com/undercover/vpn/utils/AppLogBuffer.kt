package com.undercover.vpn.utils

import android.os.Process
import android.util.Log
import com.undercover.vpn.compose.screen.log.LogEntryData
import com.undercover.vpn.compose.screen.log.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedList
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object AppLogBuffer {
    private const val MAX_ENTRIES = 1500
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val history = LinkedList<LogEntryData>()
    private val _liveEntries = MutableSharedFlow<LogEntryData>(extraBufferCapacity = 256)
    val liveEntries: SharedFlow<LogEntryData> = _liveEntries.asSharedFlow()

    private val captureStarted = AtomicBoolean(false)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val allowedLogcatTagPrefixes = listOf(
        "BoxService",
        "VPNService",
        "PlatformInterface",
        "RoutingConfig",
        "ByeDpi",
        "proxy",
        "Xray",
        "ProfileImport",
        "NewProfile",
        "Dashboard",
        "LocationDetector",
        "FirstProfile",
        "RuleSet",
        "IpInfoProbe",
        "LatencyProbe",
        "Update",
        "Hook",
        "SingBox",
        "sing-box",
        "DefaultNetwork",
        "CommandClient",
        "GoLog",
        "Go",
        "AndroidRuntime",
        "System.err",
        "FATAL",
        "Undercover",
    )

    // OEM / GPU / UI framework tags that emit benign E-level noise (e.g. ColorOS/Realme OplusBracketLog, OpenGLRenderer)
    private val ignoredLogcatTagPrefixes = listOf(
        "Oplus",
        "Color",
        "OpenGLRenderer",
        "libEGL",
        "Adreno",
        "Mali",
        "Surface",
        "BLASTBufferQueue",
        "ViewRootImpl",
        "HWUI",
        "Choreographer",
        "InputTransport",
        "ImeTracker",
        "InsetsController",
        "gralloc",
        "GraphicBuffer",
    )

    fun d(tag: String, message: String) {
        Log.d("AppLogBuffer", "[$tag] $message")
        record(LogLevel.DEBUG, tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i("AppLogBuffer", "[$tag] $message")
        record(LogLevel.INFO, tag, message)
    }

    fun w(tag: String, message: String) {
        Log.w("AppLogBuffer", "[$tag] $message")
        record(LogLevel.WARNING, tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e("AppLogBuffer", "[$tag] $message", throwable)
        } else {
            Log.e("AppLogBuffer", "[$tag] $message")
        }
        val full = if (throwable != null) "$message: ${throwable.message}" else message
        record(LogLevel.ERROR, tag, full)
    }

    private fun record(level: LogLevel, tag: String, message: String) {
        val ts = synchronized(timeFormat) { timeFormat.format(Date()) }
        val formatted = "$ts [${level.label.uppercase()}] [$tag] $message"
        val entry = LogEntryData(level = level, message = formatted)
        synchronized(lock) {
            if (history.size >= MAX_ENTRIES) {
                history.removeFirst()
            }
            history.addLast(entry)
        }
        _liveEntries.tryEmit(entry)
    }

    fun snapshot(): List<LogEntryData> = synchronized(lock) {
        history.toList()
    }

    fun clear() {
        synchronized(lock) {
            history.clear()
        }
    }

    fun startCapture() {
        if (!captureStarted.compareAndSet(false, true)) return
        scope.launch {
            try {
                val pid = Process.myPid().toString()
                val process = ProcessBuilder("logcat", "--pid=$pid", "-v", "time")
                    .redirectErrorStream(true)
                    .start()
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val raw = line ?: continue
                        val parsed = parseLogcatLine(raw) ?: continue
                        synchronized(lock) {
                            if (history.size >= MAX_ENTRIES) {
                                history.removeFirst()
                            }
                            history.addLast(parsed)
                        }
                        _liveEntries.tryEmit(parsed)
                    }
                }
            } catch (e: Exception) {
                Log.w("AppLogBuffer", "logcat capture stopped: ${e.message}")
            }
        }
    }

    internal fun parseLogcatLine(raw: String): LogEntryData? {
        if (raw.startsWith("---------")) return null
        // Format: "12-03 15:16:14.123 I/Tag(1234): message"
        val match = LOGCAT_REGEX.matchEntire(raw) ?: return null
        val time = match.groupValues[1]
        val levelChar = match.groupValues[2]
        val tag = match.groupValues[3].trim()
        val msg = match.groupValues[4]

        // Skip our own direct Log.* calls that were already recorded via record()
        if (tag == "AppLogBuffer") return null

        val isFatalLevel = levelChar == "F" || levelChar == "A"
        val isErrorLevel = levelChar == "E" || isFatalLevel
        val isAllowedTag = allowedLogcatTagPrefixes.any { tag.startsWith(it, ignoreCase = true) }
        val isIgnoredNoiseTag = !isFatalLevel &&
            !isAllowedTag &&
            ignoredLogcatTagPrefixes.any { tag.startsWith(it, ignoreCase = true) }
        if (isIgnoredNoiseTag) return null
        if (!isErrorLevel && !isAllowedTag) return null

        val level = when (levelChar) {
            "E", "F", "A" -> LogLevel.ERROR
            "W" -> LogLevel.WARNING
            "I" -> LogLevel.INFO
            "D" -> LogLevel.DEBUG
            "V" -> LogLevel.TRACE
            else -> LogLevel.INFO
        }
        return LogEntryData(
            level = level,
            message = "$time [$levelChar/$tag] $msg",
        )
    }

    private val LOGCAT_REGEX = Regex("""^\d{2}-\d{2}\s+(\d{2}:\d{2}:\d{2}\.\d{3})\s+([VDIWEFA])/([^:(]+)\(\s*\d+\):\s*(.*)$""")
}
