# 本地构建与发版

## 环境

| 项目 | 要求 |
| --- | --- |
| JDK | 17。`gradle.properties` 里 `org.gradle.java.home` 默认指向 `C:/Users/Y/AppData/Local/jdk-17`，换机器时改这一行或用命令行覆盖 |
| Android SDK | Platform 36 + Build-Tools 36，`local.properties` 的 `sdk.dir` 指向本机 SDK |
| Gradle | 使用仓库自带 Wrapper（8.14.3），无需单独安装 |

## 常用命令

```bash
# Debug 包
./gradlew :app:assembleDebug

# Release 包（当前用 debug 证书签名，见下）
./gradlew :app:assembleRelease

# 单元测试（83 条 / 15 套）
./gradlew :app:testDebugUnitTest

# Android Lint
./gradlew :app:lintDebug

# Windows 用 gradlew.bat，参数相同
gradlew.bat :app:assembleRelease
```

## 产物路径

`app/build.gradle.kts` 把该模块的构建输出目录固定到纯 ASCII 路径：

```kotlin
layout.buildDirectory.set(file("C:/yq-build/app"))
```

所以 APK 不在 `app/build/`，而在：

| 变体 | 路径 |
| --- | --- |
| Release | `C:/yq-build/app/outputs/apk/release/app-release.apk` |
| Debug | `C:/yq-build/app/outputs/apk/debug/app-debug.apk` |

固定输出目录的目的是规避工程目录含中文时 Gradle 测试 worker 的编码问题；源码与构建行为不受影响。仓库根目录的 `Yuqi-Portal-vX.Y.Z.apk` 是发布用的重命名副本。

## 签名

仓库内没有 keystore，`release` 变体沿用 debug 签名（`signingConfigs.getByName("debug")`），因此每个版本都是同一张证书，可以直接覆盖安装升级：

```text
DN:      C=US, O=Android, CN=Android Debug
SHA-256: c8eaa9449cfd11c676a2290d94175c6d1668b1e1bf7c7667b957a7082f25b0c8
```

这条路线只适合自用与内测分发。要做正式分发，请另建 keystore，在 `build.gradle.kts` 里改为从 `local.properties` / 环境变量读取口令，并保留一份离线备份（丢失 keystore 会导致已装用户无法覆盖升级）。

## 校验

```bash
# 版本号与包名
aapt2 dump badging app-release.apk | head -1

# 签名证书摘要
apksigner verify --print-certs app-release.apk
```

Windows 上两个工具在 `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0\`。

## 发版清单

1. 改 `app/build.gradle.kts` 的 `versionCode` / `versionName`；
2. 更新 `README.md` 的「版本记录」与「下载」两张表——**逐条追加新行，旧行不改、不合并**；
3. `./gradlew :app:assembleRelease`，把产物重命名成 `Yuqi-Portal-vX.Y.Z.apk` 放到仓库根目录；
4. 用上面的命令核对 `versionCode` / `versionName` 与证书摘要；
5. 提交并推送源码，打 `vX.Y.Z` 标签，在 GitHub Release 里附上 APK；
6. 下载回 Release 附件，与本地文件比对 SHA-256，确认没被截断或替换。
