package com.undercover.vpn.bg

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.MutableLiveData
import go.Seq
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.SystemProxyStatus
import com.undercover.vpn.Application
import com.undercover.vpn.byedpi.ByeDpiManager
import com.undercover.vpn.routing.RoutingConfig
import com.undercover.vpn.R
import com.undercover.vpn.compose.MainActivity
import com.undercover.vpn.constant.Action
import com.undercover.vpn.constant.Alert
import com.undercover.vpn.constant.Status
import com.undercover.vpn.database.Profile
import com.undercover.vpn.database.ProfileManager
import com.undercover.vpn.database.Settings
import com.undercover.vpn.ktx.hasPermission
import com.undercover.vpn.vendor.Vendor
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

class BoxService(private val service: Service, private val platformInterface: PlatformInterface) : CommandServerHandler {
    companion object {
        private const val PROFILE_UPDATE_INTERVAL = 15L * 60 * 1000 // 15 minutes in milliseconds
        private const val TAG = "BoxService"

        fun start() {
            val intent =
                runBlocking {
                    withContext(Dispatchers.IO) {
                        Intent(Application.application, Settings.serviceClass())
                    }
                }
            ContextCompat.startForegroundService(Application.application, intent)
        }

        fun stop() {
            Application.application.sendBroadcast(
                Intent(Action.SERVICE_CLOSE).setPackage(
                    Application.application.packageName,
                ),
            )
        }
    }

    var fileDescriptor: ParcelFileDescriptor? = null

    private val status = MutableLiveData(Status.Stopped)
    private val binder = ServiceBinder(status)
    private val notification = ServiceNotification(status, service)
    private lateinit var commandServer: CommandServer

    private var receiverRegistered = false
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Action.SERVICE_CLOSE -> {
                        stopService()
                    }

