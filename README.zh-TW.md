# Lab 管理系統 Android 端

[English](README.md) | [简体中文](README.zh-CN.md) | 繁體中文 | [日本語](README.ja.md)

Lab 管理系統 Android 端（`lab-management-system-android`）——一句話系統定位（待補）。

本倉為《（書稿資訊待補）》案例（待補）的可執行配套工程，是書稿程式碼塊的 **source of truth**。

## 快速開始

```bash
export PATH="/d/qiand-life/3-resources/8-ego/software/gradle-9.8.1/bin:$PATH"
export ANDROID_HOME="/d/qiand-life/3-resources/8-ego/software/android-sdk"
gradle test            # JVM 单测（无设备依赖）
gradle assembleDebug   # 构建 APK
```

> 依賴映象與 wrapper 紀律見 CLAUDE.md；禁倉內 gradlew 入門（全域性 gradle PATH）。

## 執行設定（應用內設定頁）

後端基址不走 env，應用首啟進**設定頁**手填（swift 倉 ConfigView 同構；缺失即攔，禁止預設值兜底，
suite-hard-rules §1）。lab 登入代理化無 clientId（REQ-2026-023）；SSO clientId/callBackScheme 設定歸 SSO 刀。

| 項 | dev 值 | 說明 |
| :--- | :--- | :--- |
| API 地址 | `http://10.0.2.2:5204`（模擬器內訪問宿主機）/ `http://localhost:5204`（宿主機直跑） | X04 aspnetcore 槽，後端切換歸 backend-config 切換器 |

## 功能特性

按特性分點描述核心功能（見 `docs/functions/function-tree.md`）。

## 技術棧

| 技術 | 版本 |
| :--- | :--- |
| Kotlin（AGP 9.4.1 內建）+ Jetpack Compose（BOM）+ Ktor Client（ktor-bom，生成區傳輸棧）+ kotlinx-serialization-json | 2.2.10 / 2026.09.00 / 3.6.0 / 1.11.0 |

> 依賴版本與 `version-lock.json` 的 `version_lock` 一致，不引入 lock 外的庫。

## 配套書籍及章節對映

| 章 | 主題 | 對應原始檔 |
| :--- | :--- | :--- |
| （待補） | | |

### 書一《Android 從入門到專案實踐》（卷4）

- 書稿定位：xr-know-021，第 25、26、27、28、29、34 章正文程式碼塊掛本倉 `source=` 錨點
- 配套版本：`v0.1.0-20261031`（registry 凍結 tag，程式碼以此為準）

| 章 | 章題 | 對應原始檔 |
| :--- | :--- | :--- |
| 25 | 與後端聯調實戰 | `app/src/main/kotlin/io/xr/lab/shared/api/AuthApi.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/ApiClient.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/RequestConfig.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/RefreshTokenRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CurrentUserSession.kt` |
| 26 | 案例一：專案立項與架構設計 | `app/src/main/kotlin/io/xr/lab/shared/models/LoginRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/LoginResponse.kt` + `app/src/main/kotlin/io/xr/harness/app/LoginWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AuthViewModel.kt` + `app/src/main/kotlin/io/xr/harness/app/EncryptedTokenStore.kt` + `app/src/main/kotlin/io/xr/harness/app/KeystoreTokenCipher.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/harness/core/SessionStore.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/app/EncryptedTokenStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` |
| 27 | 案例一：業務模組 CRUD | `app/src/main/kotlin/io/xr/lab/shared/api/ReceiptsApi.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptWire.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptFormViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDetailViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDeleteViewModel.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/SampleReceipt.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CreateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/UpdateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowHistoryEntry.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionRequest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` |
| 28 | 案例一：流程引擎 | `app/src/main/kotlin/io/xr/harness/ReportPhase.kt` + `app/src/main/kotlin/io/xr/harness/app/AssignWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AssignTaskViewModel.kt` + `app/src/main/kotlin/io/xr/harness/AssignmentScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/AssignTaskRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/DataEntryWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/DataEntryViewModel.kt` + `app/src/main/kotlin/io/xr/harness/DataEntryScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/TestRecordsSetVerdictRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportWire.kt` + `app/src/main/kotlin/io/xr/harness/ReportScreens.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportPreviewWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReportPreviewViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ReportPreviewScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowStatus.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionResult.kt` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AssignTaskViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` |
| 29 | 案例一：測試與交付 | `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/SampleExtViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/Fn.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/build.gradle.kts` + `gradle/libs.versions.toml` |
| 34 | 案例二：聯調驗收與生產釋出 | `app/build.gradle.kts` + `gradle/libs.versions.toml` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/src/test/kotlin/io/xr/harness/FnAnnotationSmokeTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` |
## 快速連結

- [CLAUDE.md](CLAUDE.md) — 開發約定與編碼規範
- [系統架構.md](docs/ARCHITECTURE.md) — 結構 / 邊界 / 資料流 / 決策
- [功能規格.md](docs/functions/function-tree.md) — 功能名稱、描述與驗收標準
- [未來開發計劃](PLAN.md) — 待辦與迭代方向
- [更新日誌](CHANGELOG.md) — 版本變更記錄
