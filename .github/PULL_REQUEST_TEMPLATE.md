## 改动内容

<!-- 一句话说明这个 PR 做了什么，以及为什么 -->

## 关联 Issue

<!-- Fixes #123 -->

## 改动类型

- [ ] 功能（feat）
- [ ] 修复（fix）
- [ ] 性能 / 流畅度（perf）
- [ ] 重构（refactor）
- [ ] 文档 / 构建 / CI（docs / build / ci）

## 自检

- [ ] `./gradlew :app:assembleRelease :app:testDebugUnitTest` 通过
- [ ] `./gradlew :app:lintDebug` 无新增 error
- [ ] 新增的外部命令调用不在主线程、不在状态锁内
- [ ] 涉及访客可控文本（昵称、设备名、域名、UA）时已清洗并转义
- [ ] 涉及界面时附真机截图；涉及 `iptables` / DNS 时说明验证与回退方式
- [ ] 若为发版 PR：README 的「版本记录」「下载」两张表只做了追加，未改写旧行

## 备注

<!-- 已知问题、兼容性影响、后续计划 -->
