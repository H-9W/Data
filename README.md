<div align="center">

# 域启热点门户

**把手机热点变成可管理、可审计的访客网络入口**

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.1-0F766E)

[![Release](https://img.shields.io/github/v/release/H-9W/Data?color=0F766E&label=release)](https://github.com/H-9W/Data/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/H-9W/Data/total?color=0F766E)](https://github.com/H-9W/Data/releases)
[![Stars](https://img.shields.io/github/stars/H-9W/Data?color=0F766E)](https://github.com/H-9W/Data/stargazers)
[![Last commit](https://img.shields.io/github/last-commit/H-9W/Data?color=0F766E)](https://github.com/H-9W/Data/commits/main)

**[⬇ 下载最新版 APK](https://github.com/H-9W/Data/releases/latest)** ｜ [功能特性](#功能特性) ｜ [激活方式](#激活方式root--shizuku) ｜ [工作原理](#工作原理) ｜ [快速上手](#快速上手) ｜ [常见问题](#常见问题) ｜ [更新记录](#更新记录)

</div>

---

## 简介

**域启热点门户** 是一款运行在 Android 手机上的热点准入应用。开启手机热点后，应用会在网关上启动本地 HTTP 门户服务，访客连接热点时会被引导到认证页面，只有经过你批准后才能真正访问网络。

在准入控制之外，它还提供实时流量监控、设备管理与基于 `iptables` 的访问控制，适合小型办公、工作室、门店、出租屋等需要「可控访客网络」的场景。

<table>
  <tr>
    <td align="center" width="50%"><b>🪶 轻量</b><br><sub>单机运行，不依赖云端服务，数据全部保存在本机</sub></td>
    <td align="center" width="50%"><b>🎛 可控</b><br><sub>谁可以上网、能上网多久，全部由你决定</sub></td>
  </tr>
  <tr>
    <td align="center" width="50%"><b>📊 透明</b><br><sub>在线设备、实时速率、累计流量一目了然</sub></td>
    <td align="center" width="50%"><b>🛡 安全</b><br><sub>参数白名单校验、请求大小限制、规则批量安装</sub></td>
  </tr>
</table>

---

## 界面预览

<div align="center">
  <img src="docs/screenshots/settings.png" width="280" alt="设置页面">
  <p><sub>设置页面：版本信息、激活方式、上网密码与网卡 / 网关覆盖</sub></p>
</div>

| 标签 | 主要能力 |
| :--- | :--- |
| 🖥 **仪表盘** | 热点状态、在线设备数、实时速率、累计流量与流量曲线，一键启停门户、复制门户地址、门户自检 |
| 📟 **设备** | 在线设备列表与待处理申请，批准、拒绝、重命名、断开或彻底移除设备 |
| ⚙️ **设置** | 激活方式切换、认证模式、上网密码、网卡 / 网关覆盖、运行日志与更新说明 |

---

## 功能特性

### 🚪 准入与安全

| 能力 | 说明 |
| :--- | :--- |
| **准入审批** | 访客打开门户提交申请，主界面一键批准或拒绝，未授权设备无法上网 |
| **共享密码** | 访客输入密码即放行，管理端无需二次确认 |
| **访问控制** | 基于 `iptables` 的放行与拦截规则，80 端口优先使用 REDIRECT 劫持 |
| **门户触发** | 内置 DNS 应答器引导未认证设备解析探测域名，稳定触发「登录网络」提示 |
| **安全加固** | 网卡名 / 网关参数执行前白名单校验；门户服务限制请求体与请求头大小 |

### 📡 监控与设备

| 能力 | 说明 |
| :--- | :--- |
| **热点感知** | 自动识别热点网卡与网关地址，优先信任系统共享状态，异常时可手动覆盖 |
| **设备发现** | 系统共享状态 → 门户请求来源 → ARP 邻居 → DHCP 租约，四条通道互补 |
| **设备识别** | 设备名显示为「昵称 · 机型」，内置 9300+ 条代号对照，自动转中文市场名称 |
| **流量监控** | 实时上下行速率、累计流量，全网与单设备的双曲线图表（MPAndroidChart） |
| **新设备提醒** | 审批模式下应用内弹窗 + 高优先级通知，设备页同步高亮待审批项 |

### 🧭 体验与运维

| 能力 | 说明 |
| :--- | :--- |
| **双激活方式** | Root 与 Shizuku 一键切换：Root 完整可用，Shizuku 以 shell 身份只读、无需 root |
| **门户自检** | 仪表盘展示热点、HTTP 门户、80 端口劫持、准入规则与 DNS 引导状态，一键诊断 |
| **门户页面** | 响应式 Web 门户，含连接须知、常见问题、断网提示与连接信息面板 |
| **运行日志** | 支持按级别筛选、复制、清空并自动去重 |
| **明暗主题** | Material 3 设计体系，动态配色并跟随系统深色模式 |

---

## 激活方式（Root / Shizuku）

| 方式 | 具备能力 | 限制 |
| :--- | :--- | :--- |
| 🔑 **Root** | 改写 `iptables`：准入拦截、80 端口劫持、按设备流量统计，全部可用 | 需要 Magisk / KernelSU 授权一次 |
| 🧩 **Shizuku** | 以 shell 身份执行 `ip neigh`、`dumpsys tethering`、`ip addr` 等读取命令；无需 root、无需每次授权 | `iptables` 写入需要 `CAP_NET_ADMIN`，因此该模式不做准入拦截，门户与设备列表照常 |

> Shizuku 模式适合「只想看谁连着热点、把门户当登录页」的场景；需要真正拦住未认证设备时请切换到 Root。

---

## 工作原理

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

```mermaid
sequenceDiagram
    autonumber
    participant U as 访客设备
    participant W as 热点网关
    participant P as 门户服务
    participant M as 管理端 App
    participant F as iptables

    U->>W: 连接热点
    W->>P: 80 端口请求被重定向
    P-->>U: 返回认证页面
    U->>P: 提交申请 / 输入密码
    alt 共享密码模式
        P->>F: 校验通过立即放行
    else 管理员审批模式
        P->>M: 推送新设备提醒
        M-->>P: 批准 / 拒绝
        P->>F: 批准后写入放行规则
    end
    F-->>U: 正常访问网络
```

**处理流程：**

1. 启动后探测热点网卡与网关地址，拉起门户 HTTP 服务与 DNS 应答器；
2. 未认证设备的 80 端口请求被 REDIRECT 到门户，DNS 查询由内置应答器回答网关地址，系统据此判定「需要登录网络」；
3. 访客打开门户页面，提交接入申请或输入共享密码；
4. 在手机端批准后，应用通过 `iptables` 放行该设备，其 DNS 与 80 端口劫持同时失效；
5. 会话、接入时间与流量由应用持续统计，可随时断开或彻底移除设备。

---

## 快速上手

```mermaid
flowchart LR
    A[1️⃣ 安装并开启热点]:::step --> B[2️⃣ 选择激活方式]:::step --> C[3️⃣ 启动门户]:::step --> D[4️⃣ 访客连接并认证]:::step --> E[5️⃣ 批准后正常上网 🎉]:::step
    classDef step fill:#ecfeff,stroke:#06b6d4,color:#155e75;
```

1. 安装并打开应用，在系统设置中开启「个人热点」；
2. 在设置页选择 **Root** 或 **Shizuku** 激活方式；
3. 回到应用点击「启动门户」，页面会显示门户地址；
4. 访客连接热点后，在认证页面提交申请或输入上网密码；
5. 在「设备」页批准申请（共享密码模式无需此步），对方即可正常上网。

> 💡 默认上网密码为 `12345678`，请在「设置 → 上网密码」中及时修改。

---

## 运行要求

| 项目 | 要求 |
| :--- | :--- |
| 🤖 **系统版本** | Android 8.0（API 26）及以上 |
| 📶 **热点** | 需在系统设置中开启个人热点 |
| 🔑 **特权** | Root（完整功能）或 Shizuku（只读与门户，不做拦截），二者选其一 |

---

## 技术栈

| 分类 | 选型 |
| :--- | :--- |
| 🧠 **语言** | Kotlin |
| 🎨 **UI** | Jetpack Compose + Material 3（Compose BOM 2024.12.01） |
| 📈 **图表** | [MPAndroidChart](https://github.com/PhilJay/MPAndroidChart) 的 Compose 封装 |
| 🔐 **特权通道** | Root Shell、[Shizuku](https://shizuku.rikka.app/) UserService + AIDL |
| 🌐 **网络** | 内置轻量 HTTP 门户服务与 DNS 应答器 |
| 🏛 **架构** | 单 Activity + Controller 状态流（`StateFlow`）+ 前台服务 |
| 🔨 **构建** | AGP + Kotlin，`compileSdk 36` / `minSdk 26`，R8 + 资源压缩 |

---

## 项目结构

```text
app/src/main/
├── assets/
│   ├── portal/index.html             # 访客门户页面
│   └── device_models.json            # 机型对照表（9300+ 条）
├── java/com/yuqi/portal/
│   ├── MainActivity.kt               # 应用入口与标签导航
│   ├── core/                         # 状态、热点探测、Root / Shizuku Shell
│   ├── firewall/                     # iptables 访问控制
│   ├── monitor/                      # 设备监测与流量统计
│   ├── server/                       # 门户 HTTP / DNS 服务
│   ├── service/                      # 前台服务、设备提醒、Shizuku 用户服务
│   ├── session/                      # 认证会话管理
│   ├── ui/                           # 页面、图表组件与主题
│   └── util/                         # 格式化工具、机型识别
└── res/                              # 资源与主题
app/libs/                             # MPAndroidChart、Shizuku 依赖
tools/                                # 机型库构建脚本
```

---

## 本地构建

环境要求：JDK 17、Android SDK（`compileSdk 36`）。

```bash
# 构建 Debug 包
./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

> 💡 `app/build.gradle.kts` 将构建输出目录固定到纯 ASCII 路径（`C:/yq-build/app`），用于规避工程目录含中文时 Gradle 测试 worker 的编码问题，不影响源码与构建行为。

---

## 常见问题

<details open>
<summary><b>Q：必须 Root 吗？</b></summary>

不是必须。也可以使用 Shizuku 激活：以 shell 身份读取设备与热点信息，无需 root。但 `iptables` 写入需要 root 权限，若需要自动拦截未认证设备，请使用 Root。
</details>

<details>
<summary><b>Q：访客已连接热点，为什么设备列表里看不到？</b></summary>

设备发现同时使用「系统共享状态 → 门户请求来源 → ARP 邻居 → DHCP 租约」四条通道，只要访客打开过门户页面就会立即进入列表。若仍看不到，请确认激活方式已授权，并在仪表盘查看「门户自检」中的热点与准入状态。
</details>

<details>
<summary><b>Q：访客连上热点却一直没有弹出认证页？</b></summary>

按以下顺序排查：

1. 确认已激活 Root，仪表盘「80 端口劫持」显示 REDIRECT / DNAT 已生效；
2. 确认设置中「DNS 引导」为开启，上游没有网络时也能触发登录提示；
3. 让访客关闭手机上的「私有 DNS」或 VPN 后重新连接热点；
4. 仍不弹窗时，让访客在浏览器手动打开仪表盘上显示的门户地址（`http://网关IP:8080/portal`）；
5. 部分系统默认关闭了「登录网络」通知，需在 Wi-Fi 设置中手动点击该热点。
</details>

<details>
<summary><b>Q：为什么删除了设备，它又出现了？</b></summary>

移除设备会删除会话与授权，并在设备保持在线期间持续隐藏；只有设备真正断线、或重新打开门户发起认证后才会再次出现。
</details>

<details>
<summary><b>Q：设备页的时间是什么？</b></summary>

显示设备的接入时间（月-日 时:分:秒）与本次连续在线时长；离线设备显示最后在线时间。
</details>

<details>
<summary><b>Q：设备名为什么显示成「小明 · iPhone」或「小明 · 小米 15 Pro」？</b></summary>

前半部分是访客在门户里填写的昵称（可随意填写），后半部分是浏览器 UA 识别出的设备型号。内置约 9300 条机型对照表（覆盖 Android 10–17 及 2025–2026 新机），Android 的型号代号会自动转换成原厂中文名称（如 `2410DPN6CC` → 小米 15 Pro、`PLC110` → 一加 Ace 5 至尊版）。同时会剥掉 UA 里的品牌前缀、修复被错误解码的乱码主机名，并把 `Xiaomi 15` 这类英文写法翻译成中文品牌；查不到时只显示昵称，不会再出现乱码或代号。iOS 的 Safari UA 不含具体机型，只能识别到 iPhone / iPad。
</details>

<details>
<summary><b>Q：密码正确、页面也提示登录成功，但系统仍提示「无法连接该网络」 / 连上却上不了网？</b></summary>

认证成功后立即写入放行规则（不再等轮询）；放行规则直接插到 `PREROUTING` / `FORWARD` 首位，避免被厂商自定义链顺序挡住；DNS 应答 TTL 改为 0，登录后不会继续沿用「域名 → 网关」的缓存。

若仍出现，按顺序检查：仪表盘「准入规则」是否已生效 → 访客是否开着私有 DNS / VPN → 本机蜂窝数据是否真的能上网（热点只是共享本机网络）→ 点「一键诊断」看日志。
</details>

<details>
<summary><b>Q：忘记上网密码怎么办？</b></summary>

可在「设置 → 上网密码」重新设置；未修改过时为默认密码 `12345678`。
</details>

<details>
<summary><b>Q：机型名称数据从哪里来？</b></summary>

内置的 9300+ 条代号对照整理自公开机型汇总 [KHwang9883/MobileModels](https://github.com/KHwang9883/MobileModels)，仅用于把 UA 里的代号显示成市场名称，不联网、不上传设备信息。
</details>

<details>
<summary><b>Q：支持哪些设备？</b></summary>

运行 Android 8.0 及以上、可开启个人热点的手机；Android 10–17 已重点适配设备名称识别。
</details>

---

## 更新记录

| 版本 | 亮点 | 说明 |
| :--- | :--- | :--- |
| **v1.1** | 🚀 双引擎激活 | 新增 Root / Shizuku 两种激活方式，一键切换；共享密码登录即放行；修复 Shizuku 授权状态与切换异常；设备发现纳入 DNS 查询来源 IP；速率曲线升级为 MPAndroidChart 的 Compose 封装；DNS 引导支持 EDNS0 并强制 IPv4；R8 + 资源压缩，APK 从 16.6MB 降到 4MB 以内 |
| **v1.0.4** | 📱 机型库扩充 | 机型库扩到 9300+ 条，修复 2025–2026 新机显示代号或乱码；root 授权改为常驻 su 会话；设置页新增 GitHub 入口；维护操作升级；运行日志支持筛选复制；门户页面新增连接须知与常见问题 |
| **v1.0.3** | ⚡ 稳定性 | 设备为 0 时速率曲线归零；门户页面升级；防火墙规则单次批量安装；设备卡片两行标题；补齐 Android 10–17 机型库 |
| **v1.0.2** | 🔀 门户触发 | 门户页面与输入体验重做；设备页新增接入时间与在线时长；80 端口改用 REDIRECT 并新增 DNS 引导；认证后立即放行 |
| **v1.0.1** | 🛡 安全加固 | 稳定性与安全加固，设置页新增版本与更新说明 |
| **v1.0.0** | 🎉 首个版本 | 热点门户、准入审批、流量监控与访问控制 |

---

## 下载

| 版本 | 安装包 | 状态 |
| :--- | :--- | :--- |
| **v1.1** | `Yuqi-Portal-v1.1.apk` | 🟢 最新 |
| v1.0.3 | `Yuqi-Portal-v1.0.3.apk` | 🟡 历史 |
| v1.0.2 | `Yuqi-Portal-v1.0.2.apk` | 🟡 历史 |
| v1.0.1 | `Yuqi-Portal-v1.0.1.apk` | 🟡 历史 |
| v1.0.0 | `Yuqi-Portal-v1.0.0.apk` | 🟡 历史 |

<div align="center">

**[⬇ 前往 Releases 下载最新版](https://github.com/H-9W/Data/releases/latest)**

</div>

---

## 贡献与反馈

- 遇到问题或有功能建议，欢迎提交 [Issue](https://github.com/H-9W/Data/issues)
- 欢迎 Fork 后提交 Pull Request

---

## Star 趋势

<div align="center">
  <a href="https://star-history.com/#H-9W/Data&Date">
    <img src="https://api.star-history.com/svg?repos=H-9W/Data&type=Date" alt="Star History Chart" width="620">
  </a>
</div>

---

<div align="center">

如果这个项目对你有帮助，欢迎 ⭐ Star 支持。

</div>
