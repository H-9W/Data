# 架构说明

应用是**单 Activity + 状态流 + 前台服务**结构：所有系统能力（`iptables`、DNS、设备发现、采样）由前台服务驱动，界面只订阅状态切片，不做任何外部命令。

```mermaid
flowchart TB
    UI[Compose 界面<br/>实时 / 权限 / 设置] -->|意图| C[PortalController]
    C -->|StateFlow 快照| UI
    C --> S[PortalService 前台服务]
    S --> M[ClientMonitor 采样循环]
    S --> H[PortalServer HTTP 门户]
    S --> D[PortalDnsServer DNS 引导]
    S --> F[FirewallGate iptables]
    S --> SESS[SessionManager / LoginGuard]
    M --> F
    M --> A[DeviceActivityStore 访问记录]
    C --> ST[SettingsStore]
```

## 分层与职责

| 目录 | 职责 | 关键类型 |
| --- | --- | --- |
| `core/` | 状态快照、热点探测、Shell 抽象、设置存储、门户载荷 | `PortalController`、`UiState`、`SettingsStore`、`ShellExec`（Root / Shizuku）、`PortalPayloads`、`SelfIpProvider` |
| `firewall/` | 准入与劫持规则的批量下发与回收 | `FirewallGate` |
| `monitor/` | 采样、设备发现、流量计数、DNS 访问记录 | `ClientMonitor`、`IptablesParser`、`DeviceActivityStore`、`SpeedCalculator` |
| `server/` | 访客门户 HTTP、DNS 应答与上游转发 | `HttpServer`、`PortalServer`、`PortalDnsServer` |
| `session/` | 认证会话与登录限流 | `SessionManager`、`LoginGuard` |
| `service/` | 前台服务、常驻通知、Shizuku 用户服务 | `PortalService`、`AlertNotifier` |
| `ui/` | 三个主页面、二级页、设计系统与公共组件 | `DashboardScreen`、`DevicesScreen`、`SettingsScreen`、`ExportPage`、`AboutPage`、`theme/` |
| `util/` | 格式化、应用识别、UA 解析、PC 名查询、导出、哈希、JSON | `AppResolver`、`DeviceUa`、`PcNameResolver`、`DataExport`、`PasswordHash`、`Json`、`CrashLog` |
| `widget/` | 桌面小组件（RemoteViews） | `PortalWidgetProvider` |

## 线程模型

外部命令和网络 IO 都不允许落在主线程，也不允许在状态锁内执行。

| 执行面 | 配置 | 说明 |
| --- | --- | --- |
| Root 常驻会话 | 2–4 个（设置可选） | 空闲会话分发命令；`ip neigh` / `dumpsys tethering` / DHCP 租约可并行 |
| 门户 HTTP | 8 工作线程 + 32 排队位 | 有界池，队列满直接断开，避免扫描器堆出上百线程 |
| DNS 上游转发 | 4 线程 + 32 队列 | 接收循环只做分包与门户应答，上游超时不阻塞其他设备 |
| 采样循环 | 协程，1/2/3/5 秒（设置可选） | 门户未运行且无在线设备时降频到 `maxOf(间隔, 3.5s)` |
| 导出与写盘 | IO 调度器 | 报告生成全程 `runCatching`，失败只回写结果卡 |

## 状态流

- `PortalController` 汇总每轮采样结果，生成不可变的 `UiState` 快照，经 `StateFlow` 下发。
- 写入前用 `UiState.sameContentAs` 比较（忽略采样时间戳与每台设备的 `lastSeen`），内容一致就保持原对象，Compose 不会被无意义刷新唤醒。
- 三个主页面各订阅自己的切片，未变化的卡片与列表项跳过重组；图表只在数据变化时重绘。

## 界面设计系统

1.5.5 起界面统一到一套「墨玉」版式：深墨面板 + 编号格栅，颜色、圆角、字号只从主题里取。

| 维度 | 取值 | 定义位置 |
| --- | --- | --- |
| 主色 | 浅色 `#0B6B5B`，深色 `#62E2C6` | `ui/theme/Color.kt` |
| 深墨面板 | `#10201C` / `#16241F`（浅色模式下也是深色） | `ui/theme/Color.kt` |
| 背景 | `#F3F5F3` / `#080D0C` | `ui/theme/Color.kt` |
| 圆角阶梯 | 9 / 13 / 18 / 22 / 28 | `ui/theme/Theme.kt` |
| 字号 | `headlineLarge` 26sp、`bodyLarge` 14sp、`labelSmall` 10sp（字距 0.9sp） | `ui/theme/Type.kt` |
| 等宽字体 | `monoFamily`，用于 01–04 板块编号 | `ui/theme/Type.kt` |

