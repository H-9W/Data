package com.yuqi.portal.update

import java.security.MessageDigest
import java.util.Locale

/**
 * 1.5.3：安装前的最后一道自检。
 *
 * 在线更新下载下来的 APK 在交给系统安装器之前，先确认「包名 = 本应用」「签名 = 本机正在跑的这份」。
 * 缓存目录里放的是普通文件，任何能写这块目录的东西都可能把它换成别的应用，签名比对能挡住这类替换；
 * 系统安装器本身也会拦，但那是在用户点了「安装」之后，这里提前给出人话原因。
 *
 * 纯函数，可在 JVM 单测里直接跑。
 */
object ApkVerifier {

    /** 返回 null 表示通过；否则是给用户看的失败原因。 */
    fun verify(
        expectedPackage: String,
        archivePackage: String?,
        apkSigners: List<ByteArray>,
        installedSigners: List<ByteArray>
    ): String? {
        if (archivePackage.isNullOrBlank()) return "安装包损坏或不是完整的 APK，请重新下载"
        if (archivePackage != expectedPackage) {
            return "安装包包名 $archivePackage 与本应用不一致，已拒绝安装"
        }
        if (apkSigners.isEmpty() || installedSigners.isEmpty()) {
            return "读不到安装包签名，已拒绝安装"
        }
        if (!signaturesMatch(apkSigners, installedSigners)) {
            return "安装包签名与本机应用不一致，可能来自其他来源，已拒绝安装"
        }
        return null
    }

    /** 证书集合逐个取指纹后比对；顺序无关，数量必须一致。 */
    fun signaturesMatch(apkSigners: List<ByteArray>, installedSigners: List<ByteArray>): Boolean {
        if (apkSigners.isEmpty() || installedSigners.isEmpty()) return false
        return apkSigners.map { fingerprint(it) }.toSet() == installedSigners.map { fingerprint(it) }.toSet()
    }

    /** 证书 DER 的 SHA-256（大写十六进制），仅用于比对，不落盘不外传。 */
    fun fingerprint(cert: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(cert)
            .joinToString("") { String.format(Locale.US, "%02X", it) }
}
