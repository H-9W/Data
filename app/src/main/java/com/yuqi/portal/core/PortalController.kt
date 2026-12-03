package com.yuqi.portal.core

import android.content.Context
import com.yuqi.portal.firewall.FirewallGate
import com.yuqi.portal.monitor.ClientMonitor
import com.yuqi.portal.monitor.MonitorSnapshot
import com.yuqi.portal.server.PortalHandler
import com.yuqi.portal.server.PortalServer
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.AuthOutcome
import com.yuqi.portal.session.DeviceSession
import com.yuqi.portal.session.SessionManager
import com.yuqi.portal.session.SessionStatus
import com.yuqi.portal.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 门户核心编排：环境检测、2 秒轮询、会话/防火墙联动、HTTP 门户服务。
 */
class PortalController private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: PortalController? = null

        fun get(context: Context): PortalController =
            instance ?: synchronized(this) {
                instance ?: PortalController(context.applicationContext).also { instance = it }
            }

        private const val HISTORY_SIZE = 60
        private const val LOG_LIMIT = 100
        private const val HOTSPOT_GRACE_MS = 15_000L

        private val LANGUAGE_TAG = Regex("^[a-z]{2}(-[A-Z]{2})?$")
        private val GENERIC_MODELS = setOf("K", "U", "W", "WV", "MOBILE", "TABLET", "LINUX", "ANDROID")

        /** 从浏览器 UA 中提取真实设备型号，例如 `Android 14; 23127PN0CC Build/...`。 */
        fun parseDeviceModel(userAgent: String): String? {
            val inside = Regex("\\(([^)]*)\\)").find(userAgent)?.groupValues?.get(1) ?: return null
            val cleaned = inside.split(';')
                .map { it.replace(Regex("\\s+Build/.*$"), "").trim() }
                .filter { it.isNotEmpty() }
            val androidIdx = cleaned.indexOfFirst { it.startsWith("Android", ignoreCase = true) }
            val candidates = if (androidIdx >= 0) cleaned.drop(androidIdx + 1) else cleaned
            val model = candidates.firstOrNull {
                !LANGUAGE_TAG.matches(it) && it.uppercase(Locale.US) !in GENERIC_MODELS
            } ?: return null
            return model.take(32)
        }
    }

    private val appContext = context.applicationContext
    private val settings = SettingsStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val logLock = Any()
    private val logs = ArrayDeque<String>()
    private val appliedAllows = HashMap<String, String>()
    private val tickLock = Any()

    /** 门户请求的 UA → 设备型号（如「23127PN0CC」），用于显示访客真实设备名称。 */
    private val userAgents = ConcurrentHashMap<String, String>()

    @Volatile
    private var hotspotMissingSince = 0L

    @Volatile
    private var firewall: FirewallGate? = null
    private var hotspot: HotspotInfo? = null
    private var iface: String = ""
    private var gateway: String = ""
    private var iptablesBinary: String = ""

    @Volatile
    private var running = false

    @Volatile
    private var starting = false

    @Volatile
    private var lastEnvAttemptAt = 0L

    @Volatile
    private var lastEnvSummary = ""

    @Volatile
    private var initialized = false

    private var loopJob: Job? = null
    private var portalServer: PortalServer? = null

    private val sessionManager = SessionManager(
        settings,
        onApproved = { mac, ip, _ ->
            scope.launch {
                val ok = runCatching { firewall?.allow(ip) == true }.getOrDefault(false)
                if (ok) synchronized(appliedAllows) { appliedAllows[mac] = ip }
            }
        },
        onRevoked = { ip ->
            synchronized(appliedAllows) {
                appliedAllows.entries.removeAll { it.value == ip }
            }
            scope.launch { runCatching { firewall?.revoke(ip) } }
        }
    )

    private val monitor = ClientMonitor(
        nameProvider = { ip ->
            val candidates = sessionManager.all().filter { it.ip == ip }
            (candidates.firstOrNull { it.status == SessionStatus.APPROVED } ?: candidates.firstOrNull())?.name
        },
        aliasProvider = { mac -> settings.deviceAlias(mac) },
        realNameProvider = { ip -> userAgents[ip] }
    )

    private val portalHandler = object : PortalHandler {
        override fun portalHtml(): String = ""

        override fun configJson(remoteIp: String): String {
            val gw = hotspot?.gatewayIp ?: gateway
            return JSONObject()
                .put("mode", settings.authMode.name)
                .put("gateway", gw)
                .put("port", _uiState.value.port)
                .toString()
        }

        override fun login(remoteIp: String, name: String, password: String): String {
            val key = keyForIp(remoteIp)
            val outcome = sessionManager.authenticate(remoteIp, key, name.trim(), password)
            return outcomeJson(outcome)
        }

        override fun requestAccess(remoteIp: String, name: String): String {
            val key = keyForIp(remoteIp)
            val outcome = sessionManager.requestAccess(remoteIp, key, name.trim())
            return outcomeJson(outcome)
        }

        override fun statusJson(remoteIp: String): String {
            val (status, name) = currentStatus(remoteIp)
            return JSONObject().put("status", status).put("name", name).toString()
        }

        override fun isApproved(remoteIp: String): Boolean = currentStatus(remoteIp).first == "APPROVED"

        override fun onRequest(remoteIp: String, path: String) {
            log("请求 $remoteIp $path")
        }

        override fun onUserAgent(remoteIp: String, userAgent: String) {
            val model = parseDeviceModel(userAgent) ?: return
            val previous = userAgents.put(remoteIp, model)
            if (previous != model) log("识别设备型号：$remoteIp → $model")
        }
    }

    fun init() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        scope.launch {
            runCatching { detectEnvironment() }.onFailure { log("环境检测失败：${it.message}") }
            runCatching { startLoop() }.onFailure { log("轮询启动失败：${it.message}") }
        }
    }

    fun refreshEnvironment() {
        scope.launch {
            runCatching {
                detectEnvironment(forceLog = true)
                if (running && firewall != null && hotspot != null) reinstallRules()
                tick()
            }.onFailure {
                log("重新检测失败：${it.message}")
                setMessage("重新检测失败：${it.message ?: "未知错误"}")
            }
        }
    }

    fun startPortal() {
        synchronized(this) {
            if (running || starting) {
                setMessage(if (running) "门户已在运行" else "正在启动门户，请稍候")
                return
            }
            starting = true
        }
        _uiState.update { it.copy(starting = true, scanning = true) }
        scope.launch {
            try {
                log("开始启动门户")
                detectEnvironment()

                val port = settings.portalPort
                val detected = NetworkProbe.detectHotspot(settings.overrideIface, settings.overrideGateway)
                hotspot = detected
                iface = detected?.interfaceName ?: ""
                gateway = detected?.gatewayIp ?: ""

                runCatching { firewall?.uninstall() }

                val server = PortalServer(appContext, portalHandler)
                if (!server.start(port)) {
                    log("HTTP 服务启动失败：端口 $port 可能被占用")
                    setMessage("HTTP 服务启动失败，端口 $port 可能被占用")
                    return@launch
                }
                portalServer = server
                running = true
                synchronized(appliedAllows) { appliedAllows.clear() }
                _uiState.update { it.copy(running = true, port = port, hotspot = detected) }
                log("HTTP 门户已启动：0.0.0.0:$port")

                val fw = firewall
                if (detected == null) {
                    setMessage("门户已启动，但未检测到热点，请开启个人热点")
                } else if (fw != null && RootShell.isRootAvailable()) {
                    val installed = runCatching {
                        fw.install(detected.interfaceName, detected.gatewayIp, port)
                    }.getOrDefault(false)
                    if (installed) {
                        log("iptables 规则已安装：${detected.interfaceName} ${detected.gatewayIp} -> $port")
                    } else {
                        log("iptables 规则安装失败")
                        setMessage("iptables 规则安装失败，自动弹窗可能不可用")
                    }
                } else {
                    val url = "http://${detected.gatewayIp}:$port/portal"
                    log("进入受限模式，门户地址 $url")
                    setMessage("受限模式：无 root/iptables，自动弹窗与拦截不可用，可手动访问 $url")
                }
            } catch (t: Throwable) {
                log("启动门户失败：${t.message}")
                setMessage("启动门户失败：${t.message ?: "未知错误"}")
                running = false
                runCatching { portalServer?.stop() }
                portalServer = null
                _uiState.update { it.copy(running = false) }
            } finally {
                starting = false
                _uiState.update { it.copy(starting = false, scanning = false) }
                runCatching { startLoop() }
                // 启动后的首轮刷新失败不应影响已经启动的门户
                if (running) runCatching { tick() }.onFailure { log("首轮刷新异常：${it.message}") }
            }
        }
    }

    fun stopPortal() {
        synchronized(this) { starting = false }
        scope.launch {
            runCatching {
                running = false
                runCatching { portalServer?.stop() }
                portalServer = null
                log("正在停止门户")
                runCatching { firewall?.uninstall() }
                synchronized(appliedAllows) { appliedAllows.clear() }
                monitor.reset()
                _uiState.update {
                    it.copy(
                        running = false,
                        starting = false,
                        devices = emptyList(),
                        onlineCount = 0,
                        pendingCount = sessionManager.pendingCount(),
                        totalUpBps = 0,
                        totalDownBps = 0
                    )
                }
                log("门户已停止")
            }.onFailure {
                log("停止门户异常：${it.message}")
                _uiState.update { it.copy(running = false, starting = false) }
            }
        }
    }

    fun approve(mac: String) {
        if (sessionManager.approve(mac)) {
            log("管理员已放行 $mac")
            refreshNow()
        } else {
            setMessage("未找到该设备会话")
        }
    }

    fun reject(mac: String) {
        if (sessionManager.reject(mac)) {
            log("管理员已拒绝 $mac")
            refreshNow()
        } else {
            setMessage("未找到该设备会话")
        }
    }

    fun disconnect(mac: String) {
        sessionManager.disconnect(mac)
        log("已断开 $mac")
        refreshNow()
    }

    /** 管理员为设备设置自定义名称，按 MAC 持久化。 */
    fun renameDevice(mac: String, name: String) {
        if (mac.isBlank()) return
        val trimmed = name.trim().take(24)
        settings.setDeviceAlias(mac, trimmed)
        log(if (trimmed.isEmpty()) "已清除设备名称 $mac" else "设备 $mac 命名为 $trimmed")
        refreshNow()
    }

    fun setAuthMode(mode: AuthMode) {
        settings.authMode = mode
        _uiState.update { it.copy(authMode = mode) }
        log("认证模式切换为${if (mode == AuthMode.PASSWORD) "密码登录" else "管理员审批"}")
    }

    fun setPassword(pwd: String): Boolean {
        if (pwd.length < 4) return false
        settings.setPassword(pwd)
        _uiState.update { it.copy(hasCustomPassword = true) }
        log("上网密码已更新")
        return true
    }

    fun clearApprovals() {
        sessionManager.all().filter { it.status == SessionStatus.APPROVED }
            .forEach { sessionManager.disconnect(it.mac) }
        settings.clearApprovals()
        synchronized(appliedAllows) { appliedAllows.clear() }
        log("已清空所有放行记录")
        refreshNow()
    }

    fun updateOverrides(iface: String?, gateway: String?) {
        settings.overrideIface = iface
        settings.overrideGateway = gateway
        _uiState.update {
            it.copy(overrideIface = iface?.trim().orEmpty(), overrideGateway = gateway?.trim().orEmpty())
        }
        scope.launch {
            detectEnvironment()
            if (running && hotspot != null) {
                reinstallRules()
                refreshNow()
            }
        }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun shutdown() {
        loopJob?.cancel()
        loopJob = null
        running = false
        starting = false
        runCatching { portalServer?.stop() }
        portalServer = null
        _uiState.update { it.copy(running = false) }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { firewall?.uninstall() }
        }
        scope.cancel()
    }

    // ---------------- 内部实现 ----------------

    private fun startLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (isActive) {
                try {
                    tick()
                } catch (t: Throwable) {
                    log("轮询异常：${t.message}")
                }
                delay(2000)
            }
        }
    }

    private fun tick() {
        synchronized(tickLock) { tickInternal() }
    }

    private fun tickInternal() {
        val detection = NetworkProbe.detect(settings.overrideIface, settings.overrideGateway)
        val detected = detection.hotspot
        val fw = firewall
        val previous = hotspot
        val now = System.currentTimeMillis()

        if (detected == null) {
            if (previous != null && hotspotMissingSince == 0L) hotspotMissingSince = now
            // 检测偶发失败（su 超时、dumpsys 抖动）时保留上次状态，避免设备列表整体消失
            if (previous != null && now - hotspotMissingSince < HOTSPOT_GRACE_MS) {
                _uiState.update {
                    it.copy(scanning = false, starting = starting, running = running)
                }
                maybeRetryEnvironment()
                return
            }
            hotspot = null
            gateway = ""
            iface = ""
            if (previous != null) {
                log("热点已消失（${detection.source}）")
                monitor.reset()
                // 只在「从有到无」时提示一次，避免每 2 秒重复弹窗遮挡操作
                if (running) setMessage("未检测到热点，请先开启个人热点")
            }
            _uiState.update {
                it.copy(
                    hotspot = null,
                    scanning = false,
                    starting = starting,
                    running = running,
                    devices = emptyList(),
                    onlineCount = 0,
                    pendingCount = sessionManager.pendingCount(),
                    totalUpBps = 0,
                    totalDownBps = 0
                )
            }
            maybeRetryEnvironment()
            return
        }
        hotspotMissingSince = 0L

        if (previous?.interfaceName != detected.interfaceName || previous?.gatewayIp != detected.gatewayIp) {
            log("热点检测：${detected.interfaceName} ${detected.gatewayIp}/${detected.prefixLength}（${detection.source}）")
        }

        val ifaceChanged = iface.isNotEmpty() && iface != detected.interfaceName
        val gatewayChanged = gateway.isNotEmpty() && gateway != detected.gatewayIp
        hotspot = detected
        gateway = detected.gatewayIp
        if (running && fw != null && (ifaceChanged || gatewayChanged)) {
            log("热点网络变化，重新安装拦截规则")
            reinstallRules()
        }
        // 门户先于热点启动、或首次安装失败时，持续重试直到规则生效
        if (running && fw != null && !fw.isInstalled()) {
            reinstallRules()
        }
        iface = detected.interfaceName
        maybeRetryEnvironment()

        // 即使门户未启动也展示热点内的设备，只是不读取防火墙计数
        val snapshot: MonitorSnapshot = monitor.sample(detected, if (running) fw else null)
        val onlineIps = snapshot.devices.filter { it.online }.map { it.ip }.toSet()

        val devices = LinkedHashMap<String, DeviceSnapshot>()
        for (sample in snapshot.devices) {
            val key = sample.mac.ifBlank { "ip:${sample.ip}" }
            // 传空名称：组合显示名不能写回会话，否则会出现「昵称 · 型号 · 型号」
            val session = sessionManager.ensureSession(key, sample.ip, "")
            devices[key] = DeviceSnapshot(
                mac = key,
                ip = sample.ip,
                name = sample.name.ifBlank { session.name },
                model = sample.model,
                status = session.status,
                online = sample.online,
                upBps = sample.upBps,
                downBps = sample.downBps,
                totalUp = sample.totalUp,
                totalDown = sample.totalDown,
                upHistory = sample.upHistory,
                downHistory = sample.downHistory
            )
        }

        // 门户中已登记、但本轮未被系统列表/邻居表发现的设备仍保留为离线，避免「显示了又消失」
        for (session in sessionManager.all()) {
            if (devices.containsKey(session.mac)) continue
            val identity = displayIdentityFor(session)
            devices[session.mac] = DeviceSnapshot(
                mac = session.mac,
                ip = session.ip,
                name = identity.first,
                model = identity.second,
                status = session.status,
                online = session.ip.isNotBlank() && session.ip in onlineIps,
                upBps = 0,
                downBps = 0,
                totalUp = 0,
                totalDown = 0,
                upHistory = List(HISTORY_SIZE) { 0L },
                downHistory = List(HISTORY_SIZE) { 0L }
            )
        }

        if (running) reconcileFirewall()

        val upHistory = appendHistory(_uiState.value.upHistory, snapshot.totalUpBps)
        val downHistory = appendHistory(_uiState.value.downHistory, snapshot.totalDownBps)
        _uiState.update {
            it.copy(
                hotspot = detected,
                scanning = false,
                starting = starting,
                running = running,
                port = settings.portalPort,
                authMode = settings.authMode,
                hasCustomPassword = settings.hasCustomPassword,
                iptablesReady = fw != null,
                iptablesBinary = iptablesBinary,
                devices = devices.values.toList(),
                onlineCount = devices.values.count { device -> device.online },
                pendingCount = sessionManager.pendingCount(),
                totalUpBps = if (running) snapshot.totalUpBps else 0,
                totalDownBps = if (running) snapshot.totalDownBps else 0,
                totalUpBytes = if (running) snapshot.totalUpBytes else 0,
                totalDownBytes = if (running) snapshot.totalDownBytes else 0,
                upHistory = upHistory,
                downHistory = downHistory
            )
        }
    }

    /** 返回「显示名称 to 设备型号」：别名 > 访客昵称 > UA 型号，型号在界面单独展示。 */
    private fun displayIdentityFor(session: DeviceSession): Pair<String, String> {
        val alias = settings.deviceAlias(session.mac)?.takeIf { it.isNotBlank() }
        val real = userAgents[session.ip]?.takeIf { it.isNotBlank() }
        val fallback = "设备-" + session.mac.replace(":", "").takeLast(4).uppercase(Locale.US)
        val display = alias
            ?: session.name.takeIf { it.isNotBlank() }
            ?: real
            ?: fallback
        val model = real?.takeIf { it != display }.orEmpty()
        return display to model
    }

    /** root / iptables 尚未就绪时定期重试，避免用户后授权 root 后必须重启应用。 */
    private fun maybeRetryEnvironment() {
        if (firewall != null) return
        val now = System.currentTimeMillis()
        if (now - lastEnvAttemptAt < 15000) return
        runCatching { detectEnvironment() }.onFailure { log("重试环境检测失败：${it.message}") }
    }

    private fun detectEnvironment(forceLog: Boolean = false) {
        lastEnvAttemptAt = System.currentTimeMillis()
        _uiState.update { it.copy(scanning = true) }
        val root = RootShell.isRootAvailable(refresh = true)
        val binary = if (root) NetworkProbe.detectIptablesBinary() else null
        iptablesBinary = binary ?: ""
        val newFirewall = if (binary != null) FirewallGate(binary) else null
        if (!running) {
            firewall = newFirewall
            synchronized(appliedAllows) { appliedAllows.clear() }
        } else if (firewall == null) {
            firewall = newFirewall
        }

        val detection = NetworkProbe.detect(settings.overrideIface, settings.overrideGateway)
        val detected = detection.hotspot
        hotspot = detected
        iface = detected?.interfaceName ?: ""
        gateway = detected?.gatewayIp ?: ""

        val summary = "环境检测：root=${if (root) "已授权" else "未授权"}，iptables=${binary ?: "无"}，" +
            "热点=${detected?.let { "${it.interfaceName}(${it.gatewayIp})" } ?: "未检测到"}" +
            "（${detection.source}）" +
            if (detected == null && detection.candidates.isNotEmpty()) {
                "，候选：${detection.candidates.joinToString("、")}"
            } else ""
        if (forceLog || summary != lastEnvSummary) {
            lastEnvSummary = summary
            log(summary)
        }

        if (forceLog) {
            setMessage(
                when {
                    detected != null -> "检测完成：${detected.interfaceName} ${detected.gatewayIp}"
                    !root -> "未检测到热点；同时未获取 root 权限"
                    else -> "未检测到热点，请先在系统设置中开启个人热点"
                }
            )
        }

        _uiState.update {
            it.copy(
                rootGranted = root,
                rootMessage = if (root) "root 权限已获取" else "未获取 root 权限",
                hotspot = detected,
                scanning = false,
                starting = starting,
                iptablesReady = binary != null,
                iptablesBinary = binary ?: "",
                port = settings.portalPort,
                authMode = settings.authMode,
                hasCustomPassword = settings.hasCustomPassword,
                overrideIface = settings.overrideIface ?: "",
                overrideGateway = settings.overrideGateway ?: ""
            )
        }
    }

    private fun reinstallRules() {
        val fw = firewall ?: return
        val detected = hotspot ?: return
        if (!running) return
        runCatching { fw.uninstall() }
        runCatching { fw.install(detected.interfaceName, detected.gatewayIp, settings.portalPort) }
        synchronized(appliedAllows) { appliedAllows.clear() }
    }

    /** 将已放行会话同步到防火墙，处理 IP 变化与撤销。 */
    private fun reconcileFirewall() {
        val fw = firewall ?: return
        if (!running) return
        val approved = sessionManager.all().filter { it.status == SessionStatus.APPROVED }
        val approvedMacs = approved.map { it.mac }.toSet()

        for (session in approved) {
            val previousIp = synchronized(appliedAllows) { appliedAllows[session.mac] }
            if (previousIp != null && previousIp != session.ip) {
                runCatching { fw.revoke(previousIp) }
                synchronized(appliedAllows) { appliedAllows.remove(session.mac) }
            }
            if (synchronized(appliedAllows) { appliedAllows[session.mac] } != session.ip) {
                if (runCatching { fw.allow(session.ip) }.getOrDefault(false)) {
                    synchronized(appliedAllows) { appliedAllows[session.mac] = session.ip }
                }
            }
        }

        val stale = synchronized(appliedAllows) { appliedAllows.keys.filter { it !in approvedMacs } }
        for (mac in stale) {
            val ip = synchronized(appliedAllows) { appliedAllows.remove(mac) } ?: continue
            runCatching { fw.revoke(ip) }
        }

        val allIps = sessionManager.all().map { it.ip }
        if (allIps.isNotEmpty()) runCatching { fw.ensureCounterRules(allIps) }
    }

    private fun refreshNow() {
        scope.launch {
            runCatching { tick() }.onFailure { log("刷新失败：${it.message}") }
        }
    }

    private fun currentStatus(remoteIp: String): Pair<String, String> {
        val candidates = sessionManager.all().filter { it.ip == remoteIp }
        val session = candidates.firstOrNull { it.status == SessionStatus.APPROVED }
            ?: candidates.firstOrNull()
        if (session != null && session.status == SessionStatus.APPROVED) {
            return "APPROVED" to session.name
        }
        val key = session?.mac ?: keyForIp(remoteIp)
        if (sessionManager.isApproved(key)) return "APPROVED" to (session?.name ?: "")
        return when (session?.status) {
            SessionStatus.PENDING -> "PENDING" to session.name
            SessionStatus.REJECTED -> "REJECTED" to session.name
            else -> "NONE" to (session?.name ?: "")
        }
    }

    private fun keyForIp(ip: String): String {
        val mac = runCatching { monitor.resolveMac(ip) }.getOrNull()
        return if (mac.isNullOrBlank()) "ip:$ip" else mac.lowercase(Locale.US)
    }

    private fun outcomeJson(outcome: AuthOutcome): String = when (outcome) {
        is AuthOutcome.Ok -> JSONObject()
            .put("status", outcome.status.name)
            .put("message", outcome.message)
            .toString()

        is AuthOutcome.Err -> JSONObject()
            .put("status", "ERROR")
            .put("message", outcome.message)
            .toString()
    }

    private fun appendHistory(previous: List<Long>, value: Long): List<Long> {
        val list = if (previous.isEmpty()) {
            MutableList(HISTORY_SIZE - 1) { 0L }
        } else {
            previous.toMutableList()
        }
        list.add(value)
        while (list.size > HISTORY_SIZE) list.removeAt(0)
        return list
    }

    private fun setMessage(message: String) {
        _uiState.update { if (it.message == message) it else it.copy(message = message) }
    }

    private fun log(message: String) {
        val line = "${Formatters.time(System.currentTimeMillis())} $message"
        android.util.Log.i("YQPortal", message)
        val snapshot = synchronized(logLock) {
            logs.addLast(line)
            while (logs.size > LOG_LIMIT) logs.removeFirst()
            logs.toList()
        }
        _uiState.update { it.copy(logs = snapshot) }
    }
}
