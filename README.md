<div align="center">

# 📶 域启热点门户

**把手机热点变成可管理、可审计的访客网络入口**

<br>

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Release](https://img.shields.io/github/v/release/H-9W/Data?color=0F766E&label=latest)
![Downloads](https://img.shields.io/github/downloads/H-9W/Data/total?color=0F766E)
![License](https://img.shields.io/badge/license-MIT-0F766E)

<br>

**[⬇ 下载最新版 APK](https://github.com/H-9W/Data/releases/latest)** ・ **[快速上手](#快速上手)** ・ **[常见问题](#常见问题)** ・ **[更新记录](#更新记录)**

</div>

---

## ✨ 简介

**域启热点门户** 是一款运行在 Android 手机上的热点准入应用。开启手机热点后，应用会在网关上启动本地 HTTP 门户服务，访客连接热点时会被引导到认证页面，只有经过你批准后才能真正访问网络。

在准入控制之外，它还提供实时流量监控、设备管理与基于 `iptables` 的访问控制，适合小型办公、工作室、门店、出租屋等需要「可控访客网络」的场景。

<table>
  <tr>
    <td align="center" width="50%"><b>🪶 轻量</b><br><sub>单机运行，不依赖云端服务，所有数据保存在本机</sub></td>
    <td align="center" width="50%"><b>🎛 可控</b><br><sub>谁可以上网、能上网多久，全部由你决定</sub></td>
  </tr>
  <tr>
    <td align="center" width="50%"><b>📊 透明</b><br><sub>在线设备、实时速率、累计流量一目了然</sub></td>
    <td align="center" width="50%"><b>🔒 安全</b><br><sub>网卡参数白名单校验、请求大小限制、规则一次性批量安装</sub></td>
  </tr>
</table>

---

## 📸 界面预览

<div align="center">
  <img src="docs/screenshots/settings.png" width="280" alt="设置页面">
  <p><sub>设置页面：版本信息、认证模式、上网密码与网卡 / 网关覆盖</sub></p>
</div>

应用共三个主标签：

| 标签 | 主要能力 |
| --- | --- |
| 🖥 **仪表盘** | 热点状态、在线设备数、实时速率、累计流量与流量曲线，一键启停门户，复制门户地址，门户自检 |
| 📟 **设备** | 在线设备列表与待处理申请，批准、拒绝、重命名、断开或彻底移除设备 |
| ⚙️ **设置** | 切换认证模式、设置上网密码、手动指定网卡与网关、查看版本与更新说明 |

---

## 🧩 功能特性

| 模块 | 说明 |
| :--- | :--- |
| **热点感知** | 自动识别热点网卡名称与网关地址；优先信任系统共享状态，异常时可手动覆盖 |
| **准入审批** | 访客打开门户提交申请，主界面一键批准或拒绝，未授权设备无法上网 |
| **设备管理** | 设备名按「访客昵称 · 设备型号」显示，含接入时间、在线时长、重命名、断开、移除与离线清理 |
| **流量监控** | 实时上下行速率、累计流量，全网与单设备的动态流量曲线 |
| **访问控制** | 基于 `iptables` 的放行与拦截规则，80 端口优先使用 REDIRECT 劫持 |
| **门户触发** | 内置 DNS 应答器引导未认证设备解析探测域名，稳定触发系统「登录网络」提示 |
| **门户自检** | 仪表盘展示热点、HTTP 门户、80 端口劫持、准入规则与 DNS 引导状态，一键诊断 |
| **门户页面** | 重新设计的响应式 Web 门户，输入校验、密码可见切换、等待计时与错误重试 |
| **安全加固** | 网卡名 / 网关参数执行前白名单校验；门户服务限制请求体与请求头大小 |
| **明暗主题** | Material 3 设计体系，动态配色并跟随系统深色模式 |
| **版本展示** | 设置页展示当前版本与本次更新内容 |

---

## 🔄 工作原理

```mermaid
flowchart LR
    A[🛜 访客设备]:::client -->|连接热点| B[📱 手机热点网关]:::gw
    B --> C{{🔀 80 端口劫持 / DNS 引导}}:::fw
    C --> D[🌐 内置门户 HTTP 服务]:::portal
    D -->|自动弹出或手动访问| E[📝 提交申请 / 输入密码]:::portal
    E --> F{🗳 授权决策}:::decision
    F -->|批准| G[✅ iptables 放行规则]:::ok
    F -->|拒绝| H[⛔ 保持拦截]:::block
    G --> I[🌍 正常访问网络]:::ok

    classDef client fill:#e0f2fe,stroke:#0284c7,color:#0c4a6e;
    classDef gw fill:#fef3c7,stroke:#d97706,color:#78350f;
    classDef fw fill:#fee2e2,stroke:#dc2626,color:#7f1d1d;
    classDef portal fill:#dcfce7,stroke:#16a34a,color:#14532d;
    classDef decision fill:#f3e8ff,stroke:#9333ea,color:#581c87;
    classDef ok fill:#dcfce7,stroke:#16a34a,color:#14532d;
    classDef block fill:#fecaca,stroke:#dc2626,color:#7f1d1d;
```

**处理流程：**

1. 启动后探测热点网卡与网关地址，拉起门户 HTTP 服务与 DNS 应答器；
2. 未认证设备的 80 端口请求被 REDIRECT 到门户，DNS 查询由内置应答器回答网关地址，系统据此判定「需要登录网络」；
3. 访客打开门户页面，提交接入申请或输入共享密码；
4. 在手机端批准后，应用通过 `iptables` 放行该设备，其 DNS 与 80 端口劫持同时失效；
5. 会话、接入时间与流量由应用持续统计，可随时断开或彻底移除设备。

---

## 🚀 快速上手

```mermaid
flowchart LR
    A[1️⃣ 安装并开启热点]:::step --> B[2️⃣ 启动门户]:::step --> C[3️⃣ 访客连接并认证]:::step --> D[4️⃣ 批准后正常上网 🎉]:::step
    classDef step fill:#ecfeff,stroke:#06b6d4,color:#155e75;
```

> 💡 默认上网密码为 `12345678`，请在「设置 → 上网密码」中及时修改。

---

## 📋 运行要求

| 项目 | 要求 |
| :--- | :--- |
| 🤖 **系统版本** | Android 8.0（API 26）及以上 |
| 📶 **热点** | 需在系统设置中开启个人热点 |
| 🔑 **Root** | 可选。已授权时可自动弹窗与拦截；未授权时为受限模式，访客需手动访问门户地址 |

---

## 🧰 技术栈

| 分类 | 选型 |
| :--- | :--- |
| 🧠 **语言** | Kotlin |
| 🎨 **UI** | Jetpack Compose + Material 3（Compose BOM 2024.12.01） |
| 🏛 **架构** | 单 Activity + Controller 状态流（`StateFlow`）+ 前台服务 |
| 🌐 **网络** | 内置轻量 HTTP 门户服务，热点网卡与网关探测 |
| ⚙️ **系统能力** | Root Shell、`iptables` 规则读写、会话与设备流量统计 |
| 🔨 **构建** | AGP + Kotlin，`compileSdk 36` / `minSdk 26` |

---

## 🗂 项目结构

```text
app/src/main/
├── assets/portal/index.html          # 访客门户页面
├── assets/device_models.json        # 机型对照表（6000+ 条）
├── java/com/yuqi/portal/
│   ├── MainActivity.kt               # 应用入口与标签导航
│   ├── core/                         # 状态、热点探测、Root、设置存储
│   ├── firewall/                     # iptables 访问控制
│   ├── monitor/                      # 设备监测与流量统计
│   ├── server/                       # 门户 HTTP / DNS 服务
│   ├── service/                      # 前台服务
│   ├── session/                      # 认证会话管理
│   ├── ui/                           # 仪表盘 / 设备 / 设置 与主题
│   └── util/                         # 格式化工具、机型识别
└── res/                              # 资源与主题
```

---

## 🛠 本地构建

环境要求：JDK 17、Android SDK（`compileSdk 36`）。

```bash
# 构建 Debug 包
./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

> 💡 `app/build.gradle.kts` 将构建输出目录固定到纯 ASCII 路径（`C:/yq-build/app`），用于规避工程目录含中文时 Gradle 测试 worker 的编码问题，不影响源码与构建行为。

---

## ❓ 常见问题

<details open>
<summary><b>必须 Root 吗？</b></summary>
<br>
不是必须。未 Root 时应用进入受限模式：无法自动弹出认证页和自动拦截，但访客手动访问门户地址仍可完成认证。
</details>

<details>
<summary><b>访客已连接热点，为什么设备列表里看不到？</b></summary>
<br>
设备发现同时使用「系统共享状态 → 门户请求来源 → ARP 邻居 → DHCP 租约」四条通道，只要访客打开过门户页面就会立即进入列表。若仍看不到，请确认已授予 root，并在仪表盘查看「门户自检」中的热点与准入状态。
</details>

<details>
<summary><b>访客连上热点却一直没有弹出认证页？</b></summary>
<br>
按以下顺序排查：

1. 确认已授予 root，仪表盘「80 端口劫持」显示 REDIRECT / DNAT 已生效；
2. 确认设置中「DNS 引导」为开启（v1.0.2 新增），上游没有网络时也能触发登录提示；
3. 让访客关闭手机上的「私有 DNS」或 VPN 后重新连接热点；
4. 仍不弹窗时，让访客在浏览器手动打开仪表盘上显示的门户地址（`http://网关IP:8080/portal`）；
5. 部分系统默认关闭了「登录网络」通知，需在 Wi-Fi 设置中手动点击该热点。
</details>

<details>
<summary><b>为什么删除了设备，它又出现了？</b></summary>
<br>
v1.0.2 修复了该问题：移除设备会删除会话与授权，并在设备保持在线期间持续隐藏；只有设备真正断线、或重新打开门户发起认证后才会再次出现。
</details>

<details>
<summary><b>设备页的时间是什么？</b></summary>
<br>
显示设备的接入时间（月-日 时:分:秒）与本次连续在线时长；离线设备显示最后在线时间。
</details>

<details>
<summary><b>设备名为什么显示成「小明 · iPhone」或「小明 · 小米 15 Pro」？</b></summary>
<br>
前半部分是访客在门户里填写的昵称（可随意填写），后半部分是浏览器 UA 识别出的设备型号。内置了 6000 多条机型对照表，Android 的型号代号会自动转换成市场名称；英文品牌前缀（Xiaomi / Redmi / OnePlus 等）统一显示为中文。表里没有的新机型仍会原样显示代号。iOS 的 Safari UA 不含具体机型，只能识别到 iPhone / iPad，无法区分 16 Pro 这类具体型号。
</details>

<details>
<summary><b>密码正确、页面也提示登录成功，但系统仍提示「无法连接该网络」 / 连上却上不了网？</b></summary>
<br>
已做三处修复：认证成功后立即写入放行规则（不再等 2 秒轮询）；放行规则直接插到 `PREROUTING` / `FORWARD` 首位，避免被厂商自定义链顺序挡住；DNS 应答 TTL 改为 0，登录后不会继续沿用「域名 → 网关」的缓存。

若仍出现，按顺序检查：仪表盘「准入规则」是否已生效 → 访客是否开着私有 DNS / VPN → 本机蜂窝数据是否真的能上网（热点只是共享本机网络，本机没网时访客也无法上网）→ 点「一键诊断」看日志。
</details>

<details>
<summary><b>忘记上网密码怎么办？</b></summary>
<br>
可在「设置 → 上网密码」重新设置；未修改过时为默认密码 `12345678`。
</details>

<details>
<summary><b>机型名称数据从哪里来？</b></summary>
<br>
内置的 6000+ 条代号对照整理自公开机型汇总 [KHwang9883/MobileModels](https://github.com/KHwang9883/MobileModels)，仅用于把 UA 里的代号显示成市场名称，不联网、不上传设备信息。
</details>

<details>
<summary><b>支持哪些设备？</b></summary>
<br>
运行 Android 8.0 及以上、可开启个人热点的手机；Android 10–17 已重点适配设备名称识别。
</details>

---

## 🆕 更新记录

| 版本 | 亮点 | 说明 |
| :--- | :--- | :--- |
| **v1.0.3** | 🚀 稳定与体验 | 在线设备为 0 时实时速率曲线归零不再浮动；门户页面升级（打开即显示表单、长内容防裁切、成功页显示昵称与机型）；设置页新增直达 GitHub 仓库入口；防火墙规则改为单次批量安装，修复启动门户卡顿与加载慢；设备卡片改为两行标题，修复长名称被截断；补齐 Android 10–17 机型库并统一中文品牌名 |
| **v1.0.2** | 🔀 门户触发与放行 | 门户页面与输入体验重做；设备页新增接入时间与在线时长；修复设备无法移除；80 端口改用 REDIRECT 劫持并新增 DNS 引导，修复不弹认证页 / 设备不显示；内置 6000+ 机型对照；认证后立即放行并优化 443/QUIC 拒绝策略 |
| **v1.0.1** | 🛡 稳定与安全 | 稳定性与安全加固，设置页新增版本与更新说明 |
| **v1.0.0** | 🎉 首个版本 | 热点门户、准入审批、流量监控与访问控制 |

---

## ⬇ 下载

| 版本 | 安装包 | 状态 |
| :--- | :--- | :--- |
| **v1.0.3** | `Yuqi-Portal-v1.0.3.apk` | 🟢 最新 |
| v1.0.2 | `Yuqi-Portal-v1.0.2.apk` | 🟡 历史 |
| v1.0.1 | `Yuqi-Portal-v1.0.1.apk` | 🟡 历史 |
| v1.0.0 | `Yuqi-Portal-v1.0.0.apk` | 🟡 历史 |

<div align="center">

**[⬇ 前往 Releases 下载最新版](https://github.com/H-9W/Data/releases/latest)**

</div>

---

<div align="center">

如果这个项目对你有帮助，欢迎 ⭐ Star 支持。

</div>