                    PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            serviceUpdateIdleMode()
                        }
                    }
                }
            }
        }

    private fun startCommandServer() {
        val commandServer = CommandServer(this, platformInterface)
        commandServer.start()
        this.commandServer = commandServer
    }

    private var lastProfileName = ""
    private var startJob: kotlinx.coroutines.Job? = null
    private var healthCheckJob: kotlinx.coroutines.Job? = null

    private suspend fun startService() {
        try {
            withContext(Dispatchers.Main) {
                notification.show(lastProfileName, R.string.status_starting)
            }

            val userProfile = com.undercover.vpn.database.UserProfileManager.getActiveProfile()
            var primaryServerId = userProfile.primaryServerId
            if (primaryServerId <= 0L) {
                primaryServerId = Settings.selectedProfile
            }
            if (primaryServerId <= 0L) {
                primaryServerId = ProfileManager.list().firstOrNull()?.id ?: -1L
            }
            if (primaryServerId <= 0L) {
                stopAndAlert(Alert.EmptyConfiguration)
                return
            }
            if (userProfile.primaryServerId != primaryServerId) {
                userProfile.primaryServerId = primaryServerId
                com.undercover.vpn.database.UserProfileManager.update(userProfile)
            }

            val profile = ProfileManager.get(primaryServerId)
            if (profile == null) {
                stopAndAlert(Alert.EmptyConfiguration)
                return
            }

            val content = File(profile.typed.path).readText()
            if (content.isBlank()) {
                stopAndAlert(Alert.EmptyConfiguration)
                return
            }

            lastProfileName = if (userProfile.dualServerEnabled && userProfile.secondaryServerId > 0L) {
                val secName = ProfileManager.get(userProfile.secondaryServerId)?.name
                if (!secName.isNullOrEmpty()) "${userProfile.name}: ${profile.name} + $secName" else "${userProfile.name}: ${profile.name}"
            } else {
                "${userProfile.name}: ${profile.name}"
            }
            withContext(Dispatchers.Main) {
                notification.show(lastProfileName, R.string.status_starting)
            }

            DefaultNetworkMonitor.start()

            if (!kotlinx.coroutines.currentCoroutineContext().isActive || status.value != Status.Starting) {
                return
            }

            try {
                com.undercover.vpn.utils.AppLogBuffer.i(
                    TAG,
                    "Starting core with profile '${profile.name}' (node=${userProfile.primaryNodeTag ?: "default"})",
                )
                val applied = applyRouting(profile, content, userProfile)
                com.undercover.vpn.utils.AppLogBuffer.i(
                    TAG,
                    "Config ready (byeDpiPort=${ByeDpiManager.port}, xrayRunning=${XrayManager.isRunning})",
                )
                commandServer.startOrReloadService(
                    applied.configJson,
                    OverrideOptions().apply {
                        autoRedirect = Settings.autoRedirect
                    },
                )
                syncPrimarySelector(applied.selectorTag, applied.selectedNodeTag)
                com.undercover.vpn.utils.AppLogBuffer.i(TAG, "Core startOrReloadService completed")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                com.undercover.vpn.utils.AppLogBuffer.e(TAG, "startOrReloadService failed", e)
                if (status.value == Status.Starting) {
                    stopAndAlert(Alert.CreateService, e.message)
                }
                return
            }

            if (!kotlinx.coroutines.currentCoroutineContext().isActive || status.value != Status.Starting) {
                return
            }

            if (commandServer.needWIFIState()) {
                val wifiPermission =
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        android.Manifest.permission.ACCESS_FINE_LOCATION
                    } else {
                        android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
                    }
                if (!service.hasPermission(wifiPermission)) {
                    stopAndAlert(Alert.RequestLocationPermission)
                    return
                }
            }

            status.postValue(Status.Started)
            withContext(Dispatchers.Main) {
                notification.show(lastProfileName, R.string.status_started)
            }
            notification.start()
            if (Settings.byeDpiEnabled) {
                launchByeDpiHealthCheck()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Cancelled by user stopService()
        } catch (e: Exception) {
            if (status.value == Status.Starting) {
                stopAndAlert(Alert.StartService, e.message)
            }
            return
        }
    }

    private data class AppliedRouting(
        val configJson: String,
        val selectorTag: String?,
        val selectedNodeTag: String?,
    )

    private fun syncPrimarySelector(selectorTag: String?, nodeTag: String?) {
        if (selectorTag.isNullOrBlank() || nodeTag.isNullOrBlank()) return
        runCatching {
            Libbox.newStandaloneCommandClient().selectOutbound(selectorTag, nodeTag)
        }.onFailure {
            Log.d(TAG, "selectOutbound($selectorTag -> $nodeTag) skipped: ${it.message}")
        }
    }

    /**
     * Brings the embedded ByeDPI proxy in line with settings and returns the
     * profile the core should actually run, with per-app routing rules injected.
     *
     * ByeDPI has to be listening before the core starts, because its outbound
     * carries a port that is only allocated at runtime.
     */
    private suspend fun applyRouting(
        profile: Profile,
        content: String,
        userProfile: com.undercover.vpn.database.UserProfile,
    ): AppliedRouting {
        var migrated = com.undercover.vpn.shared.parser.SingBoxConfigMigrator.migrate(content)
        val byeDpiPort = if (Settings.byeDpiEnabled) {
            ByeDpiManager.port ?: ByeDpiManager.start(Settings.byeDpiStrategy)
        } else {
            ByeDpiManager.stop()
            null
        }
        if (Settings.byeDpiEnabled && byeDpiPort == null) {
            Log.e(TAG, "ByeDPI did not start; its apps will fall through to the profile rules")
        }

        val resolvedChannels = mutableListOf<RoutingConfig.ResolvedChannel>()
        val xrayEndpoints = mutableListOf<Pair<Int, Pair<String?, String?>>>()
        val nodesInfo = com.undercover.vpn.shared.parser.SubscriptionNodesHelper
            .extractNodesInfo(migrated, profile.typed.path)
        val effectivePrimaryNodeTag = userProfile.primaryNodeTag
            ?.takeIf { tag -> nodesInfo.nodes.isEmpty() || nodesInfo.nodes.any { it.tag == tag } }
            ?: nodesInfo.selectedNodeTag
            ?: "proxy"
        val selectorTag = nodesInfo.selectorTag
        if (!selectorTag.isNullOrEmpty() && nodesInfo.selectedNodeTag != effectivePrimaryNodeTag) {
            com.undercover.vpn.shared.parser.SubscriptionNodesHelper
                .selectNodeInConfig(migrated, selectorTag, effectivePrimaryNodeTag)
                ?.let { migrated = it }
        }
        val primaryXrayMap = com.undercover.vpn.shared.parser.SubscriptionNodesHelper.loadXrayMap(profile.typed.path)
        val primaryUsesXray = primaryXrayMap[effectivePrimaryNodeTag] != null ||
            (nodesInfo.nodes.isEmpty() && primaryXrayMap["proxy"] != null) ||
            (primaryXrayMap.isNotEmpty() && isLocalSocksOutbound(migrated, effectivePrimaryNodeTag))
        if (primaryUsesXray) {
            xrayEndpoints.add(0 to (profile.typed.path to effectivePrimaryNodeTag))
        }
        com.undercover.vpn.utils.AppLogBuffer.i(
            TAG,
            "Resolved primary node='$effectivePrimaryNodeTag' (usesXray=$primaryUsesXray, xrayMapSize=${primaryXrayMap.size})",
        )
        logActiveOutboundSummary(migrated, effectivePrimaryNodeTag)

        if (Settings.isProMode) {
            userProfile.channels.forEachIndexed { idx, ch ->
                val slotIndex = idx + 1
                val chProfile = ProfileManager.get(ch.serverId) ?: return@forEachIndexed
                val chFile = File(chProfile.typed.path)
                if (!chFile.exists()) return@forEachIndexed
                val chConfig = chFile.readText()
                val chXray = com.undercover.vpn.shared.parser.SubscriptionNodesHelper.loadXrayConfigForNode(
                    chProfile.typed.path,
                    ch.nodeTag ?: "proxy",
                )
                val usesXray = chXray != null
                resolvedChannels.add(
                    RoutingConfig.ResolvedChannel(
                        slotIndex = slotIndex,
                        channel = ch,
                        configJson = chConfig,
                        usesXray = usesXray,
                    ),
                )
                if (usesXray) {
                    xrayEndpoints.add(slotIndex to (chProfile.typed.path to ch.nodeTag))
                }
            }
        }

        val anyXray = primaryUsesXray || resolvedChannels.any { it.usesXray }

        val xrayAuth = if (anyXray) {
            val existingAuth = XrayManager.currentAuth
            if (XrayManager.isRunning && existingAuth != null) {
                existingAuth
            } else {
                XrayManager.prepareSession()
            }
        } else {
            XrayManager.stop()
            null
        }

        val generated = RoutingConfig.applyMulti(
            configJson = migrated,
            byeDpiPort = byeDpiPort,
            userProfile = userProfile,
            channels = resolvedChannels,
            keepSubscriptionRouting = profile.typed.keepSubscriptionRouting,
            xrayAuth = xrayAuth,
            byeDpiAuth = ByeDpiManager.currentAuth,
        )

        // Persist so the profile on disk always reflects what the UI says. Generation
        // strips its own previous output first, so rewriting on every start converges
        // instead of accumulating. Failing to write is not fatal — the core still gets
        // the generated config for this run.
        if (generated != content) {
            runCatching { File(profile.typed.path).writeText(generated) }
                .onFailure { Log.e(TAG, "failed to persist generated routing rules", it) }
        }

        com.undercover.vpn.routing.RuleSetManager.ensureUpdatedInBackground()

        if (anyXray) {
            XrayManager.ensureForMultiConfig(
                context = service,
                endpoints = xrayEndpoints,
                auth = xrayAuth,
            )
        } else {
            XrayManager.stop()
        }

        return AppliedRouting(
            configJson = generated,
            selectorTag = nodesInfo.selectorTag,
            selectedNodeTag = effectivePrimaryNodeTag,
        )
    }

    private fun isLocalSocksOutbound(configJson: String, targetTag: String): Boolean {
        return runCatching {
            val outbounds = org.json.JSONObject(configJson).optJSONArray("outbounds") ?: return false
            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                if (ob.optString("tag") == targetTag &&
                    ob.optString("type") == "socks" &&
                    targetTag != "byedpi-out" &&
                    (ob.optString("server") == "127.0.0.1" || ob.optString("server") == "localhost")
                ) {
                    return true
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun logActiveOutboundSummary(configJson: String, targetTag: String) {
        runCatching {
            val utcNow = java.time.Instant.now().toString()
            val outbounds = org.json.JSONObject(configJson).optJSONArray("outbounds") ?: return
            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                if (ob.optString("tag") != targetTag) continue
                val type = ob.optString("type")
                val server = ob.optString("server")
                val port = ob.optInt("server_port", 0)
                val flow = ob.optString("flow")
                val tls = ob.optJSONObject("tls")
                val sni = tls?.optString("server_name").orEmpty()
                val fp = tls?.optJSONObject("utls")?.optString("fingerprint").orEmpty()
                val reality = tls?.optJSONObject("reality")
                val realityEnabled = reality?.optBoolean("enabled", false) == true
                val pbk = reality?.optString("public_key").orEmpty()
                val sid = reality?.optString("short_id").orEmpty()
                val transport = ob.optJSONObject("transport")?.optString("type").orEmpty()
                com.undercover.vpn.utils.AppLogBuffer.i(
                    TAG,
                    "Outbound diag: utc=$utcNow type=$type server=$server:$port flow=$flow " +
                        "transport=$transport sni=$sni fp=$fp reality=$realityEnabled " +
                        "pbk=${pbk.take(6)}(${pbk.length}) sidLen=${sid.length}",
                )
                return
            }
        }
    }

    override fun serviceStop() {
        notification.close()
        status.postValue(Status.Starting)
        val pfd = fileDescriptor
        if (pfd != null) {
            pfd.close()
            fileDescriptor = null
        }
        closeService()
    }

    override fun serviceReload() {
        runBlocking {
            serviceReload0()
        }
    }

    suspend fun serviceReload0() {
        val userProfile = com.undercover.vpn.database.UserProfileManager.getActiveProfile()
        var primaryServerId = userProfile.primaryServerId
        if (primaryServerId <= 0L) {
            primaryServerId = Settings.selectedProfile
        }
        if (primaryServerId <= 0L) {
            primaryServerId = ProfileManager.list().firstOrNull()?.id ?: -1L
        }
        if (primaryServerId <= 0L) {
            stopAndAlert(Alert.EmptyConfiguration)
            return
        }

        val profile = ProfileManager.get(primaryServerId)
        if (profile == null) {
            stopAndAlert(Alert.EmptyConfiguration)
            return
        }

        val content = File(profile.typed.path).readText()
        if (content.isBlank()) {
            stopAndAlert(Alert.EmptyConfiguration)
            return
        }
        lastProfileName = if (userProfile.dualServerEnabled && userProfile.secondaryServerId > 0L) {
            val secName = ProfileManager.get(userProfile.secondaryServerId)?.name
            if (!secName.isNullOrEmpty()) "${userProfile.name}: ${profile.name} + $secName" else "${userProfile.name}: ${profile.name}"
        } else {
            "${userProfile.name}: ${profile.name}"
        }
        try {
            val applied = applyRouting(profile, content, userProfile)
            commandServer.startOrReloadService(
                applied.configJson,
                OverrideOptions().apply {
                    autoRedirect = Settings.autoRedirect
                },
            )
            syncPrimarySelector(applied.selectorTag, applied.selectedNodeTag)
            com.undercover.vpn.utils.AppLogBuffer.i(TAG, "Core serviceReload completed")
        } catch (e: Exception) {
            com.undercover.vpn.utils.AppLogBuffer.e(TAG, "serviceReload failed", e)
            stopAndAlert(Alert.CreateService, e.message)
            return
        }

        if (commandServer.needWIFIState()) {
            val wifiPermission =
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                } else {
                    android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
                }
            if (!service.hasPermission(wifiPermission)) {
                stopAndAlert(Alert.RequestLocationPermission)
                return
            }
        }
    }

    override fun getSystemProxyStatus(): SystemProxyStatus? {
        val status = SystemProxyStatus()
        if (service is VPNService) {
            status.available = service.systemProxyAvailable
            status.enabled = service.systemProxyEnabled
        }
        return status
    }

    override fun setSystemProxyEnabled(isEnabled: Boolean) {
        serviceReload()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun serviceUpdateIdleMode() {
        if (Application.powerManager.isDeviceIdleMode) {
            commandServer.pause()
        } else {
            commandServer.wake()
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun stopService() {
        if (status.value != Status.Started && status.value != Status.Starting) return
        com.undercover.vpn.utils.AppLogBuffer.i(TAG, "Stopping VPN service (status=${status.value})")
        status.value = Status.Stopping
        startJob?.cancel()
        startJob = null
        if (receiverRegistered) {
            runCatching { service.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        notification.close()
        GlobalScope.launch(Dispatchers.IO) {
            val pfd = fileDescriptor
            if (pfd != null) {
                runCatching { pfd.close() }
                fileDescriptor = null
            }
            runCatching { DefaultNetworkMonitor.stop() }
            closeService()
            if (::commandServer.isInitialized) {
                runCatching { commandServer.close() }
            }
            Settings.startedByUser = false
            withContext(Dispatchers.Main) {
                status.value = Status.Stopped
                service.stopSelf()
            }
        }
    }

    private fun closeService() {
        healthCheckJob?.cancel()
        healthCheckJob = null
        com.undercover.vpn.byedpi.ByeDpiRuntimeState.resetFallback()
        XrayManager.stop()
        runBlocking {
            ByeDpiManager.stop()
        }
        if (::commandServer.isInitialized) {
            runCatching {
                commandServer.closeService()
            }.onFailure {
                runCatching { commandServer.setError("android: close service: ${it.message}") }
            }
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun launchByeDpiHealthCheck() {
        healthCheckJob?.cancel()
        healthCheckJob = GlobalScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(1500)
            val port = ByeDpiManager.port ?: return@launch
            val prevYt = com.undercover.vpn.byedpi.ByeDpiRuntimeState.isYouTubeVpnFallback
            val prevDiscord = com.undercover.vpn.byedpi.ByeDpiRuntimeState.isDiscordVpnFallback
            val status = com.undercover.vpn.byedpi.ByeDpiRuntimeState.checkHealth(port)
            if (status.ytWorking == prevYt || status.discordWorking == prevDiscord) {
                Log.w(TAG, "ByeDPI status changed (ytPassed=${status.ytWorking}, discordPassed=${status.discordWorking}). Reloading service...")
                serviceReload0()
            }
        }
    }

    private suspend fun stopAndAlert(type: Alert, message: String? = null) {
        com.undercover.vpn.utils.AppLogBuffer.e(TAG, "Service alert [$type]: ${message.orEmpty()}")
        Settings.startedByUser = false
        val pfd = fileDescriptor
        if (pfd != null) {
            pfd.close()
            fileDescriptor = null
        }
        DefaultNetworkMonitor.stop()
        if (::commandServer.isInitialized) {
            closeService()
            commandServer.close()
        }
        withContext(Dispatchers.Main) {
            if (receiverRegistered) {
                service.unregisterReceiver(receiver)
                receiverRegistered = false
            }
            notification.close()
            binder.broadcast { callback ->
                callback.onServiceAlert(type.ordinal, message)
            }
            status.value = Status.Stopped
            service.stopSelf()
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("SameReturnValue")
    internal fun onStartCommand(): Int {
        if (status.value != Status.Stopped) return Service.START_NOT_STICKY
        com.undercover.vpn.utils.AppLogBuffer.startCapture()
        com.undercover.vpn.utils.AppLogBuffer.i(TAG, "onStartCommand: starting VPN service")
        status.value = Status.Starting

        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                service,
                receiver,
                IntentFilter().apply {
                    addAction(Action.SERVICE_CLOSE)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
                    }
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }

        startJob = GlobalScope.launch(Dispatchers.IO) {
            Settings.startedByUser = true
            try {
                startCommandServer()
            } catch (e: kotlinx.coroutines.CancellationException) {
                return@launch
            } catch (e: Exception) {
                if (status.value == Status.Starting) {
                    stopAndAlert(Alert.StartCommandServer, e.message)
                }
                return@launch
            }
            if (!kotlinx.coroutines.currentCoroutineContext().isActive || status.value != Status.Starting) {
                return@launch
            }
            startService()
        }
        return Service.START_NOT_STICKY
    }

    internal fun onBind(): IBinder = binder

    internal fun onDestroy() {
        binder.close()
    }

    internal fun onRevoke() {
        stopService()
    }

    internal fun sendNotification(notification: Notification) {
        val builder =
            NotificationCompat.Builder(service, notification.identifier).setShowWhen(false)
                .setContentTitle(notification.title).setContentText(notification.body)
                .setOnlyAlertOnce(true).setSmallIcon(R.drawable.ic_menu)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
        if (!notification.subtitle.isNullOrBlank()) {
            builder.setContentInfo(notification.subtitle)
        }
        if (!notification.openURL.isNullOrBlank()) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    service,
                    0,
                    Intent(
                        service,
                        MainActivity::class.java,
                    ).apply {
                        setAction(Action.OPEN_URL).setData(Uri.parse(notification.openURL))
                        setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    },
                    ServiceNotification.flags,
                ),
            )
        }
        GlobalScope.launch(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Application.notification.createNotificationChannel(
                    NotificationChannel(
                        notification.identifier,
                        notification.typeName,
                        NotificationManager.IMPORTANCE_HIGH,
                    ),
                )
            }
            Application.notification.notify(notification.typeID, builder.build())
        }
    }

    internal fun cancelNotification(identifier: String, typeID: Int) {
        GlobalScope.launch(Dispatchers.Main) {
            Application.notification.cancel(identifier, typeID)
        }
    }

    override fun triggerNativeCrash() {
        Thread {
            Thread.sleep(200)
            throw RuntimeException("debug native crash")
        }.start()
    }

    override fun writeDebugMessage(message: String?) {
        if (!message.isNullOrBlank()) {
            com.undercover.vpn.utils.AppLogBuffer.d("sing-box", message)
        }
    }

    override fun connectSSHAgent(): Int = -1
}
