<div align="center">

# 域启热点门户

把手机热点变成一个可管理、可审计的访客网络入口

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.0-0F766E)
[![Release](https://img.shields.io/github/v/release/H-9W/Data?label=release&color=0F766E)](https://github.com/H-9W/Data/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/H-9W/Data/total?color=0F766E)](https://github.com/H-9W/Data/releases)

**[下载 APK](https://github.com/H-9W/Data/releases/latest)** ｜ [功能特性](#功能特性) ｜ [运行要求](#运行要求) ｜ [技术栈](#技术栈) ｜ [本地构建](#本地构建)

</div>

---

## 简介

**域启热点门户** 是一款运行在 Android 手机上的热点准入门户应用。开启手机热点后，应用会在网关本地启动一个 HTTP 门户服务，访客连接热点时会被引导到认证页面，只有经过你批准后才能真正访问网络。

在准入控制之外，它还提供实时流量监控、设备管理和基于 `iptables` 的访问控制，适合小型办公、工作室、门店、出租屋等需要「可控访客网络」的场景。

## 功能特性

| 模块 | 说明 |
| --- | --- |
| 热点感知 | 自动识别热点网卡名称与网关地址，支持手动覆盖网卡 / 网关 |
| 准入审批 | 访客打开门户提交申请，主界面一键批准或拒绝，未授权设备无法上网 |
| 设备管理 | 在线设备列表、设备重命名、主动断开连接、待处理申请角标提醒 |
| 流量监控 | 实时上下行速率、累计流量、动态流量曲线（全网与单设备） |
| 访问控制 | 基于 `iptables` 的放行与拦截规则，配合会话管理实现准入闭环 |
| 门户页面 | 内置响应式 Web 门户，支持密码认证模式与自定义密码 |
| 明暗主题 | Material 3 设计体系，动态配色并跟随系统深色模式 |

## 界面

应用分为三个主标签：

- **仪表盘**：热点状态、在线设备数、实时速率、累计流量与流量曲线，一键启停门户，复制门户地址。
- **设备**：查看在线设备与待处理申请，批准、拒绝、重命名或断开设备。
- **设置**：切换认证模式、设置访问密码、手动指定网卡与网关、清空已授权设备、停止门户。

## 运行要求

- Android 8.0（API 26）及以上
- 需先在系统设置中开启个人热点
- **Root 为可选项**：
  - 已授予 Root：支持访客连接自动弹窗与未授权拦截；
  - 未授予 Root：进入受限模式，自动弹窗与拦截不可用，访客可手动访问门户地址完成认证。

## 技术栈

- **语言**：Kotlin
- **UI**：Jetpack Compose + Material 3（Compose BOM 2024.12.01）
- **架构**：单 Activity + Controller 状态流（`StateFlow`）+ 前台服务
- **网络**：内置轻量 HTTP 门户服务，热点网卡与网关探测
- **系统能力**：Root Shell、`iptables` 规则读写、会话与设备流量统计
- **构建**：AGP + Kotlin，`compileSdk 36` / `minSdk 26`

## 项目结构

```text
app/src/main/
├── assets/portal/index.html          # 访客门户页面
├── java/com/yuqi/portal/
│   ├── MainActivity.kt               # 应用入口与标签导航
│   ├── core/                         # 状态、热点探测、Root、设置存储
│   ├── firewall/                     # iptables 访问控制
│   ├── monitor/                      # 设备监测与流量统计
│   ├── server/                       # 门户 HTTP 服务
│   ├── service/                      # 前台服务
│   ├── session/                      # 认证会话管理
│   ├── ui/                           # 仪表盘 / 设备 / 设置 与主题
│   └── util/                         # 格式化工具
└── res/                              # 资源与主题
```

## 本地构建

环境要求：JDK 17、Android SDK（`compileSdk 36`）。

```bash
# 构建 Debug 包
./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

> 说明：`app/build.gradle.kts` 将构建输出目录固定到纯 ASCII 路径（`C:/yq-build/app`），用于规避工程目录含中文时 Gradle 测试 worker 的编码问题，不影响源码与构建行为。

## 下载

前往 [Releases](https://github.com/H-9W/Data/releases/latest) 下载最新版本的 APK 安装包。

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.0.0 | 最新 | 首个正式版本，包含热点门户、准入审批、流量监控与访问控制 |

---

<div align="center">

如果这个项目对你有帮助，欢迎 Star 支持。

</div>