公共组件放在 `ui/components/`：

| 组件 | 用途 |
| --- | --- |
| `PageHeader` | 编号 + 细横线 + kicker 的页头索引 |
| `SignalPanel` / `PanelHeader(index)` | 深墨信号板与带编号的板块头 |
| `MetricTile` | 2×2 / 三格指标块 |
| `Monogram` | 按设备名哈希取色的字标头像 |
| `CheckChip` / `SectionTitle` | 状态胶囊、带竖线锚点的小节标题 |

约定：新页面只用这些令牌与组件，不在页面里写死颜色、圆角或字号；时段与流量等数字一律等宽显示，避免跳动。

## 准入链路

1. 探测热点网卡与网关，启动 HTTP 门户与 DNS 应答器；
2. 未认证设备的 80 端口请求 `REDIRECT` 到门户，探测域名由内置 DNS 应答网关地址（TTL 0，登录后不残留缓存）；
3. 访客提交申请或输入共享密码，`LoginGuard` 做窗口限流；
4. 批准后规则插到 `PREROUTING` / `FORWARD` 首位，DNS 与 80 端口劫持同时失效；
5. 会话、接入时间、流量由采样循环持续更新，可随时断开或移除。

## 数据落盘

| 数据 | 位置 | 备份 |
| --- | --- | --- |
| 设置、已放行设备、别名、密码派生值 | `SharedPreferences` | 排除（`allowBackup=false` + `dataExtractionRules`） |
| 运行日志、上次闪退栈 | 应用私有 `files/` | 排除 |
| 导出报告 | Android 10+ `MediaStore`「下载/域启」；10 以下私有目录 + `FileProvider` | 不涉及 |
| 内置机型库 / 域名特征库 | `assets/device_models.json` 等只读资源 | 打包在 APK 内 |

全部数据留在本机，不上传、不联网同步。

## 技术栈

| 分类 | 选型 |
| --- | --- |
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3（Compose BOM 2024.12.01） |
| 架构 | 单 Activity + Controller 状态流（`StateFlow`）+ 前台服务 |
| 网络 | 内置轻量 HTTP 门户服务，热点网卡与网关探测 |
| 系统能力 | Root Shell、`iptables` 规则读写、会话与设备流量统计、NetBIOS 名称查询（UDP 137，800ms 超时） |
| 数据与导出 | 单文件 HTML 报告：Android 10+ 走 `MediaStore` 写入「下载/域启」，10 以下经 `FileProvider` 授权分享；报告可在应用内 WebView 只读预览 |
| 桌面小组件 | App Widget（RemoteViews）展示运行状态、已连设备数与上下行速率，随服务状态推送刷新 |
| 构建 | AGP 8.10.0 + Kotlin 2.0.21，`compileSdk 36` / `minSdk 26` |

## 项目结构

```text
app/src/main/
├── assets/
│   ├── portal/index.html             # 访客门户页面（手机单列 / PC 宽屏两套布局）
│   └── device_models.json            # 内置机型对照表（约 9300 条）
├── java/com/yuqi/portal/
│   ├── MainActivity.kt               # 应用入口与标签导航
│   ├── core/                         # 状态、热点探测、Root / Shizuku、设置存储
│   ├── firewall/                     # iptables 访问控制
│   ├── monitor/                      # 设备监测、流量统计与访问记录
│   ├── server/                       # 门户 HTTP 服务、DNS 引导与解析统计
│   ├── service/                      # 前台服务
│   ├── session/                      # 认证会话与登录限流
│   ├── ui/                           # 实时 / 权限 / 设置、主题与图表组件
│   ├── util/                         # 格式化、应用识别、客户端识别、导出、哈希
│   └── widget/                       # 桌面小组件
├── res/                              # 资源、主题、小组件布局与 FileProvider 路径
└── test/java/com/yuqi/portal/        # JVM 单元测试（83 条 / 15 套）
```

## 辅助脚本

`tools/` 下是本机发版与文档维护用的脚本（版本号递增、README 追加、机型库生成、APK 校验），不属于 APK 运行时逻辑。
