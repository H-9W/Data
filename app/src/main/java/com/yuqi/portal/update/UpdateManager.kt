package com.yuqi.portal.update

import android.content.Context
import android.content.pm.PackageManager
import android.annotation.SuppressLint
import android.content.pm.PackageInfo
import android.util.Log

import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.yuqi.portal.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** 应用内自更新状态机。界面只读这个 StateFlow，不直接摸网络与文件。 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAt: Long) : UpdateState
    data class Available(val release: UpdateRelease) : UpdateState
    data class Downloading(val release: UpdateRelease, val progress: Int, val bytes: Long, val total: Long) : UpdateState
    data class Ready(val release: UpdateRelease, val path: String, val size: Long) : UpdateState
    data class Failed(val message: String, val release: UpdateRelease? = null) : UpdateState
}

/**
 * 1.5.1：在线更新（检查 → 下载 → 拉起系统安装器），全程不跳浏览器。
 *
 * 设计取舍：
 * - 检查与下载都在自己的 IO 协程里跑，异常统一兜底并落到 [UpdateState.Failed]，不会冒到 UI；
 * - 下载进度按「2% 或 200ms」节流后再写状态，避免每读一块就让 Compose 重组一次；
 * - 安装走已有的 FileProvider（`${applicationId}.files`），把 `cache/update/` 里下载好的 APK
 *   临时授权给系统安装器，用完即止，不需要存储权限；
 * - 已经下过同名同大小的包就直接复用，断网重试不必从头再下。
 */
object UpdateManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    /** 检查是否有新版本。[auto] 为 true 时（启动自动检查）失败不打扰用户，且 2 小时内不重复查。 */
    fun check(context: Context, auto: Boolean = false) {
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return
        // 1.5.2：GitHub 未登录接口有速率限制，冷启动太频繁会把自己限掉，自动检查做 2 小时节流
        if (auto && recentlyChecked(context)) return
        activeJob?.cancel()
        activeJob = scope.launch {
            _state.value = UpdateState.Checking
            val result = runCatching { fetchLatest(context) }
            if (result.isSuccess) markChecked(context)
            val next = result.fold(
                onSuccess = { release ->
                    if (release == null) UpdateState.UpToDate(System.currentTimeMillis())
                    else UpdateState.Available(release)
                },
                onFailure = { error ->
                    if (auto) UpdateState.Idle
                    else UpdateState.Failed(readableError(error))
                }
            )
            runCatching {
                when (val settled = next) {
                    is UpdateState.Available -> Log.i(TAG, "发现新版本 ${settled.release.version}")
                    is UpdateState.UpToDate -> Log.i(TAG, "已是最新版本 ${BuildConfig.VERSION_NAME}")
                    is UpdateState.Failed -> Log.w(TAG, "检查失败：${settled.message}")
                    else -> Unit
                }
            }
            _state.value = next
        }
    }

    /**
     * 下载新版本到 `cache/update/`。
     * [restart] 为 true 时丢掉已下好的包与临时文件、从头再来；否则优先复用、其次断点续传。
     */
    fun download(context: Context, release: UpdateRelease, restart: Boolean = false) {
        if (_state.value is UpdateState.Downloading) return
        activeJob?.cancel()
        activeJob = scope.launch {
            val dir = updateDir(context)
            runCatching { dir.mkdirs() }
            val target = File(dir, "Yuqi-Portal-v${release.version}.apk")
            if (!restart && target.isFile && target.length() > MIN_APK_BYTES &&
                release.apkSize > 0 && target.length() == release.apkSize
            ) {
                _state.value = UpdateState.Ready(release, target.absolutePath, target.length())
                return@launch
            }

            val partial = File(dir, "${target.name}.part")
            // 1.5.3：先看空间够不够，别写到一半才报 ENOSPC
            val free = freeSpace(context)
            if (release.apkSize > 0 && free > 0 && free < release.apkSize * 3 / 2) {
                _state.value = UpdateState.Failed(
                    "缓存空间不足：需要约 ${formatSize(release.apkSize)}，当前可用 ${formatSize(free)}",
                    release
                )
                return@launch
            }
            if (restart) runCatching { partial.delete() }

            val resumeFrom = if (partial.isFile) partial.length().coerceAtLeast(0L) else 0L
            _state.value = UpdateState.Downloading(release, -1, resumeFrom, release.apkSize)

            val result = runCatching { downloadTo(partial, release) }

            result.fold(
                onSuccess = { downloaded ->
                    if (downloaded.size < MIN_APK_BYTES) {
                        runCatching { partial.delete() }
                        _state.value = UpdateState.Failed("下载内容不是有效的安装包（${downloaded.size} 字节）", release)
                    } else if (!UpdateChecker.matchesDigest(release.digest, downloaded.sha256)) {
                        // 1.5.2：GitHub 给了 sha256 摘要就一定要对上，防止中途被替换
                        runCatching { partial.delete() }
                        _state.value = UpdateState.Failed("安装包摘要与 GitHub 记录不一致，已丢弃", release)
                    } else {
                        runCatching { if (target.exists()) target.delete() }
                        val moved = runCatching { partial.renameTo(target) }.getOrDefault(false)
                        if (!moved) {
                            _state.value = UpdateState.Failed("保存安装包失败，请检查存储空间", release)
                        } else {
                            runCatching { pruneOldPacks(context, keep = target.name) }
                            _state.value = UpdateState.Ready(release, target.absolutePath, target.length())
                        }
                    }
                },
                onFailure = { error ->
                    // 1.5.3：失败不清临时文件，下次从已下载的字节处接着下
                    _state.value = UpdateState.Failed(readableError(error) + resumeHint(partial), release)
                }
            )
        }
    }

    /**
     * 1.5.3：边下边算摘要，支持 HTTP Range 续传。
     * 先把已有 `.part` 的字节喂给摘要器，再从断点续写；服务器不支持 Range（回 200）时退回整包重下。
     */
    private fun downloadTo(partial: File, release: UpdateRelease): Downloaded {
        var existing = if (partial.isFile) partial.length().coerceAtLeast(0L) else 0L
        if (release.apkSize > 0 && existing > release.apkSize) {
            runCatching { partial.delete() }
            existing = 0L
        }
        val digest = MessageDigest.getInstance("SHA-256")
        if (existing > 0) partial.inputStream().use { feedDigest(it, digest) }

        val connection = open(release.apkUrl, rangeFrom = existing)
        try {
            val code = connection.responseCode
            if (code >= 400) throw IOException("HTTP $code")
            if (existing > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
                // 服务器不认 Range（或远端文件变了），只能整包重来
                existing = 0L
                digest.reset()
            }
            val length = connection.contentLengthLong
            val total = when {
                code == HttpURLConnection.HTTP_PARTIAL && length > 0 -> existing + length
                length > 0 -> length
                else -> release.apkSize
            }
            connection.inputStream.use { input ->
                FileOutputStream(partial, existing > 0).use { output ->
                    var bytes = existing
                    var lastPercent = -1
                    var lastAt = 0L
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytes += read
                        val percent = if (total > 0) ((bytes * 100) / total).toInt() else -1
                        val now = SystemClock.elapsedRealtime()
                        if (percent != lastPercent || now - lastAt > 200) {
                            lastPercent = percent
                            lastAt = now
                            _state.value = UpdateState.Downloading(
                                release,
                                percent.coerceIn(0, 100),
                                bytes,
                                total
                            )
                        }
                    }
                    output.flush()
                }
            }
            return Downloaded(partial.length(), digest.digest().toHex())
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun feedDigest(input: InputStream, digest: MessageDigest) {
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            digest.update(buffer, 0, read)
        }
    }

    /**
     * 拉起系统安装器安装已下载的包。
     * 返回 false 表示还没下好；真正能否安装由系统「允许安装未知来源」决定（见 [canInstall]）。
     */
    fun install(context: Context): Boolean {
        val ready = _state.value as? UpdateState.Ready ?: return false
        val file = File(ready.path)
        if (!file.isFile) {
            _state.value = UpdateState.Failed("安装包已丢失，请重新下载", ready.release)
            return false
        }
        // 1.5.3：拉起安装器之前先核对包名与签名，防止缓存被替换成别的应用
        verifyPackage(context, file)?.let { reason ->
            _state.value = UpdateState.Failed(reason, ready.release)
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            _state.value = UpdateState.Failed("无法拉起系统安装器：${it.message ?: it.javaClass.simpleName}", ready.release)
            false
        }
    }

    /** 是否已允许「安装未知应用」。 */
    fun canInstall(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    /** 跳系统设置让用户为本应用打开「安装未知应用」。 */
    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = "package:${context.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /** 用户选择「稍后」，收起提示但不丢掉已下载好的包。 */
    fun dismiss() {
        _state.value = when (val current = _state.value) {
            is UpdateState.Available -> UpdateState.Idle
            else -> current
        }
    }

    /** 界面进入设置页时手动重试。 */
    fun retry(context: Context) {
        val failed = _state.value as? UpdateState.Failed
        if (failed?.release != null) download(context, failed.release) else check(context)
    }

    private fun fetchLatest(context: Context): UpdateRelease? {
        val connection = open(UpdateChecker.RELEASES_API)
        val body = try {
            connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            runCatching { connection.disconnect() }
        }
        return UpdateChecker.latestFromJson(body, BuildConfig.VERSION_NAME)
    }

    private fun open(url: String, rangeFrom: Long = 0L): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "YuqiPortal/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/vnd.github+json")
            if (rangeFrom > 0L) setRequestProperty("Range", "bytes=$rangeFrom-")
        }

    /** 安装包自检：包名、签名都要和本机正在运行的这一份一致，否则不交给安装器。 */
    private fun verifyPackage(context: Context, file: File): String? = runCatching {
        val manager = context.packageManager
        val flag = signFlag()
        val archive = manager.getPackageArchiveInfo(file.absolutePath, flag)
        val installed = manager.getPackageInfo(context.packageName, flag)
        ApkVerifier.verify(
            expectedPackage = context.packageName,
            archivePackage = archive?.packageName,
            apkSigners = signers(archive),
            installedSigners = signers(installed)
        )
    }.getOrElse { "无法读取安装包信息：${it.message ?: it.javaClass.simpleName}" }

    private fun signFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            legacySignFlag()
        }

    @Suppress("DEPRECATION")
    private fun legacySignFlag(): Int = PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo?): List<ByteArray> {
        if (info == null) return emptyList()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners?.map { it.toByteArray() } ?: emptyList()
            } else {
                info.signatures?.map { it.toByteArray() } ?: emptyList()
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("UsableSpace")
    private fun freeSpace(context: Context): Long = runCatching {
        // 缓存目录可以被系统清掉，按「可分配空间」算比 usableSpace 更接近实际能放下多少
        val storage = context.getSystemService(StorageManager::class.java)
        storage?.getAllocatableBytes(StorageManager.UUID_DEFAULT) ?: context.cacheDir.usableSpace
    }.getOrDefault(0L)

    private fun resumeHint(partial: File): String {
        val done = runCatching { partial.length() }.getOrDefault(0L)
        return if (done > 0) "，已下载 ${formatSize(done)} 会在重试时接着续传" else ""
    }

    private fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "0 B"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    }

    private fun updateDir(context: Context): File = File(context.cacheDir, "update")

    private fun updatePrefs(context: Context) =
        context.applicationContext.getSharedPreferences("yq_update", Context.MODE_PRIVATE)

    private fun recentlyChecked(context: Context): Boolean =
        System.currentTimeMillis() - updatePrefs(context).getLong(KEY_LAST_CHECK, 0L) < AUTO_CHECK_INTERVAL_MS

    private fun markChecked(context: Context) {
        runCatching {
            updatePrefs(context).edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
        }
    }

    /** 只留最新一份安装包，其余旧包与残留的 `.part` 一并清掉，缓存目录不会越用越大。 */
    private fun pruneOldPacks(context: Context, keep: String) {
        val dir = updateDir(context)
        dir.listFiles()?.forEach { file ->
            if (file.name == keep) return@forEach
            if (file.name.endsWith(".apk") || file.name.endsWith(".part")) {
                runCatching { file.delete() }
            }
        }
    }

    private data class Downloaded(val size: Long, val sha256: String)

    private fun ByteArray.toHex(): String =
        joinToString("") { String.format(java.util.Locale.US, "%02x", it) }

    private fun readableError(error: Throwable): String = when (error) {
        is java.net.UnknownHostException -> "网络不可用，检查更新失败"
        is java.net.SocketTimeoutException -> "连接 GitHub 超时，请稍后重试"
        else -> "更新失败：${error.message ?: error.javaClass.simpleName}"
    }

    private const val TIMEOUT_MS = 8_000
    private const val MIN_APK_BYTES = 500 * 1024L
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val AUTO_CHECK_INTERVAL_MS = 2 * 60 * 60 * 1000L
    private const val TAG = "YQUpdate"
}
