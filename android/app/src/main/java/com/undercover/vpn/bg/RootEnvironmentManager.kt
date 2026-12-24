package com.undercover.vpn.bg

import android.content.Context
import android.content.pm.PackageManager
import com.topjohnwu.superuser.Shell
import com.undercover.vpn.utils.HookStatusClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class RootManager(val displayName: String) {
    MAGISK("Magisk"),
    KERNELSU("KernelSU"),
    APATCH("APatch"),
    UNKNOWN("Root"),
}

enum class RootModuleSpec(
    val displayName: String,
    val description: String,
    val githubLatestApiUrl: String,
) {
    ZYGISK_NEXT(
        displayName = "Zygisk Next",
        description = "Необходим для работы LSPosed на KernelSU / APatch или Magisk без встроенного Zygisk",
        githubLatestApiUrl = "https://api.github.com/repos/Dr-TSNG/ZygiskNext/releases/latest",
    ),
    LSPOSED(
        displayName = "LSPosed (API 100/101)",
        description = "Позволяет активировать встроенный модуль скрытия VPN от банков и антифрода",
        githubLatestApiUrl = "https://api.github.com/repos/JingMatrix/LSPosed/releases/latest",
    ),
}

data class RootEnvironmentStatus(
    val rootGranted: Boolean = false,
    val manager: RootManager = RootManager.UNKNOWN,
    val managerVersion: String = "",
    val zygiskActive: Boolean = false,
    val lsposedInstalled: Boolean = false,
    val hookActive: Boolean = false,
)

object RootEnvironmentManager {

