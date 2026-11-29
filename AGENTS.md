# AGENTS.md — 项目协作约定

> 给在本仓库工作的 AI / 协作者的硬约束。项目的"活文档"是 `开发交接说明.md` 与 `启动流程详解.md`，随代码同步演进。

## 0. 先分析，确认后再动手（硬约定）

- 用户每提一个需求，**必须先给出分析**：现状是什么、根因是什么、有哪几种方案、各自代价与推荐哪一个。**不得直接改代码。**
- 只有用户明确回复"改吧 / 做吧 / 按 X 方案"之后，才能开始修改代码。
- 分析阶段只读取与查证（`Read` / `Grep` / 日志），不做任何写操作、不建文件、不改配置。
- 若需求含糊到无法分析，先提问澄清，不要靠猜测开工。

## 1. 提交 / 推送必须同步更新文档（硬约定）

- 动了 **玻璃 / 亮度自适应** 相关代码（`LiquidGlassStyle.kt`、`LiquidCard.kt`、`GlassPlaygroundPage.kt`、`MainActivity.kt` 的 tuning / 自适应部分）→ **必须同时更新 `开发交接说明.md` 的 §6.2.1**，并在其「附：版本与变更记录」补一条。
- 动了 **启动链路**（`MainActivity` / `AppBackground` / `BackdropLuminance` 等首帧与亮度图相关）→ 更新 `启动流程详解.md` 对应阶段。
- 改了 **用户可见特性 / 可调参数 / 默认值** → 更新 `README.md` 功能特性。
- **文档与代码必须放在同一个提交里推送。** 禁止"先推代码、事后单独补文档"（2026-11-29 已因此返工一次）。
- 提交前自检：`git status` 里若只有源码改动、没有对应文档改动，**先补文档再提交**。

## 2. 构建与真机（给 AI 的操作要点）

- 用本机 Android Studio 的 JBR 构建：`JAVA_HOME='C:\Program Files\Android\Android Studio\jbr' ./gradlew.bat ...`（默认 JDK 过高会失败）。
- `app/build.gradle.kts` 常被外部格式化工具"touch"，`edit` 前先重读；若 `git diff` 为空，说明只是时间戳变化、内容与 HEAD 一致，可放心改。
- 真机覆盖安装用临时 `.debug2` 后缀（与设备上旧包共存、保数据），装完 `git checkout -- app/build.gradle.kts` 还原，别把后缀残留在仓库里。