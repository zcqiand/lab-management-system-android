# Lab 管理系统 Android 端

简体中文 | [繁體中文](README.zh-TW.md) | [English](README.en.md) | [日本語](README.ja.md)

Lab 管理系统 Android 端（`lab-management-system-android`）——一句话系统定位（待补）。

本仓为《（书稿信息待补）》案例（待补）的可运行配套工程，是书稿代码块的 **source of truth**。

## 快速开始

```bash
export PATH="/d/qiand-life/3-resources/8-ego/software/gradle-9.8.1/bin:$PATH"
export ANDROID_HOME="D:\qiand-life-resources\8-ego\softwarendroid-sdk"
gradle test            # JVM 单测（无设备依赖）
gradle assembleDebug   # 构建 APK
```

> 依赖镜像与 wrapper 纪律见 CLAUDE.md；禁仓内 gradlew 入门（全局 gradle PATH）。

## 运行配置（应用内配置页）

后端基址不走 env，应用首启进**配置页**手填（swift 仓 ConfigView 同构；缺失即拦，禁止默认值兜底，
suite-hard-rules §1）。lab 登录代理化无 clientId（REQ-2026-023）；SSO clientId/callBackScheme 配置归 SSO 刀。

| 项 | dev 值 | 说明 |
| :--- | :--- | :--- |
| API 地址 | `http://10.0.2.2:5204`（模拟器内访问宿主机）/ `http://localhost:5204`（宿主机直跑） | X04 aspnetcore 槽，后端切换归 backend-config 切换器 |

## 功能特性

按特性分点描述核心功能（见 `docs/functions/function-tree.md`）。

## 技术栈

| 技术 | 版本 |
| :--- | :--- |
| Kotlin（AGP 9.4.1 内置）+ Jetpack Compose（BOM）+ Ktor Client（ktor-bom，生成区传输栈）+ kotlinx-serialization-json | 2.2.10 / 2026.09.00 / 3.6.0 / 1.11.0 |

> 依赖版本与 `version-lock.json` 的 `version_lock` 一致，不引入 lock 外的库。

## 配套书籍及章节映射

| 章 | 主题 | 对应源文件 |
| :--- | :--- | :--- |
| （待补） | | |

### 书一《Android 从入门到项目实践》（卷4）

- 书稿定位：xr-know-021，第 25、26、27、28、29、34 章正文代码块挂本仓 `source=` 锚点
- 配套版本：`v0.1.0-20261031`（registry 冻结 tag，代码以此为准）

| 章 | 章题 | 对应源文件 |
| :--- | :--- | :--- |
| 25 | 与后端联调实战 | `app/src/main/kotlin/io/xr/lab/shared/api/AuthApi.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/ApiClient.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/RequestConfig.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/RefreshTokenRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CurrentUserSession.kt` |
| 26 | 案例一：项目立项与架构设计 | `app/src/main/kotlin/io/xr/lab/shared/models/LoginRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/LoginResponse.kt` + `app/src/main/kotlin/io/xr/harness/app/LoginWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AuthViewModel.kt` + `app/src/main/kotlin/io/xr/harness/app/EncryptedTokenStore.kt` + `app/src/main/kotlin/io/xr/harness/app/KeystoreTokenCipher.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/harness/core/SessionStore.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/app/EncryptedTokenStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` |
| 27 | 案例一：业务模块 CRUD | `app/src/main/kotlin/io/xr/lab/shared/api/ReceiptsApi.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptWire.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptFormViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDetailViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDeleteViewModel.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/SampleReceipt.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CreateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/UpdateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowHistoryEntry.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionRequest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` |
| 28 | 案例一：流程引擎 | `app/src/main/kotlin/io/xr/harness/ReportPhase.kt` + `app/src/main/kotlin/io/xr/harness/app/AssignWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AssignTaskViewModel.kt` + `app/src/main/kotlin/io/xr/harness/AssignmentScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/AssignTaskRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/DataEntryWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/DataEntryViewModel.kt` + `app/src/main/kotlin/io/xr/harness/DataEntryScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/TestRecordsSetVerdictRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportWire.kt` + `app/src/main/kotlin/io/xr/harness/ReportScreens.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportPreviewWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReportPreviewViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ReportPreviewScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowStatus.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionResult.kt` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AssignTaskViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` |
| 29 | 案例一：测试与交付 | `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/SampleExtViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/Fn.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/build.gradle.kts` + `gradle/libs.versions.toml` |
| 34 | 案例二：联调验收与生产发布 | `app/build.gradle.kts` + `gradle/libs.versions.toml` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/src/test/kotlin/io/xr/harness/FnAnnotationSmokeTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` |
## 快速链接

- [CLAUDE.md](CLAUDE.md) — 开发约定与编码规范
- [系统架构.md](docs/ARCHITECTURE.md) — 结构 / 边界 / 数据流 / 决策
- [功能规格.md](docs/functions/function-tree.md) — 功能名称、描述与验收标准
- [未来开发计划](PLAN.md) — 待办与迭代方向
- [更新日志](CHANGELOG.md) — 版本变更记录
