<div align="center">

# 域启热点门户

**把手机热点变成可管理、可审计的访客网络入口**

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.1-0F766E)
[![Release](https://img.shields.io/github/v/release/H-9W/Data?label=release&color=0F766E)](https://github.com/H-9W/Data/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/H-9W/Data/total?color=0F766E)](https://github.com/H-9W/Data/releases)

**[下载最新版 APK](https://github.com/H-9W/Data/releases/latest)** ｜ [功能特性](#功能特性) ｜ [工作原理](#工作原理) ｜ [快速上手](#快速上手) ｜ [常见问题](#常见问题)

</div>

---

## 简介

**域启热点门户** 是一款运行在 Android 手机上的热点准入应用。开启手机热点后，应用会在网关上启动本地 HTTP 门户服务，访客连接热点时会被引导到认证页面，只有经过你批准后才能真正访问网络。

在准入控制之外，它还提供实时流量监控、设备管理与基于 `iptables` 的访问控制，适合小型办公、工作室、门店、出租屋等需要「可控访客网络」的场景。

- **轻量**：单机运行，不依赖云端服务，所有数据保存在本机
- **可控**：谁可以上网、能上网多久，全部由你决定
- **透明**：在线设备、实时速率、累计流量一目了然

## 界面预览

<div align="center">
  <img src="docs/screenshots/settings.png" width="300" alt="设置页面（v1.0.1 真机截图）">
  <p><sub>设置页面：版本信息、认证模式、上网密码与网卡 / 网关覆盖</sub></p>
</div>

应用共三个主标签：

- **仪表盘**：热点状态、在线设备数、实时速率、累计流量与流量曲线，一键启停门户，复制门户地址。
- **设备**：查看在线设备与待处理申请，批准、拒绝、重命名或断开设备。
- **设置**：切换认证模式、设置上网密码、手动指定网卡与网关、清空已授权设备、查看版本与更新说明。

## 功能特性

| 模块 | 说明 |
| --- | --- |
| 热点感知 | 自动识别热点网卡名称与网关地址，异常时可手动覆盖 |
| 准入审批 | 访客打开门户提交申请，主界面一键批准或拒绝，未授权设备无法上网 |
| 设备管理 | 在线设备列表、设备重命名、主动断开、待处理申请角标提醒 |
| 流量监控 | 实时上下行速率、累计流量，全网与单设备的动态流量曲线 |
| 访问控制 | 基于 `iptables` 的放行与拦截规则，配合会话管理形成准入闭环 |
| 门户页面 | 内置响应式 Web 门户，支持共享密码与管理员审批两种认证模式 |
| 安全加固 | 网卡名 / 网关参数执行前白名单校验；门户服务限制请求体与请求头大小 |
| 明暗主题 | Material 3 设计体系，动态配色并跟随系统深色模式 |
| 版本展示 | 设置页展示当前版本与本次更新内容 |

## 工作原理

```mermaid
flowchart LR
    A[访客设备] -->|连接热点| B[手机热点网关]
    B --> C{内置门户 HTTP 服务}
    C -->|自动弹出或手动访问| D[访客提交申请 / 输入密码]
    D --> E{授权决策}
    E -->|批准| F[iptables 放行规则]
    E -->|拒绝| G[保持拦截]
    F --> H[正常访问网络]
```

1. 应用启动后探测热点网卡与网关地址，并拉起门户 HTTP 服务；
2. 访客连接热点后打开门户页面，提交接入申请或输入共享密码；
3. 你在手机端批准后，应用通过 `iptables` 放行该设备；
4. 会话与流量由应用持续统计，可随时断开或清空授权。

## 快速上手

1. 安装并打开应用，在系统设置中开启「个人热点」；
2. 回到应用点击「启动门户」，页面会显示门户地址；
3. 访客连接热点后，在认证页面提交申请或输入上网密码；
4. 在「设备」页批准申请，对方即可正常上网。

> 默认上网密码为 `12345678`，请在「设置 → 上网密码」中及时修改。

## 运行要求

| 项目 | 要求 |
| --- | --- |
| 系统版本 | Android 8.0（API 26）及以上 |
| 热点 | 需在系统设置中开启个人热点 |
| Root | 可选。已授权时可自动弹窗与拦截；未授权时为受限模式，访客需手动访问门户地址 |

## 技术栈

| 分类 | 选型 |
| --- | --- |
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3（Compose BOM 2024.12.01） |
| 架构 | 单 Activity + Controller 状态流（`StateFlow`）+ 前台服务 |
| 网络 | 内置轻量 HTTP 门户服务，热点网卡与网关探测 |
| 系统能力 | Root Shell、`iptables` 规则读写、会话与设备流量统计 |
| 构建 | AGP + Kotlin，`compileSdk 36` / `minSdk 26` |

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

## 常见问题

**Q：必须 Root 吗？**
不是必须。未 Root 时应用进入受限模式：无法自动弹出认证页和自动拦截，但访客手动访问门户地址仍可完成认证。

**Q：访客打开浏览器没有自动弹出认证页？**
受限模式下属于正常现象；请让访客手动访问仪表盘上显示的门户地址。

**Q：忘记上网密码怎么办？**
可在「设置 → 上网密码」重新设置；未修改过时为默认密码 `12345678`。

**Q：支持哪些设备？**
运行 Android 8.0 及以上、可开启个人热点的手机。

## 版本记录

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.0.1 | 2026-12-03 | 稳定性与安全加固，设置页新增版本与更新说明 |
| v1.0.0 | 2026-12-03 | 首个正式版本：热点门户、准入审批、流量监控与访问控制 |

## 下载

前往 [Releases](https://github.com/H-9W/Data/releases/latest) 下载最新版本 APK：

| 版本 | 安装包 |
| --- | --- |
| v1.0.1 | `Yuqi-Portal-v1.0.1.apk` |
| v1.0.0 | `Yuqi-Portal-v1.0.0.apk` |

---

<div align="center">

如果这个项目对你有帮助，欢迎 Star 支持。

</div>
