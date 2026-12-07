# 参与开发

感谢关注「域启热点门户」。这个项目是一个单机运行的 Android 热点准入客户端，改动前建议先读完下面的约定，能省不少来回。

## 环境准备

| 项目 | 版本 |
| --- | --- |
| JDK | 17（`org.gradle.java.home` 已在 `gradle.properties` 指向本机 JDK 17，CI 里用命令行参数覆盖） |
| Android SDK | `compileSdk 36`，需安装 Build-Tools 36 与 Platform 36 |
| Gradle | 随仓库的 Wrapper（8.14.3），无需单独安装 |

构建与测试：

```bash
./gradlew :app:assembleDebug          # 构建 Debug 包
./gradlew :app:testDebugUnitTest      # 单元测试（当前 83 条 / 15 套）
./gradlew :app:lintDebug              # Android Lint（当前 0 error）

# Windows
gradlew.bat :app:assembleDebug
```

更细的构建说明、产物路径与签名约定见 [docs/building.md](docs/building.md)，架构与线程模型见 [docs/architecture.md](docs/architecture.md)。

## 仓库结构

```text
app/                 应用模块（Kotlin + Compose）
docs/                架构、构建说明与截图
tools/               版本号递增、README 更新、机型库生成等辅助脚本
.github/             CI、Issue / PR 模板与依赖更新
```

## 代码约定

- 只在 `app/src/main/java/com/yuqi/portal/` 下的 `core` / `monitor` / `server` / `session` / `firewall` / `service` / `ui` / `util` / `widget` 目录内新增文件，避免平铺新包。
- 状态一律经 `PortalController` 汇总成不可变的 `UiState` 快照；界面只订阅自己需要的切片，不要在 Composable 里直接读服务内部字段。
- 采样类逻辑（`su`、`iptables`、`ip neigh`、`dumpsys`）必须落在 IO 或专用线程，禁止在主线程或状态锁内执行外部命令。
- 界面相关改动遵循 `ui/theme/` 的设计令牌（主色、深墨面板、圆角阶梯、字号、等宽数字），页面里不写死颜色 / 圆角 / 字号；页头、板块、指标块、字标头像分别用 `PageHeader`、`PanelHeader`、`MetricTile`、`Monogram`，需要新组件时先看 `ui/components/` 里是否已有现成实现。设计系统说明见 [docs/architecture.md](docs/architecture.md#界面设计系统)。
- 面向访客的字符串（昵称、设备名、域名、UA 摘要）展示前要清洗并转义；门户响应新增或修改内容时，保持 CSP 头不变。
- 新增第三方依赖前先讨论：当前刻意压着依赖数量，图表、JSON 解析都是自绘 / 自研，APK 体积是硬指标。

## 提交与分支

- 分支：功能分支从 `main` 切出，命名 `feat/xxx`、`fix/xxx`；合并走 PR。
- 提交信息：`类型: 简述`（`feat` / `fix` / `perf` / `docs` / `build` / `test` / `ci` / `chore`），发布提交沿用历史格式 `发布 vX.Y.Z：同步最新源码`。
- 发版顺序：递增 `versionCode` / `versionName` → 更新 `README.md` 的版本记录与下载表（**逐条追加新行，不合并、不改写旧行**）→ 构建 `assembleRelease` → 打 `vX.Y.Z` 标签并上传 APK 到 Release。

## PR 检查清单

- [ ] `./gradlew :app:assembleRelease :app:testDebugUnitTest` 通过
- [ ] `./gradlew :app:lintDebug` 无新增 error
- [ ] 涉及界面时附真机截图；涉及 `iptables` / DNS 时说明验证方式与回退路径
- [ ] README 的「版本记录」「下载」两张表只做了追加
