# Lab Management System — Android Client

English | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md)

The Android client of the Lab Management System (`lab-management-system-android`) — one-line system positioning (TBD).

This repo is the runnable companion project for the *book info TBD* case (TBD) and is the **source of truth** for the book's code blocks.

## Quick Start

```bash
export PATH="/d/qiand-life/3-resources/8-ego/software/gradle-9.8.1/bin:$PATH"
export ANDROID_HOME="/d/qiand-life/3-resources/8-ego/software/android-sdk"
gradle test            # JVM unit tests (no device dependency)
gradle assembleDebug   # build the APK
```

> Dependency mirrors and wrapper discipline are covered in CLAUDE.md; never onboard via the repo's gradlew (global gradle on PATH).

## Runtime Configuration (In-App Config Page)

The backend base URL does not come from env; on first launch the app opens the **config page** for manual entry (same structure as the swift repo's ConfigView; a missing value blocks startup, and default-value fallback is forbidden —
suite-hard-rules §1). The lab login is proxied and has no clientId (REQ-2026-023); SSO clientId/callBackScheme configuration belongs to the SSO slice.

| Item | dev value | Notes |
| :--- | :--- | :--- |
| API address | `http://10.0.2.2:5204` (host machine from inside the emulator) / `http://localhost:5204` (running directly on the host) | X04 aspnetcore slot; backend switching is handled by the backend-config switcher |

## Features

Core features are described point by point (see `docs/functions/function-tree.md`).

## Tech Stack

| Technology | Version |
| :--- | :--- |
| Kotlin (bundled with AGP 9.4.1) + Jetpack Compose (BOM) + Ktor Client (ktor-bom, transport stack for the generated area) + kotlinx-serialization-json | 2.2.10 / 2026.09.00 / 3.6.0 / 1.11.0 |

> Dependency versions match `version_lock` in `version-lock.json`; no libraries outside the lock.

## Companion Books and Chapter Mapping

| Chapter | Topic | Corresponding Source Files |
| :--- | :--- | :--- |
| (TBD) | | |

### Book 1: *Android: From Basics to Real-World Projects* (Volume 4)

- Book positioning: xr-know-021; code blocks in chapters 25, 26, 27, 28, 29 and 34 carry `source=` anchors into this repo
- Companion version: `v0.1.0-20261031` (registry-frozen tag; the code at that tag is authoritative)

| Chapter | Chapter Title | Corresponding Source Files |
| :--- | :--- | :--- |
| 25 | Real-World Integration with the Backend | `app/src/main/kotlin/io/xr/lab/shared/api/AuthApi.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/ApiClient.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/RequestConfig.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/RefreshTokenRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CurrentUserSession.kt` |
| 26 | Case 1: Project Kickoff and Architecture Design | `app/src/main/kotlin/io/xr/lab/shared/models/LoginRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/LoginResponse.kt` + `app/src/main/kotlin/io/xr/harness/app/LoginWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AuthViewModel.kt` + `app/src/main/kotlin/io/xr/harness/app/EncryptedTokenStore.kt` + `app/src/main/kotlin/io/xr/harness/app/KeystoreTokenCipher.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/harness/core/SessionStore.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/app/EncryptedTokenStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` |
| 27 | Case 1: Business-Module CRUD | `app/src/main/kotlin/io/xr/lab/shared/api/ReceiptsApi.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptWire.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptFormViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDetailViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDeleteViewModel.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/SampleReceipt.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CreateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/UpdateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowHistoryEntry.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionRequest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` |
| 28 | Case 1: Workflow Engine | `app/src/main/kotlin/io/xr/harness/ReportPhase.kt` + `app/src/main/kotlin/io/xr/harness/app/AssignWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AssignTaskViewModel.kt` + `app/src/main/kotlin/io/xr/harness/AssignmentScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/AssignTaskRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/DataEntryWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/DataEntryViewModel.kt` + `app/src/main/kotlin/io/xr/harness/DataEntryScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/TestRecordsSetVerdictRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportWire.kt` + `app/src/main/kotlin/io/xr/harness/ReportScreens.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportPreviewWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReportPreviewViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ReportPreviewScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowStatus.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionResult.kt` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AssignTaskViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` |
| 29 | Case 1: Testing and Delivery | `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/SampleExtViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/Fn.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/build.gradle.kts` + `gradle/libs.versions.toml` |
| 34 | Case 2: Integration Acceptance and Production Release | `app/build.gradle.kts` + `gradle/libs.versions.toml` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/src/test/kotlin/io/xr/harness/FnAnnotationSmokeTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` |
## Quick Links

- [CLAUDE.md](CLAUDE.md) — development conventions and coding standards
- [System Architecture](docs/ARCHITECTURE.md) — structure / boundaries / data flow / decisions
- [Feature Spec](docs/functions/function-tree.md) — feature names, descriptions and acceptance criteria
- [Future Development Plan](PLAN.md) — todos and iteration direction
- [Changelog](CHANGELOG.md) — version change history