    private val SU_PATHS = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/debug_ramdisk/su",
        "/system/app/Superuser.apk",
    )

    private val ROOT_MANAGER_PACKAGES = mapOf(
        "com.topjohnwu.magisk" to RootManager.MAGISK,
        "io.github.vvb2060.magisk" to RootManager.MAGISK,
        "me.weishu.kernelsu" to RootManager.KERNELSU,
        "me.bmax.apatch" to RootManager.APATCH,
    )

    /**
     * Checks for root indicators WITHOUT triggering a Magisk/KernelSU permission prompt.
     */
    fun detectRootSilently(context: Context): Boolean {
        if (SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            return true
        }
        val pm = context.packageManager
        for (pkg in ROOT_MANAGER_PACKAGES.keys) {
            val installed = runCatching {
                pm.getPackageInfo(pkg, PackageManager.GET_META_DATA)
                true
            }.getOrDefault(false)
            if (installed) return true
        }
        return false
    }

    /**
     * Explicitly triggers the root permission dialog (Magisk / KernelSU / APatch).
     */
    suspend fun requestRootAccess(): Boolean = withContext(Dispatchers.IO) {
        RootClient.checkRootAvailable()
    }

    /**
     * Inspects installed root manager, Zygisk, LSPosed, and Undercover hook status.
     * Should only be called after [requestRootAccess] returns true.
     */
    suspend fun inspectEnvironment(context: Context): RootEnvironmentStatus = withContext(Dispatchers.IO) {
        val rootGranted = Shell.getShell().isRoot
        if (!rootGranted) {
            return@withContext RootEnvironmentStatus(rootGranted = false)
        }

        val magiskVer = runShellLine("command -v magisk >/dev/null 2>&1 && magisk -v")
        val ksuVer = runShellLine("command -v ksud >/dev/null 2>&1 && ksud -V")
        val apatchVer = runShellLine("command -v apd >/dev/null 2>&1 && apd -V")

        val (manager, version) = when {
            magiskVer.isNotBlank() -> RootManager.MAGISK to magiskVer
            ksuVer.isNotBlank() -> RootManager.KERNELSU to ksuVer
            apatchVer.isNotBlank() -> RootManager.APATCH to apatchVer
            else -> RootManager.UNKNOWN to ""
        }

        val zygiskModulePresent = runShellLine(
            "ls -d /data/adb/modules/*zygisk* /data/adb/modules/*rezygisk* 2>/dev/null | head -n 1",
        ).isNotBlank()
        val magiskZygiskSetting = if (manager == RootManager.MAGISK) {
            runShellLine("magisk --sqlite \"SELECT value FROM settings WHERE key='zygisk';\"").contains("value=1")
        } else {
            false
        }
        val zygiskActive = zygiskModulePresent || magiskZygiskSetting

        val lsposedInstalled = runShellLine(
            "ls -d /data/adb/modules/*lsposed* /data/adb/lspd 2>/dev/null | head -n 1",
        ).isNotBlank()

        runCatching { HookStatusClient.register(context) }
        val hookActive = HookStatusClient.status.value?.active == true

        RootEnvironmentStatus(
            rootGranted = true,
            manager = manager,
            managerVersion = version,
            zygiskActive = zygiskActive,
            lsposedInstalled = lsposedInstalled,
            hookActive = hookActive,
        )
    }

    /**
     * Downloads the latest official release ZIP from GitHub and installs it via
     * Magisk / KernelSU / APatch CLI.
     */
    suspend fun fetchAndInstallLatestModule(
        context: Context,
        module: RootModuleSpec,
        manager: RootManager,
        onLog: (String) -> Unit = {},
    ): Result<String> = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "${module.name.lowercase()}-module.zip")
        try {
            onLog("Поиск последнего релиза ${module.displayName}...")
            val releaseJson = httpGetText(module.githubLatestApiUrl)
            val assetUrl = parseLatestZipAssetUrl(releaseJson)
                ?: return@withContext Result.failure(IllegalStateException("ZIP-файл релиза не найден для ${module.displayName}"))

            onLog("Скачивание ${assetUrl.substringAfterLast('/')}...")
            downloadFile(assetUrl, tempZip)

            val installCmd = resolveInstallCommand(manager, tempZip.absolutePath)
                ?: return@withContext Result.failure(
                    IllegalStateException("Не найден CLI установщик для ${manager.displayName}"),
                )

            onLog("Установка через ${manager.displayName}...")
            val res = Shell.cmd(installCmd).exec()
            val output = (res.out + res.err).joinToString("\n")
            if (output.isNotBlank()) onLog(output.takeLast(600))

            if (res.isSuccess) {
                Result.success("${module.displayName} установлен. Требуется перезагрузка.")
            } else {
                Result.failure(IllegalStateException("Ошибка установки (код ${res.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { if (tempZip.exists()) tempZip.delete() }
        }
    }

    suspend fun rebootDevice() = withContext(Dispatchers.IO) {
        Shell.cmd("svc power reboot || reboot").exec()
    }

    internal fun resolveInstallCommand(manager: RootManager, zipPath: String): String? {
        val escaped = "'" + zipPath.replace("'", "'\\''") + "'"
        return when (manager) {
            RootManager.MAGISK -> "magisk --install-module $escaped"
            RootManager.KERNELSU -> "ksud module install $escaped"
            RootManager.APATCH -> "apd module install $escaped"
            RootManager.UNKNOWN -> null
        }
    }

    internal fun parseLatestZipAssetUrl(releaseJson: String): String? {
        if (releaseJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(releaseJson)
            val assets = root.optJSONArray("assets") ?: return null
            var fallback: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").lowercase()
                val url = asset.optString("browser_download_url")
                if (!name.endsWith(".zip") || url.isBlank()) continue
                if (name.contains("release") || name.contains("zygisk")) {
                    return url
                }
                if (fallback == null) fallback = url
            }
            fallback
        }.getOrNull()
    }

    private fun runShellLine(command: String): String {
        val res = Shell.cmd(command).exec()
        return res.out.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    private fun httpGetText(urlStr: String): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Undercover/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub API HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadFile(urlStr: String, target: File) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Undercover/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Download HTTP ${conn.responseCode}")
            }
            conn.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            conn?.disconnect()
        }
    }
}
