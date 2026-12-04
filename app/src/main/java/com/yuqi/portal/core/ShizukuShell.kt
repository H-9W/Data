package com.yuqi.portal.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.yuqi.portal.service.ShizukuUserService
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shizuku 后端：通过 Shizuku 的 UserService 拿到 shell 身份，执行与 `adb shell` 等价的命令。
 *
 * 授权状态完全跟随 Shizuku 自己的 binder：
 * - 监听 binder 到达 / 断开，Shizuku 重启后能自动恢复，不用杀进程重开；
 * - 监听授权结果，用户在 Shizuku 里点了「允许」后立即刷新界面，不再一直显示未授权；
 * - requestPermission 固定投递到主线程，避免后台线程弹授权窗被系统丢弃。
 *
 * 能力边界（务必如实告知用户）：
 * - 可读：`ip neigh`、`ip addr`、`dumpsys tethering`、`dumpsys netstats`、`command -v iptables`
 * - 不可写：修改 iptables（需要 root 的 CAP_NET_ADMIN），因此 Shizuku 模式下不做准入拦截，
 *   门户只作为「登录页 + 设备列表」使用。
 */
object ShizukuShell {

    const val REQUEST_CODE = 7281
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var service: IBinder? = null

    @Volatile
    private var binding = false

    @Volatile
    private var latch: CountDownLatch? = null

    @Volatile
    private var lastError: String = ""

    @Volatile
    private var listenersRegistered = false

    @Volatile
    private var lastGrantResult: Int = -100

    /** 授权 / 连接状态变化时回调（由 PortalController 注册，用来刷新界面）。 */
    @Volatile
    var onStateChanged: (() -> Unit)? = null

    private val bindLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun init(context: Context) {
        appContext = context.applicationContext
        registerListeners()
    }

    private fun registerListeners() {
        if (listenersRegistered) return
        synchronized(bindLock) {
            if (listenersRegistered) return
            listenersRegistered = true
            runCatching { Shizuku.addBinderReceivedListenerSticky { notifyState() } }
            runCatching {
                Shizuku.addBinderDeadListener {
                    service = null
                    binding = false
                    notifyState()
                }
            }
            runCatching {
                Shizuku.addRequestPermissionResultListener { requestCode, grantResult ->
                    if (requestCode == REQUEST_CODE) {
                        lastGrantResult = grantResult
                        if (grantResult == PackageManager.PERMISSION_GRANTED) service = null
                        if (grantResult != PackageManager.PERMISSION_GRANTED) {
                            lastError = "Shizuku 授权被拒绝，请在 Shizuku 应用中允许"
                        }
                        notifyState()
                    }
                }
            }
        }
    }

    private fun notifyState() {
        val callback = onStateChanged ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) callback() else mainHandler.post(callback)
    }

    /** Shizuku 应用是否安装（binder 未就绪时也能判断，避免误报「未安装」）。 */
    fun isInstalled(): Boolean {
        if (isBinderReady()) return true
        val context = appContext ?: return false
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) != null
        }.getOrDefault(false)
    }

    fun isBinderReady(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isAuthorized(): Boolean {
        if (!isBinderReady()) return false
        return runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    /** 申请授权：必须从主线程调用，Shizuku 会弹自己的确认框。 */
    fun requestPermission(): Boolean {
        registerListeners()
        if (!isBinderReady()) {
            lastError = "Shizuku 未运行：请先打开 Shizuku 应用并确认服务已启动"
            return false
        }
        if (isAuthorized()) return true
        var requested = false
        val run = {
            requested = runCatching {
                Shizuku.requestPermission(REQUEST_CODE)
                true
            }.getOrElse {
                lastError = it.message ?: "申请 Shizuku 授权失败"
                false
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            run()
        } else {
            val done = CountDownLatch(1)
            mainHandler.post {
                run()
                done.countDown()
            }
            done.await(2, TimeUnit.SECONDS)
        }
        return requested
    }

    fun statusText(): String = when {
        !isBinderReady() && !isInstalled() -> "未安装 Shizuku"
        !isBinderReady() -> "Shizuku 未运行，请先打开 Shizuku 应用"
        !isAuthorized() -> if (lastGrantResult == PackageManager.PERMISSION_DENIED) {
            "Shizuku 授权被拒绝，可在 Shizuku 应用内重新允许"
        } else {
            "已安装 Shizuku，尚未授权"
        }
        service != null -> "已连接 shell 身份"
        else -> "已授权，正在连接 shell 身份"
    }

    fun lastError(): String = lastError

    /** 建立到 UserService 的连接；成功后命令走 binder，不再有系统弹窗。 */
    fun warmUp(timeoutMs: Long = 6000): Boolean {
        if (service != null) return true
        if (!isAuthorized()) return false
        synchronized(bindLock) {
            if (service != null) return true
            if (binding) {
                latch?.await(timeoutMs, TimeUnit.MILLISECONDS)
                return service != null
            }
            val context = appContext ?: return false
            return runCatching {
                val args = Shizuku.UserServiceArgs(
                    ComponentName(context, ShizukuUserService::class.java)
                ).daemon(false).processNameSuffix("shell").debuggable(false).version(1)
                val waiter = CountDownLatch(1)
                latch = waiter
                binding = true
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        service = binder
                        binding = false
                        waiter.countDown()
                        notifyState()
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        service = null
                        binding = false
                        waiter.countDown()
                        notifyState()
                    }
                }
                Shizuku.bindUserService(args, connection)
                waiter.await(timeoutMs, TimeUnit.MILLISECONDS)
                service != null
            }.getOrElse {
                binding = false
                lastError = it.message ?: "连接 Shizuku UserService 失败"
                false
            }
        }
    }

    fun run(command: String, timeoutMs: Long = 5000): ShellResult {
        if (!warmUp()) {
            return ShellResult(-1, "", lastError.ifBlank { statusText() })
        }
        val remote = service ?: return ShellResult(-1, "", statusText())
        return runCatching {
            val raw = ShellBinderProtocol.exec(remote, command, timeoutMs.toInt())
                ?: return ShellResult(-1, "", "Shizuku 命令通道已断开")
            parse(raw)
        }.getOrElse {
            service = null
            ShellResult(-1, "", it.message ?: "Shizuku 执行失败")
        }
    }

    private fun parse(raw: String): ShellResult {
        val newline = raw.indexOf('\n')
        val head = if (newline >= 0) raw.substring(0, newline) else raw
        val body = if (newline >= 0) raw.substring(newline + 1) else ""
        val code = head.removePrefix("__YQ_EXIT__").trim().toIntOrNull() ?: -1
        return ShellResult(code, body, if (code == 0) "" else body)
    }

    fun close() {
        service = null
        binding = false
    }

    /** 清掉错误与授权结果缓存，下一次重新查询。 */
    fun reset() {
        close()
        lastError = ""
        lastGrantResult = -100
        latch = null
    }

    /** 授权后轮询等待（Shizuku 的授权回调偶尔慢于用户点击）。 */
    fun awaitAuthorization(timeoutMs: Long = 12_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (isAuthorized()) return true
            runCatching { Thread.sleep(400) }
        }
        return false
    }
}
