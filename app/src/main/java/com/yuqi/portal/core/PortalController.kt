package com.yuqi.portal.core

import android.content.Context
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.firewall.FirewallGate
import com.yuqi.portal.monitor.ActivityEntry
import com.yuqi.portal.monitor.ClientMonitor
import com.yuqi.portal.monitor.DeviceActivityStore
import com.yuqi.portal.monitor.MonitorSnapshot
import com.yuqi.portal.monitor.RecentVisit
import com.yuqi.portal.server.PortalDnsServer
import com.yuqi.portal.server.PortalHandler
import com.yuqi.portal.server.PortalServer
import com.yuqi.portal.service.AlertNotifier
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.AuthOutcome
import com.yuqi.portal.session.DeviceSession
import com.yuqi.portal.session.SessionManager
import com.yuqi.portal.session.SessionStatus
import com.yuqi.portal.util.ClientProfile
import com.yuqi.portal.util.DeviceModelCatalog
import com.yuqi.portal.util.Formatters
import com.yuqi.portal.util.PcNameResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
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
        /** 本机地址缓存时间（1.3.4）：无需每轮采样都枚举网卡。 */
        private const val SELF_IP_TTL_MS = 10_000L
        private const val LOG_LIMIT = 240
        private const val HOTSPOT_GRACE_MS = 15_000L
        private const val RULE_CHECK_TICKS = 8
        private const val LOGIN_WINDOW_MS = 60_000L
        private const val LOGIN_MAX_ATTEMPTS = 8
        private const val PROBE_LOG_INTERVAL_MS = 15_000L
        private const val NAME_LIMIT = 20
        private const val BUSY_INTERVAL_MS = 2_000L
        private const val IDLE_INTERVAL_MS = 3_500L
        private const val BACKGROUND_BUSY_INTERVAL_MS = 4_000L
        private const val BACKGROUND_IDLE_INTERVAL_MS = 6_000L

        private val LANGUAGE_TAG = Regex("^[a-z]{2}(-[A-Z]{2})?$")
        private val GENERIC_MODELS = setOf(
            "K", "U", "W", "WV", "MOBILE", "TABLET", "LINUX", "ANDROID",
            "BUILD", "WV", "SAFARI", "CHROME", "VERSION"
        )

        /**
         * 从浏览器 UA 中提取真实设备名称。
         * Android 一般能拿到型号（如 `2410DPN6CC` / `OnePlus PLK110` / `PHK110`）；
         * 位号越靠后越可能是型号，含数字的片段优先级最高。
         * iOS 的 Safari UA 不含具体机型，只能识别到 iPhone / iPad 这一级。
         */
        fun parseDeviceModel(userAgent: String): String? {
            val ua = userAgent
            // iOS / iPadOS：UA 里没有「16 Pro」这类机型信息，只能到设备族
            if (Regex("\\biPhone\\b", RegexOption.IGNORE_CASE).containsMatchIn(ua)) return "iPhone"
            if (Regex("\\biPad\\b", RegexOption.IGNORE_CASE).containsMatchIn(ua)) return "iPad"
            if (Regex("\\biPod\\b", RegexOption.IGNORE_CASE).containsMatchIn(ua)) return "iPod"

            val android = Regex("\\(([^)]*Android[^)]*)\\)", RegexOption.IGNORE_CASE)
                .find(ua)?.groupValues?.get(1)
            if (android != null) {
                val cleaned = android.split(';')
                    .map { it.replace(Regex("\\s+Build/.*$"), "").trim() }
                    .filter { it.isNotEmpty() }
                val androidIdx = cleaned.indexOfFirst { it.startsWith("Android", ignoreCase = true) }
                val candidates = (if (androidIdx >= 0) cleaned.drop(androidIdx + 1) else cleaned)
                    .filter { token ->
                        !LANGUAGE_TAG.matches(token) &&
                            token.uppercase(Locale.US) !in GENERIC_MODELS &&
                            !token.startsWith("wv", ignoreCase = true) &&
                            token.any { it.isLetterOrDigit() }
                    }
                // 含数字的片段几乎一定是型号，其次才是中文型号名
                val best = candidates.maxByOrNull { token ->
                    var score = 0
                    if (token.any { it.isDigit() }) score += 10
                    if (token.any { it.code in 0x4E00..0x9FFF }) score += 6
                    if (token.length in 4..24) score += 3
                    score
                } ?: return null
                return best.take(32)
            }

            if (ua.contains("Windows NT", ignoreCase = true)) return "Windows PC"
            // iPadOS 13+ 的 Safari 会伪装成 Macintosh，带 Mobile 标记才判定为 iPad
            if (ua.contains("Macintosh", ignoreCase = true)) {
                return if (ua.contains("Mobile/", ignoreCase = true)) "iPad" else "Mac"
            }
            if (ua.contains("Linux", ignoreCase = true)) return "Linux PC"
            return null
        }
    }

    private val appContext = context.applicationContext
    private val settings = SettingsStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var selfIpsCache: List<String> = emptyList()
    private var selfIpsCacheAt = 0L

    private val _uiState = MutableStateFlow(
        UiState(
            lastExportRef = settings.lastExportRef,
            lastExportLabel = settings.lastExportLabel,
            sampleIntervalMs = settings.sampleIntervalMs
        )
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /**
     * 供根布局订阅的轻量事件流：提示条 / 新设备弹窗。
     * 根布局不再直接收集 [uiState]，每 2 秒的采样就不会带动底部导航与整个 Scaffold 重组。
     */
    val events: StateFlow<UiEvents> = _uiState
        .map { it.toEvents() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, _uiState.value.toEvents())

    /** 设置页专用切片：只随设置项变化而发射，与流量采样无关。 */
    val settingsView: StateFlow<SettingsView> = _uiState
        .map { it.toSettingsView() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, _uiState.value.toSettingsView())

    /** 底部导航的待处理角标：只在数量变化时发射。 */
    val pendingBadge: StateFlow<Int> = _uiState
        .map { it.pendingCount }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, 0)

    private val logLock = Any()
    private val logs = ArrayDeque<String>()
    private val appliedAllows = HashMap<String, String>()
    private val tickLock = Any()

    /** 门户请求的 UA → 设备型号（如「23127PN0CC」）或电脑描述（如「Windows 电脑 · Edge」）。 */
    private val userAgents = ConcurrentHashMap<String, String>()

    /** 电脑端浏览器上报的系统与浏览器描述。 */
    private val clientLabels = ConcurrentHashMap<String, String>()

    /** 原始 UA，用于门户页展示系统 / 浏览器明细。 */
    private val userAgentTexts = ConcurrentHashMap<String, String>()

    /** NetBIOS 查到的真实计算机名（如 DESKTOP-8K2M3Q），查不到就留空。 */
    private val pcNames = ConcurrentHashMap<String, String>()

    /** 已经发起过 NetBIOS 查询的 IP，避免每次门户请求都发 UDP。 */
    private val pcLookups = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var hotspotMissingSince = 0L

    @Volatile
    private var firewall: FirewallGate? = null

    @Volatile
    private var hotspot: HotspotInfo? = null

    @Volatile
    private var iface: String = ""

    @Volatile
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

    /** 界面是否处于前台：后台时降频轮询，减少 su 调用与电量消耗。 */
    @Volatile
    private var uiVisible = false

    private var loopJob: Job? = null
    private var portalServer: PortalServer? = null
    private var dnsServer: PortalDnsServer? = null

    /** 访客访问记录（1.3）：按设备聚合域名，设置里可整体关闭。 */
    private val activity = DeviceActivityStore(enabled = { settings.activityLog })

    @Volatile
    private var firewallInstalled = false

    @Volatile
    private var redirectMode = "none"

    private var ruleCheckTick = 0
    private var lastProbeLogAt = 0L

    private data class LoginAttempt(var count: Int, var windowAt: Long)

    private val loginAttempts = ConcurrentHashMap<String, LoginAttempt>()

    /** 已提示过的新设备，避免同一台设备每 2 秒弹一次。 */
    private val alertedPending = HashSet<String>()

    private val sessionManager = SessionManager(
        settings,
        onApproved = { mac, ip, _ ->
            scope.launch {
                val ok = runCatching { firewall?.allow(ip) == true }.getOrDefault(false)
                if (ok) {
                    synchronized(appliedAllows) { appliedAllows[mac] = ip }
                } else {
                    log("审批通过但防火墙放行失败：$ip")
                }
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

        override fun gatewayIp(): String = hotspot?.gatewayIp ?: gateway

        override fun portalPort(): Int = _uiState.value.port

        override fun configJson(remoteIp: String): String {
            val gw = hotspot?.gatewayIp ?: gateway
            val profile = ClientProfile.parse(userAgentTexts[remoteIp])
            return JSONObject()
                .put("mode", settings.authMode.name)
                .put("gateway", gw)
                .put("port", _uiState.value.port)
                .put("version", BuildConfig.VERSION_NAME)
                .put("ip", remoteIp)
                .put("dns", dnsServer?.isRunning == true)
                .put("model", userAgents[remoteIp]?.let { DeviceModelCatalog.display(it) }.orEmpty())
                .put("clientLabel", clientLabels[remoteIp].orEmpty())
                .put("os", profile.os)
                .put("browser", profile.browser)
                .put("category", profile.category)
                .put("isPc", profile.isPc)
                .put("pcName", pcNames[remoteIp].orEmpty())
                .toString()
        }

        override fun login(remoteIp: String, name: String, password: String): String {
            if (isLoginLocked(remoteIp)) {
                return outcomeJson(AuthOutcome.Err("尝试过于频繁，请 1 分钟后再试"))
            }
            // 设备重新发起认证，说明仍有访客在用；解除「已移除」的隐藏状态
            monitor.reveal(remoteIp)
            val key = keyForIp(remoteIp)
            val outcome = sessionManager.authenticate(
                remoteIp, key, name.trim().take(NAME_LIMIT).ifBlank { "访客" }, password
            )
            if (outcome is AuthOutcome.Err) noteLoginFailure(remoteIp) else loginAttempts.remove(remoteIp)
            // 认证成功后立刻放行，不能等下一轮 2 秒轮询：
            // 系统会在门户返回后马上复检网络，晚一步就会被判定成「无法连接该网络」。
            if (outcome is AuthOutcome.Ok) {
                val allowed = runCatching { firewall?.allow(remoteIp) == true }.getOrDefault(false)
                if (allowed) {
                    synchronized(appliedAllows) { appliedAllows[key] = remoteIp }
                } else {
                    log("认证成功但防火墙放行失败：$remoteIp（请检查 root 与 iptables）")
                }
            }
            return outcomeJson(outcome)
        }

        override fun requestAccess(remoteIp: String, name: String): String {
            val displayName = name.trim().take(NAME_LIMIT)
            if (displayName.length !in 1..NAME_LIMIT) {
                return outcomeJson(AuthOutcome.Err("请填写 1-$NAME_LIMIT 个字符的昵称"))
            }
            monitor.reveal(remoteIp)
            val key = keyForIp(remoteIp)
            val outcome = sessionManager.requestAccess(remoteIp, key, displayName)
            return outcomeJson(outcome)
        }

        override fun statusJson(remoteIp: String): String {
            val (status, name) = currentStatus(remoteIp)
            val session = sessionManager.all().firstOrNull { it.ip == remoteIp }
            val profile = ClientProfile.parse(userAgentTexts[remoteIp])
            return JSONObject()
                .put("status", status)
                .put("name", name)
                .put("ip", remoteIp)
                .put("mode", settings.authMode.name)
                .put("gateway", hotspot?.gatewayIp ?: gateway)
                .put("model", userAgents[remoteIp]?.let { DeviceModelCatalog.display(it) }.orEmpty())
                .put("clientLabel", clientLabels[remoteIp].orEmpty())
                .put("os", profile.os)
                .put("browser", profile.browser)
                .put("category", profile.category)
                .put("isPc", profile.isPc)
                .put("pcName", pcNames[remoteIp].orEmpty())
                .put("since", session?.firstSeen ?: 0L)
                .toString()
        }

        override fun isApproved(remoteIp: String): Boolean = currentStatus(remoteIp).first == "APPROVED"

        override fun onRequest(remoteIp: String, path: String) {
            // 门户请求本身即「设备在线」的最可靠证据，先登记再谈 ARP
            monitor.noteIp(remoteIp)
            val now = System.currentTimeMillis()
            if (path.startsWith("/api/") || path == "/portal" || path == "/portal/") {
                log("请求 $remoteIp $path")
            } else if (now - lastProbeLogAt > PROBE_LOG_INTERVAL_MS) {
                lastProbeLogAt = now
                log("门户探测 $remoteIp $path")
            }
        }

        override fun onUserAgent(remoteIp: String, userAgent: String) {
            userAgentTexts[remoteIp] = userAgent.take(512)
            val profile = ClientProfile.parse(userAgent)
            if (profile.isPc) {
                val pcName = pcNames[remoteIp]
                val model = if (pcName.isNullOrBlank()) profile.label else "$pcName · ${profile.os}"
                val previous = userAgents.put(remoteIp, model)
                clientLabels[remoteIp] = profile.label
                if (previous != model) {
                    log("识别电脑：$remoteIp → $model")
                }
                if (pcName.isNullOrBlank() && pcLookups.add(remoteIp)) {
                    scope.launch {
                        val found = PcNameResolver.lookup(remoteIp)
                        if (found.isNullOrBlank()) return@launch
                        pcNames[remoteIp] = found
                        userAgents[remoteIp] = "$found · ${profile.os}"
                        log("识别电脑名称：$remoteIp → $found")
                    }
                }
                return
            }
            val model = parseDeviceModel(userAgent) ?: return
            clientLabels[remoteIp] = profile.label
            val previous = userAgents.put(remoteIp, model)
            if (previous != model) {
                log("识别设备型号：$remoteIp → ${DeviceModelCatalog.display(model)}")
            }
        }
    }

    fun init() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        _uiState.update { it.copy(sampleIntervalMs = settings.sampleIntervalMs) }
        scope.launch {
            // 在 IO 线程加载 9000+ 条机型名称，避免主线程解析 JSON 造成启动卡顿
            runCatching { com.yuqi.portal.util.DeviceModelCatalog.init(appContext) }
            // 激活方式：root / Shizuku，由用户在设置页选择
            runCatching {
                ShizukuShell.init(appContext)
                // Shizuku 授权 / binder 变化后自动刷新，避免界面一直停在「未授权」
                ShizukuShell.onStateChanged = { onShellStateChanged() }
                Shell.switchTo(settings.activationMode)
                // 多核并行度：按已保存的配置先确定会话数量，再建立常驻会话
                Shell.setWorkerCount(settings.workerCount)
                Shell.warmUp()
            }
            runCatching { detectEnvironment() }.onFailure { log("环境检测失败：${it.message}") }
            runCatching { startLoop() }.onFailure { log("轮询启动失败：${it.message}") }
        }
    }

    fun refreshEnvironment() {
        scope.launch {
            runCatching {
                detectEnvironment(forceLog = true)
                if (running && firewall != null && hotspot != null) reinstallRules()
                invalidateSelfIps()
                tick()
                if (running) runSelfProbes()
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
        invalidateSelfIps()
        scope.launch {
            try {
                log("开始启动门户")
                // 初始化时已完成环境检测；只有状态缺失时才重新检测，避免每次启动都跑一遍 su/dumpsys
                if (hotspot == null || firewall == null) detectEnvironment()

                val port = settings.portalPort
                val detected = hotspot

                firewallInstalled = false
                redirectMode = "none"

                val server = PortalServer(appContext, portalHandler)
                if (!server.start(port)) {
                    log("HTTP 服务启动失败：端口 $port 可能被占用")
                    setMessage("HTTP 服务启动失败，端口 $port 可能被占用")
                    return@launch
                }
                portalServer = server

                // DNS 引导：未认证设备的 53 端口会被防火墙重定向到内置应答器，
                // 保证「连上热点但上游没网」时系统仍能完成门户探测。
                runCatching { dnsServer?.stop() }
                val dns = PortalDnsServer(
                    gatewayProvider = { hotspot?.gatewayIp ?: gateway },
                    onQuery = { ip, host ->
                        monitor.noteIp(ip)
                        activity.note(monitor.cachedMac(ip) ?: "ip:$ip", host)
                    },
                    isApproved = { ip -> sessionManager.approvedIps().contains(ip) },
                    upstreams = { upstreamDns() }
                )
                // 免认证模式不拦截、不改写 DNS：一旦劫持，访客所有域名都会被指到门户，等于把网络弄坏
                val dnsStarted = settings.authMode != AuthMode.OPEN && settings.dnsHijack && dns.start()
                dnsServer = dns
                if (settings.dnsHijack && !dnsStarted) {
                    log("内置 DNS 启动失败（端口 ${PortalDnsServer.DEFAULT_PORT} 被占用），自动弹窗可能受上游 DNS 影响")
                }

                running = true
                starting = false
                synchronized(appliedAllows) { appliedAllows.clear() }
                // 启动瞬间已在线的设备不当作「新接入」，避免一启动就刷一串提示
                synchronized(alertedPending) {
                    alertedPending.clear()
                    alertedPending.addAll(
                        sessionManager.all().filter { it.status == SessionStatus.PENDING }.map { it.mac }
                    )
                }
                _uiState.update {
                    it.copy(
                        running = true,
                        starting = false,
                        scanning = false,
                        port = port,
                        hotspot = detected,
                        portalListening = true,
                        dnsReady = dnsStarted,
                        dnsHijack = settings.dnsHijack,
                        statsSince = System.currentTimeMillis()
                    )
                }
                log("HTTP 门户已就绪：0.0.0.0:$port（DNS 引导：${if (dnsStarted) "已启用" else "未启用"}），正在后台应用拦截规则")

                // 门户已经可以访问，先让界面进入「运行中」；iptables 规则继续在后台应用。
                if (!running) {
                    log("启动已被用户取消，跳过拦截规则安装")
                    return@launch
                }

                val fw = firewall
                if (detected == null) {
                    setMessage("门户已启动，但未检测到热点，请开启个人热点")
                } else if (settings.authMode == AuthMode.OPEN) {
                    log("免认证模式：跳过准入规则安装，访客连上热点即可上网")
                    setMessage("免认证模式：不做拦截、不改写 DNS～只统计流量与设备")
                } else if (fw != null && Shell.canFirewall()) {
                    val dnsPort = if (dnsStarted) PortalDnsServer.DEFAULT_PORT else 0
                    val installed = runCatching {
                        fw.install(detected.interfaceName, detected.gatewayIp, port, dnsPort)
                    }.getOrDefault(false)
                    firewallInstalled = installed
                    redirectMode = fw.redirectMode()
                    if (!running) {
                        log("启动过程中被停止，清理已安装的拦截规则")
                        runCatching { fw.uninstall() }
                        firewallInstalled = false
                        redirectMode = "none"
                        return@launch
                    }
                    if (installed) {
                        log(
                            "准入规则已安装：${detected.interfaceName} ${detected.gatewayIp} -> $port，" +
                                "劫持=${fw.redirectMode()}，DNS=${if (fw.isDnsRedirected()) "已引导" else "未引导"}"
                        )
                        if (fw.redirectMode() == "none" && settings.authMode == AuthMode.APPROVAL) {
                            // 80 端口劫持没生效时，如果继续按审批名单拦截，访客既打不开门户也上不了网，
                            // 只能干等管理员发现。这种情况下宁可先不拦截，保证「连上就能用」。
                            runCatching { fw.uninstall() }
                            firewallInstalled = false
                            redirectMode = "none"
                            synchronized(appliedAllows) { appliedAllows.clear() }
                            log("80 端口劫持不可用，已跳过准入拦截（访客可直接上网，可手动打开门户）")
                            setMessage("80 端口劫持未生效，已跳过准入拦截，访客可直接上网；自动弹窗不可用")
                        } else if (fw.redirectMode() == "none") {
                            setMessage("80 端口劫持未生效，自动弹窗可能不可用，请让访客手动打开门户地址")
                        }
                    } else {
                        log("准入规则安装失败：请检查 root 授权与内核 iptables nat 支持")
                        setMessage("准入规则安装失败，自动弹窗与拦截不可用")
                    }
                } else {
                    val url = "http://${detected.gatewayIp}:$port/portal"
                    log("进入受限模式，门户地址 $url")
                    setMessage(
                        if (settings.activationMode == ActivationMode.SHIZUKU) {
                            "Shizuku 模式：门户已就绪 $url（shell 身份无法写 iptables，不做准入拦截）"
                        } else {
                            "受限模式：无 root/iptables，自动弹窗与拦截不可用，可手动访问 $url"
                        }
                    )
                }
            } catch (t: Throwable) {
                log("启动门户失败：${t.message}")
                setMessage("启动门户失败：${t.message ?: "未知错误"}")
                running = false
                runCatching { portalServer?.stop() }
                portalServer = null
                runCatching { dnsServer?.stop() }
                dnsServer = null
                firewallInstalled = false
                _uiState.update { it.copy(running = false, portalListening = false, dnsReady = false) }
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
        invalidateSelfIps()
        scope.launch {
            runCatching {
                running = false
                runCatching { portalServer?.stop() }
                portalServer = null
                runCatching { dnsServer?.stop() }
                dnsServer = null
                log("正在停止门户")
                runCatching { firewall?.uninstall() }
                firewallInstalled = false
                redirectMode = "none"
                synchronized(appliedAllows) { appliedAllows.clear() }
                synchronized(alertedPending) { alertedPending.clear() }
                _uiState.update { it.copy(newDevice = null) }
                runCatching { AlertNotifier.cancel(appContext) }
                monitor.reset()
                _uiState.update {
                    it.copy(
                        running = false,
                        starting = false,
                        portalListening = false,
                        dnsReady = false,
                        firewallInstalled = false,
                        redirectMode = "none",
                        devices = emptyList(),
                        onlineCount = 0,
                        pendingCount = sessionManager.pendingCount(),
                        totalUpBps = 0,
                        totalDownBps = 0,
                        totalUpBytes = 0,
                        totalDownBytes = 0,
                        upHistory = it.upHistory.map { 0L },
                        downHistory = it.downHistory.map { 0L }
                    )
                }
                log("门户已停止")
            }.onFailure {
                log("停止门户异常：${it.message}")
                _uiState.update { it.copy(running = false, starting = false, portalListening = false) }
            }
        }
    }

    fun approve(mac: String) {
        if (sessionManager.approve(mac)) {
            log("管理员已放行 $mac")
            clearAlertFor(mac)
            refreshNow()
        } else {
            setMessage("未找到该设备会话")
        }
    }

    fun reject(mac: String) {
        if (sessionManager.reject(mac)) {
            log("管理员已拒绝 $mac")
            clearAlertFor(mac)
            refreshNow()
        } else {
            setMessage("未找到该设备会话")
        }
    }

    private fun clearAlertFor(mac: String) {
        synchronized(alertedPending) { alertedPending.remove(mac) }
        if (_uiState.value.newDevice?.mac == mac) {
            _uiState.update { it.copy(newDevice = null) }
            runCatching { AlertNotifier.cancel(appContext) }
        }
    }

    fun disconnect(mac: String) {
        sessionManager.disconnect(mac)
        log("已断开 $mac")
        refreshNow()
    }

    /**
     * 彻底移除设备：删除会话与授权记录、撤销防火墙放行，并在设备断线前保持隐藏。
     * 这样「删除」不会在下一轮轮询时又被 ARP / 共享列表重新加回来。
     */
    fun removeDevice(mac: String, quiet: Boolean = false) {
        if (mac.isBlank()) return
        val snapshot = _uiState.value.devices.firstOrNull { it.mac == mac }
        val ip = sessionManager.remove(mac)
            ?: snapshot?.ip?.takeIf { it.isNotBlank() }
            ?: mac.removePrefix("ip:").takeIf { it != mac }
            ?: ""
        settings.setDeviceAlias(mac, null)
        settings.removeApproved(mac)
        if (ip.isNotBlank()) {
            monitor.hide(mac, ip)
            scope.launch { runCatching { firewall?.revoke(ip) } }
        }
        synchronized(appliedAllows) { appliedAllows.remove(mac) }
        if (!quiet) {
            log("已移除设备 $mac${if (ip.isNotBlank()) "（$ip）" else ""}；设备重新认证后会再次出现")
            refreshNow()
        }
    }

    /** 清理当前所有离线设备，减少列表噪音。 */
    fun clearOfflineDevices() {
        val offline = _uiState.value.devices.filter { !it.online }
        if (offline.isEmpty()) {
            setMessage("当前没有离线设备需要清理")
            return
        }
        offline.forEach { removeDevice(it.mac, quiet = true) }
        log("已清理 ${offline.size} 台离线设备")
        refreshNow()
    }

    /** 开启 / 关闭 DNS 引导（未认证设备的 DNS 重定向到内置应答器）。 */
    fun setDnsHijack(enabled: Boolean) {
        settings.dnsHijack = enabled
        _uiState.update { it.copy(dnsHijack = enabled) }
        log("DNS 引导${if (enabled) "已开启" else "已关闭"}")
        scope.launch {
            if (enabled) {
                if (dnsServer?.isRunning != true) {
                    val dns = PortalDnsServer(
                    gatewayProvider = { hotspot?.gatewayIp ?: gateway },
                    onQuery = { ip, host ->
                        monitor.noteIp(ip)
                        activity.note(monitor.cachedMac(ip) ?: "ip:$ip", host)
                    },
                    isApproved = { ip -> sessionManager.approvedIps().contains(ip) },
                    upstreams = { upstreamDns() }
                )
                    val started = running && dns.start()
                    dnsServer = dns
                    _uiState.update { it.copy(dnsReady = started) }
                }
            } else {
                runCatching { dnsServer?.stop() }
                dnsServer = null
                _uiState.update { it.copy(dnsReady = false) }
            }
            if (running) {
                reinstallRules()
                refreshNow()
            }
        }
    }

    // ---------------- 激活方式（Root / Shizuku） ----------------

    /** 切换激活方式：root 可改 iptables；Shizuku 只能读系统信息。 */
    fun setActivationMode(mode: ActivationMode) {
        if (settings.activationMode == mode) {
            refreshShellStatus()
            setMessage("当前已是 ${mode.label} 方式")
            return
        }
        log("激活方式切换为 ${mode.label}")
        settings.activationMode = mode
        Shell.switchTo(mode)
        if (mode == ActivationMode.SHIZUKU) ShizukuShell.init(appContext)
        scope.launch {
            // 从 root 切到 Shizuku 时先把已安装的拦截规则撤掉，否则无人能改回来
            if (mode == ActivationMode.SHIZUKU) {
                runCatching { firewall?.uninstall() }
                firewall = null
                firewallInstalled = false
                redirectMode = "none"
                synchronized(appliedAllows) { appliedAllows.clear() }
            }
            Shell.warmUp()
            detectEnvironment(forceLog = true)
            refreshShellState()
            if (running && Shell.canFirewall()) reinstallRules()
            setMessage(
                when {
                    !Shell.isReady() -> "已切换到 ${mode.label}，请先完成授权"
                    mode == ActivationMode.SHIZUKU -> "Shizuku 已就绪：可查看设备与门户，iptables 拦截不可用"
                    else -> "Root 已就绪，拦截规则可正常使用"
                }
            )
        }
    }

    /** 申请 Shizuku 授权（Shizuku 自己的确认框，只需一次）；授权成功后自动接管状态。 */
    fun requestShizukuPermission() {
        val ok = ShizukuShell.requestPermission()
        if (!ok) {
            log("申请 Shizuku 授权失败：${ShizukuShell.lastError()}")
            setMessage(ShizukuShell.lastError())
            refreshShellState()
            return
        }
        log("已向 Shizuku 申请授权")
        setMessage("已在 Shizuku 中弹出授权请求，请点「允许」")
        scope.launch {
            // Shizuku 的授权回调可能晚于用户点击，这里主动等一会儿再刷新，避免界面停在未授权
            val granted = ShizukuShell.awaitAuthorization(12_000)
            if (granted) {
                Shell.refresh()
                detectEnvironment(forceLog = true)
                refreshShellState()
                setMessage("Shizuku 已授权，shell 身份可用")
                log("Shizuku 授权成功")
            } else {
                refreshShellState()
                setMessage("仍未获取 Shizuku 授权：${ShizukuShell.statusText()}")
            }
        }
    }

    /** 授权后重新连接 shell 身份。 */
    /** 多核并行度：1 = 关闭（单核）。只改变我们自己的并发采集能力，不影响热点带宽。 */
    fun setMultiCore(count: Int) {
        val target = count.coerceIn(1, RootShell.MAX_WORKERS)
        if (settings.workerCount == target) {
            refreshShellStatus()
            return
        }
        settings.workerCount = target
        Shell.setWorkerCount(target)
        _uiState.update { it.copy(workerCount = target) }
        val label = if (target <= 1) "单核" else "${target} 核"
        log("多核并行度调整为 $label")
        scope.launch {
            if (Shell.mode == ActivationMode.ROOT) {
                runCatching { Shell.warmUp() }
            }
            refreshShellState()
        }
        setMessage(
            when {
                target <= 1 -> "多核已关闭，恢复单核运行"
                Shell.mode != ActivationMode.ROOT -> "已设为 ${target} 核：切到 Root 方式后生效"
                else -> "已开启 ${target} 核并行，正在建立常驻会话"
            }
        )
    }

    fun refreshShellStatus() {
        scope.launch {
            // root 与 Shizuku 的缓存都重置，切回 root 后也能重新探测 su
            runCatching { Shell.refresh() }
            val ok = runCatching { Shell.isReady() }.getOrDefault(false)
            detectEnvironment(forceLog = true)
            refreshShellState()
            log("激活状态：${activationSummary()}，shell=${if (ok) "已连接" else "未连接"}")
            setMessage(if (ok) "${settings.activationMode.label} 已就绪" else Shell.statusText())
        }
    }

    /** Shizuku binder / 授权状态变化时的回调（可能来自 binder 线程）。 */
    private fun onShellStateChanged() {
        scope.launch {
            runCatching {
                refreshShellState()
                if (Shell.isReady()) {
                    detectEnvironment()
                    if (running && Shell.canFirewall()) reinstallRules()
                    refreshNow()
                }
            }
        }
    }

    private fun refreshShellState() {
        val mode = settings.activationMode
        val ready = runCatching { Shell.isReady() }.getOrDefault(false)
        if (ready) reconcileWorkerCount()
        val shizukuInstalled = runCatching { ShizukuShell.isInstalled() }.getOrDefault(false)
        val shizukuAuthorized = runCatching { ShizukuShell.isAuthorized() }.getOrDefault(false)
        _uiState.update {
            it.copy(
                activationMode = mode,
                rootGranted = Shell.canFirewall(),
                rootMessage = if (Shell.canFirewall()) "root 权限已获取" else Shell.statusText(),
                shellReady = ready,
                shellStatus = Shell.statusText(),
                workerCount = settings.workerCount,
                workersLive = Shell.workerCount(),
                shizukuInstalled = shizukuInstalled,
                shizukuAuthorized = shizukuAuthorized,
            )
        }
    }

    /**
     * 部分 ROM 会限制同一应用同时开多个 su 会话（第 3、4 个直接失败）。
     * 这里按实际建立成功的会话数自动下调，避免命令一直走「一次性 su」兜底而变慢。
     */
    private fun reconcileWorkerCount() {
        if (Shell.mode != ActivationMode.ROOT) return
        val target = settings.workerCount
        if (target <= 1) return
        val live = RootShell.liveWorkerCount()
        if (live >= target) return
        val fallback = live.coerceAtLeast(1)
        settings.workerCount = fallback
        Shell.setWorkerCount(fallback)
        _uiState.update { it.copy(workerCount = fallback, workersLive = live) }
        log("当前 ROM 只允许 $live 个 su 会话，多核已自动调整为 ${if (fallback <= 1) "单核" else "$fallback 核"}")
    }

    private fun activationSummary(): String = when (settings.activationMode) {
        ActivationMode.ROOT -> if (Shell.canFirewall()) "Root 已授权" else "Root 未授权"
        ActivationMode.SHIZUKU -> ShizukuShell.statusText()
    }

    fun dismissNewDevice() {
        _uiState.update { it.copy(newDevice = null) }
        runCatching { AlertNotifier.cancel(appContext) }
    }

    /** 设备详情用：该设备访问过的域名（按最近访问排序）。 */
    fun activityFor(device: DeviceSnapshot): List<ActivityEntry> {
        if (!settings.activityLog) return emptyList()
        val keys = buildList {
            if (device.mac.isNotBlank()) add(device.mac)
            if (device.ip.isNotBlank()) add("ip:${device.ip}")
        }
        return activity.forDevice(keys)
    }

    fun setActivityLog(enabled: Boolean) {
        settings.activityLog = enabled
        _uiState.update { it.copy(activityLog = enabled, activityTotal = activity.totalVisits) }
        log(if (enabled) "已开启访客访问记录" else "已关闭访客访问记录（停止记录新域名）")
        if (enabled) runSelfProbes()
    }

    fun clearActivity() {
        activity.clear()
        _uiState.update { it.copy(activityTotal = 0, recentVisits = emptyList(), activityVersion = System.currentTimeMillis()) }
        log("已清空访客访问记录")
        setMessage("访问记录已清空")
    }

    /** 实时刷新间隔：1s / 2s / 3s / 5s，立即作用于下一次采样。 */
    fun setSampleInterval(ms: Int) {
        settings.sampleIntervalMs = ms
        val applied = settings.sampleIntervalMs
        _uiState.update { it.copy(sampleIntervalMs = applied) }
        log("实时刷新间隔：${applied / 1000} 秒")
    }

    private fun upstreamDns(): List<String> {
        val out = ArrayList<String>(4)
        runCatching {
            val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java)
            val props = cm?.getLinkProperties(cm.activeNetwork)
            props?.dnsServers?.forEach { addr ->
                val host = addr.hostAddress
                if (!host.isNullOrBlank() && !host.startsWith("fe80")) out += host
            }
        }
        // 系统 DNS 拿不到时用公共 DNS 兜底：仅在转发路径使用，不会改写客户端配置
        for (server in listOf("223.5.5.5", "119.29.29.29")) {
            if (server !in out) out += server
        }
        return out
    }

    /**
     * 真实往返自检（1.3）：不只看「服务对象还在不在」，而是真的发一次 HTTP 和一次 DNS，
     * 用毫秒数证明门户与内置 DNS 在链路上确实可达。
     */
    fun runSelfProbes() {
        scope.launch {
            if (!running) {
                _uiState.update {
                    it.copy(portalProbeOk = false, portalProbeMs = 0, dnsProbeOk = false, dnsProbeMs = 0)
                }
                return@launch
            }
            val httpMs = probePortalHttp(settings.portalPort)
            val dnsMs = probeDnsAnswer()
            _uiState.update {
                it.copy(
                    portalProbeOk = httpMs >= 0,
                    portalProbeMs = httpMs.coerceAtLeast(0),
                    dnsProbeOk = dnsMs >= 0,
                    dnsProbeMs = dnsMs.coerceAtLeast(0)
                )
            }
            log(
                "自检探测：门户 HTTP ${if (httpMs >= 0) "响应 ${httpMs}ms" else "无响应"}，" +
                    "内置 DNS ${if (dnsMs >= 0) "应答 ${dnsMs}ms" else "无应答"}"
            )
        }
    }

    private fun probePortalHttp(port: Int): Int = runCatching {
        val started = System.currentTimeMillis()
        val conn = (java.net.URL("http://127.0.0.1:$port/portal").openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 1200
            readTimeout = 1500
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            val elapsed = (System.currentTimeMillis() - started).toInt()
            // 200 / 30x / 401（需要登录）都说明门户本身在正常应答
            if (code in 200..399 || code == 401) elapsed else -1
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrDefault(-1)

    private fun probeDnsAnswer(): Int = runCatching {
        val started = System.currentTimeMillis()
        val query = buildDnsQuery("probe.yuqi.local")
        java.net.DatagramSocket().use { socket ->
            socket.soTimeout = 900
            socket.send(
                java.net.DatagramPacket(
                    query, query.size,
                    java.net.InetSocketAddress("127.0.0.1", PortalDnsServer.DEFAULT_PORT)
                )
            )
            val buffer = ByteArray(512)
            val reply = java.net.DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            val answerCount = ((reply.data[6].toInt() and 0xFF) shl 8) or (reply.data[7].toInt() and 0xFF)
            val rcode = reply.data[3].toInt() and 0x0F
            if (rcode == 0 && answerCount > 0) (System.currentTimeMillis() - started).toInt() else -1
        }
    }.getOrDefault(-1)

    /** 构造一个最小的 A 查询报文（QTYPE=1、QCLASS=1）。 */
    private fun buildDnsQuery(host: String): ByteArray {
        val labels = host.split('.').filter { it.isNotBlank() }
        val nameLen = labels.sumOf { it.length + 1 } + 1
        val out = ByteArray(12 + nameLen + 4)
        out[0] = 0x12; out[1] = 0x34
        out[2] = 0x01 // RD
        out[4] = 0x00; out[5] = 0x01 // QDCOUNT=1
        var offset = 12
        for (label in labels) {
            out[offset++] = label.length.toByte()
            label.toByteArray(Charsets.US_ASCII).copyInto(out, offset)
            offset += label.length
        }
        out[offset++] = 0
        out[offset++] = 0x00; out[offset++] = 0x01 // QTYPE=A
        out[offset++] = 0x00; out[offset] = 0x01 // QCLASS=IN
        return out
    }

    /** 一键诊断：把门户、热点、劫持规则与 DNS 的实际状态写进日志。 */    fun diagnose() {
        scope.launch {
            runCatching {
                val detection = NetworkProbe.detect(settings.overrideIface, settings.overrideGateway)
                detectEnvironment()
                val fw = firewall
                val installed = runCatching { fw?.isInstalled() == true }.getOrDefault(false)
                val redirect = fw?.redirectMode() ?: "none"
                val server = portalServer?.isRunning == true
                val dns = dnsServer?.isRunning == true
                val dnsRule = fw?.isDnsRedirected() == true
                val hotspotText = detection.hotspot?.let {
                    "${it.interfaceName} ${it.gatewayIp}/${it.prefixLength}"
                } ?: "未检测到"
                log(
                    "诊断：激活=${activationSummary()}，" +
                        "热点=$hotspotText（${detection.source}），" +
                        "门户=${if (server) "运行中" else "未运行"}，80劫持=$redirect，" +
                        "准入规则=${if (installed) "已安装" else "未安装"}，" +
                        "DNS应答=${if (dns) "运行中（已应答 ${dnsServer?.queries ?: 0} 次）" else "未运行"}，" +
                        "DNS规则=${if (dnsRule) "已引导" else "未引导"}"
                )
                val hint = when {
                    detection.hotspot == null -> "请先在系统设置中开启个人热点"
                    !Shell.isReady() -> "当前激活方式不可用（${activationSummary()}），请到设置页重新授权"
                    !Shell.canFirewall() -> "Shizuku 是 shell 身份，无法改写 iptables：门户可打开、设备可见，但不会拦截未认证设备"
                    redirect == "none" -> "80 端口劫持未生效，请检查 root / iptables nat 支持"
                    !server -> "门户 HTTP 服务未运行，请重新启动门户"
                    !dns -> "DNS 引导未启用，弱网环境可能不弹认证页"
                    else -> "各环节已就绪；若仍不弹窗，请让访客手动打开门户地址或切换私有 DNS"
                }
                setMessage("诊断完成：$hint")
            }.onFailure { setMessage("诊断失败：${it.message ?: "未知错误"}") }
        }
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
        if (settings.authMode == mode) return
        settings.authMode = mode
        _uiState.update { it.copy(authMode = mode) }
        log(
            "认证模式切换为" + when (mode) {
                AuthMode.PASSWORD -> "共享密码"
                AuthMode.APPROVAL -> "管理员审批"
                AuthMode.OPEN -> "免认证（不拦截，仅统计）"
            }
        )
        // 模式决定「装不装拦截规则、要不要改写 DNS」，运行中切换就按新模式重启一次门户
        if (running) {
            setMessage("认证模式已切换，正在按新模式重启门户…")
            stopPortal()
            scope.launch {
                delay(600)
                startPortal()
            }
        }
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

    /** 维护：重建 iptables 准入规则（规则被 ROM 清掉或劫持失效时用）。 */
    fun rebuildFirewall() {
        scope.launch {
            val fw = firewall
            if (!running || fw == null || hotspot == null) {
                setMessage(
                    if (settings.activationMode == ActivationMode.SHIZUKU) {
                        "Shizuku 模式不修改 iptables，无需重建规则"
                    } else {
                        "门户未运行或缺少 root，无法重建规则"
                    }
                )
                log("重建规则被跳过：门户未运行 / 无 root / 未检测到热点 / 当前为 Shizuku 模式")
                return@launch
            }
            runCatching {
                reinstallRules()
                refreshNow()
                if (firewallInstalled) {
                    setMessage("准入规则已重建（劫持：$redirectMode）")
                    log("准入规则重建完成，劫持方式=$redirectMode")
                } else {
                    setMessage("准入规则重建失败，请查看运行日志")
                    log("准入规则重建失败：请检查 root 与 iptables nat 支持")
                }
            }.onFailure {
                log("重建规则异常：${it.message}")
                setMessage("重建规则异常：${it.message ?: "未知错误"}")
            }
        }
    }

    /** 维护：重置流量统计与设备缓存，不清除授权记录。 */
    fun resetTrafficStats() {
        monitor.reset()
        _uiState.update {
            it.copy(
                devices = emptyList(),
                onlineCount = 0,
                totalUpBps = 0,
                totalDownBps = 0,
                totalUpBytes = 0,
                totalDownBytes = 0,
                upHistory = List(HISTORY_SIZE) { 0L },
                downHistory = List(HISTORY_SIZE) { 0L },
                statsSince = System.currentTimeMillis()
            )
        }
        log("已重置流量统计与设备缓存（授权记录保留）")
        setMessage("流量统计已重置")
        refreshNow()
    }

    fun clearLogs() {
        synchronized(logLock) { logs.clear() }
        _uiState.update { it.copy(logs = emptyList()) }
    }

    /** 1.3.3：导出成功后记住文件引用，导出页可再次预览。 */
    fun rememberExport(ref: String?, label: String? = null) {
        settings.lastExportRef = ref
        settings.lastExportLabel = label
        _uiState.update { it.copy(lastExportRef = ref, lastExportLabel = label) }
    }

    /** 1.3.3：清除本次统计（流量 + 访问记录），保留授权与设置，便于下一轮重新导出。 */
    fun clearReportData() {
        activity.clear()
        // DNS 的查询数与不同域名数也要归零，否则「0 条记录 / N 个域名」会自相矛盾
        dnsServer?.resetStats()
        resetTrafficStats()
        _uiState.update {
            it.copy(
                activityTotal = 0,
                recentVisits = emptyList(),
                dnsHosts = 0,
                dnsQueries = 0L,
                activityVersion = System.currentTimeMillis()
            )
        }
        setMessage("已清除本次数据")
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
        runCatching { dnsServer?.stop() }
        dnsServer = null
        firewallInstalled = false
        _uiState.update { it.copy(running = false, portalListening = false, dnsReady = false) }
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
                // 空闲（门户未运行且无在线设备）时降频；界面退到后台时进一步降频，
                // 避免应用在后台仍按 2 秒一次拉起 su 读 dumpsys。
                // 1.4：前台空转也不再按用户的 1~2 秒跑，最慢 3.5 秒一次——没东西可看时没必要抢 su。
                val busy = running || _uiState.value.onlineCount > 0
                val requested = settings.sampleIntervalMs.toLong()
                val interval = when {
                    uiVisible -> if (busy) requested else maxOf(requested, IDLE_INTERVAL_MS)
                    busy -> BACKGROUND_BUSY_INTERVAL_MS
                    else -> BACKGROUND_IDLE_INTERVAL_MS
                }
                delay(interval)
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
                    detectionSource = detection.source,
                    detectionCandidates = detection.candidates,
                    devices = emptyList(),
                    onlineCount = 0,
                    pendingCount = sessionManager.pendingCount(),
                    totalUpBps = 0,
                    totalDownBps = 0,
                    totalUpBytes = 0,
                    totalDownBytes = 0,
                    upHistory = it.upHistory.map { 0L },
                    downHistory = it.downHistory.map { 0L }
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
        iface = detected.interfaceName
        maybeRetryEnvironment()

        // 规则 / 门户服务每 16 秒自检一次，避免每 2 秒调用 iptables 造成 su 争用
        ruleCheckTick++
        if (ruleCheckTick >= RULE_CHECK_TICKS) {
            ruleCheckTick = 0
            if (running && fw != null) {
                val alive = runCatching { fw.isInstalled() }.getOrDefault(false)
                firewallInstalled = alive
                if (!alive) {
                    log("准入规则丢失，重新安装")
                    reinstallRules()
                }
            }
            if (running && portalServer?.isRunning != true) {
                log("HTTP 门户服务异常停止，正在重新启动")
                val restart = PortalServer(appContext, portalHandler)
                if (restart.start(settings.portalPort)) {
                    portalServer = restart
                    log("HTTP 门户已恢复：0.0.0.0:${settings.portalPort}")
                }
            }
        }

        // 即使门户未启动也展示热点内的设备，只是不读取防火墙计数
        val snapshot: MonitorSnapshot = monitor.sample(detected, if (running) fw else null)
        val onlineIps = snapshot.devices.filter { it.online }.map { it.ip }.toSet()

        val devices = LinkedHashMap<String, DeviceSnapshot>()
        // 免认证模式：不做拦截，但会话状态要标成已放行，界面才不会一直显示「待审批」
        if (settings.authMode == AuthMode.OPEN) {
            for (sample in snapshot.devices) {
                sessionManager.markOpen(sample.mac.ifBlank { "ip:${sample.ip}" }, sample.ip, sample.name)
            }
        }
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
                downHistory = sample.downHistory,
                firstSeen = sample.firstSeen,
                onlineSince = sample.onlineSince,
                lastSeen = sample.lastSeen
            )
        }

        // 门户中已登记、但本轮未被系统列表/邻居表发现的设备仍保留为离线，避免「显示了又消失」
        for (session in sessionManager.all()) {
            if (devices.containsKey(session.mac)) continue
            val identity = displayIdentityFor(session)
            val online = session.ip.isNotBlank() && session.ip in onlineIps
            devices[session.mac] = DeviceSnapshot(
                mac = session.mac,
                ip = session.ip,
                name = identity.first,
                model = identity.second,
                status = session.status,
                online = online,
                upBps = 0,
                downBps = 0,
                totalUp = 0,
                totalDown = 0,
                upHistory = List(HISTORY_SIZE) { 0L },
                downHistory = List(HISTORY_SIZE) { 0L },
                firstSeen = session.firstSeen,
                onlineSince = if (online) session.firstSeen else 0L,
                lastSeen = session.lastSeen
            )
        }

        if (running) reconcileFirewall()

        // 管理员审批模式：新设备接入时提醒（应用内弹窗 + 通知）
        maybeAlertNewDevices(devices)

        val upHistory = appendHistory(_uiState.value.upHistory, snapshot.totalUpBps)
        val downHistory = appendHistory(_uiState.value.downHistory, snapshot.totalDownBps)
        _uiState.update { current ->
            val next = current.copy(
                hotspot = detected,
                scanning = false,
                starting = starting,
                running = running,
                port = settings.portalPort,
                authMode = settings.authMode,
                hasCustomPassword = settings.hasCustomPassword,
                iptablesReady = fw != null,
                iptablesBinary = iptablesBinary,
                detectionSource = detection.source,
                detectionCandidates = detection.candidates,
                dnsHijack = settings.dnsHijack,
                portalListening = running && portalServer?.isRunning == true,
                firewallInstalled = firewallInstalled,
                redirectMode = redirectMode,
                dnsReady = dnsServer?.isRunning == true,
                dnsQueries = dnsServer?.queries ?: 0,
                dnsHosts = dnsServer?.uniqueHosts ?: 0,
                activityLog = settings.activityLog,
                activityTotal = activity.totalVisits,
                recentVisits = activity.recent(8),
                activityVersion = activity.totalVisits.toLong(),
                selfIps = selfIps(),
                lastSampleAt = now,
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
            // 1.4：内容与上一轮一致就保持原状态对象，界面不会被每 2 秒的状态写入叫醒
            if (next.sameContentAs(current)) current else next
        }
    }

    /**
     * 管理员审批模式：检测到新的待审批设备时提醒一次（应用内弹窗 + 通知）。
     * 设备被放行 / 拒绝后重新计数，避免同一台设备反复打扰。
     */
    private fun maybeAlertNewDevices(devices: Map<String, DeviceSnapshot>) {
        val pending = devices.values.filter {
            it.status == SessionStatus.PENDING && it.online && it.ip.isNotBlank()
        }
        val keys = pending.map { it.mac }.toSet()
        synchronized(alertedPending) {
            alertedPending.retainAll(keys)
        }
        if (!running || settings.authMode != AuthMode.APPROVAL) return
        val gatewayIp = hotspot?.gatewayIp ?: gateway
        for (device in pending) {
            if (device.ip == gatewayIp) continue
            val first = synchronized(alertedPending) { alertedPending.add(device.mac) }
            if (!first) continue
            val alert = NewDeviceAlert(
                mac = device.mac,
                ip = device.ip,
                name = device.name.ifBlank { "新设备" },
                model = device.model,
                needsApproval = true
            )
            _uiState.update { it.copy(newDevice = alert, pendingCount = sessionManager.pendingCount()) }
            log("新设备申请上网：${alert.summary}（${alert.ip}）")
            runCatching { AlertNotifier.notify(appContext, alert) }
        }
    }

    /** 返回「显示名称 to 设备型号」：别名 > 访客昵称 > UA 型号，型号在界面单独展示。 */
    private fun displayIdentityFor(session: DeviceSession): Pair<String, String> {
        val alias = settings.deviceAlias(session.mac)?.takeIf { it.isNotBlank() }
        val real = userAgents[session.ip]
            ?.let { com.yuqi.portal.util.DeviceModelCatalog.display(it) }
            ?.takeIf { it.isNotBlank() }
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
        val shellReady = runCatching { Shell.isReady() }.getOrDefault(false)
        val firewallCapable = runCatching { Shell.canFirewall() }.getOrDefault(false)
        val binary = if (firewallCapable) NetworkProbe.detectIptablesBinary() else null
        iptablesBinary = binary ?: ""
        val newFirewall = if (binary != null && firewallCapable) FirewallGate(binary) else null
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

        val summary = "环境检测：激活=${activationSummary()}，iptables=${binary ?: "无"}，" +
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
                    detected != null && firewallCapable -> "检测完成：${detected.interfaceName} ${detected.gatewayIp}"
                    detected != null -> "检测完成：${detected.interfaceName} ${detected.gatewayIp}（当前方式无法拦截未认证设备）"
                    !shellReady -> "未检测到热点；${Shell.statusText()}"
                    else -> "未检测到热点，请先在系统设置中开启个人热点"
                }
            )
        }

        _uiState.update {
            it.copy(
                activationMode = settings.activationMode,
                rootGranted = firewallCapable,
                rootMessage = if (firewallCapable) "root 权限已获取" else Shell.statusText(),
                shellReady = shellReady,
                shellStatus = Shell.statusText(),
                shizukuInstalled = runCatching { ShizukuShell.isInstalled() }.getOrDefault(false),
                shizukuAuthorized = runCatching { ShizukuShell.isAuthorized() }.getOrDefault(false),
                hotspot = detected,
                scanning = false,
                starting = starting,
                iptablesReady = binary != null,
                iptablesBinary = binary ?: "",
                detectionSource = detection.source,
                detectionCandidates = detection.candidates,
                dnsHijack = settings.dnsHijack,
                portalListening = portalServer?.isRunning == true,
                dnsReady = dnsServer?.isRunning == true,
                dnsQueries = dnsServer?.queries ?: 0,
                firewallInstalled = firewallInstalled,
                redirectMode = redirectMode,
                port = settings.portalPort,
                authMode = settings.authMode,
                hasCustomPassword = settings.hasCustomPassword,
                workerCount = settings.workerCount,
                workersLive = Shell.workerCount(),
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
        firewallInstalled = false
        val dnsPort = if (settings.dnsHijack && dnsServer?.isRunning == true) PortalDnsServer.DEFAULT_PORT else 0
        firewallInstalled = runCatching {
            fw.install(detected.interfaceName, detected.gatewayIp, settings.portalPort, dnsPort)
        }.getOrDefault(false)
        redirectMode = fw.redirectMode()
        synchronized(appliedAllows) { appliedAllows.clear() }
        log(
            "准入规则已重建：80劫持=$redirectMode，DNS=${if (fw.isDnsRedirected()) "已引导" else "未引导"}"
        )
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
        // 设备换了 IP、轮询还没刷新时，用缓存 MAC 认出「已放行」，避免探测请求被再次劫持
        val key = session?.mac ?: runCatching { monitor.cachedMac(remoteIp) }.getOrNull() ?: keyForIp(remoteIp)
        if (sessionManager.isApproved(key)) {
            val name = session?.name ?: sessionManager.all().firstOrNull { it.mac == key }?.name.orEmpty()
            return "APPROVED" to name
        }
        return when (session?.status) {
            SessionStatus.PENDING -> "PENDING" to session.name
            SessionStatus.REJECTED -> "REJECTED" to session.name
            else -> "NONE" to (session?.name ?: "")
        }
    }

    private fun keyForIp(ip: String): String {
        // 只读缓存，避免每个门户请求都拉起一次 su；缓存缺失时先用 IP 作为临时键，
        // 后续采样拿到 MAC 后会由 SessionManager 自动迁移。
        val mac = runCatching { monitor.cachedMac(ip) }.getOrNull()
        return if (mac.isNullOrBlank()) "ip:$ip" else mac.lowercase(Locale.US)
    }

    private fun isLoginLocked(ip: String): Boolean {
        val attempt = loginAttempts[ip] ?: return false
        if (System.currentTimeMillis() - attempt.windowAt > LOGIN_WINDOW_MS) {
            loginAttempts.remove(ip)
            return false
        }
        return attempt.count >= LOGIN_MAX_ATTEMPTS
    }

    private fun noteLoginFailure(ip: String) {
        val now = System.currentTimeMillis()
        val attempt = loginAttempts[ip]
        if (attempt == null || now - attempt.windowAt > LOGIN_WINDOW_MS) {
            loginAttempts[ip] = LoginAttempt(1, now)
        } else {
            attempt.count += 1
        }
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

    /**
     * 本机所有站点内 IPv4（1.3.3）。
     *
     * 场景：本机既开了热点、又作为客户端连上同一个热点时，它自己也会出现在设备列表里，
     * 用这些地址就能在界面上明确标成「本机 / 本设备」，避免和访客混淆。
     */
    private fun localIpv4s(): List<String> = runCatching {
        val result = ArrayList<String>(4)
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            for (address in iface.inetAddresses) {
                val ip = address as? Inet4Address ?: continue
                if (!ip.isSiteLocalAddress) continue
                val text = ip.hostAddress ?: continue
                if (text.isNotBlank() && text !in result) result.add(text)
            }
        }
        result
    }.getOrDefault(emptyList())

    /**
     * 本机地址的缓存版本（1.3.4）。
     *
     * 枚举网卡本身不贵，但每 2 秒一次、每轮都分配一批对象没有必要；
     * 地址变化（连上/断开热点）通常以秒计，10 秒的缓存足够跟上，又不会让轮询白白做重复工作。
     */
    private fun selfIps(): List<String> {
        val now = System.currentTimeMillis()
        if (now - selfIpsCacheAt < SELF_IP_TTL_MS) return selfIpsCache
        val fresh = localIpv4s()
        selfIpsCache = fresh
        selfIpsCacheAt = now
        return fresh
    }

    /** 连接状态可能刚变（启停门户、切换热点），下一轮重新读一次网卡地址。 */
    private fun invalidateSelfIps() {
        selfIpsCacheAt = 0L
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
        android.util.Log.i("YQPortal", message)
        val snapshot = synchronized(logLock) {
            // 同一条消息连续重复时不再堆积，避免轮询把日志刷满
            if (logs.lastOrNull()?.endsWith(message) == true) return
            logs.addLast("${Formatters.time(System.currentTimeMillis())}  $message")
            while (logs.size > LOG_LIMIT) logs.removeFirst()
            // 后台时不重建 UI 快照，回到前台由 setUiVisible 一次性补齐
            if (uiVisible) logs.toList() else null
        } ?: return
        _uiState.update { it.copy(logs = snapshot) }
    }

    /** 界面前后台切换：后台不再把每条日志推给 Compose，回到前台时一次补齐。 */
    fun setUiVisible(visible: Boolean) {
        if (uiVisible == visible) return
        uiVisible = visible
        if (visible) {
            val snapshot = synchronized(logLock) { logs.toList() }
            _uiState.update { it.copy(logs = snapshot) }
            // 回到前台立即补一次采样，不用等下一轮轮询（之前最多要空等 6 秒）
            scope.launch { runCatching { refreshNow() } }
        }
    }
}
