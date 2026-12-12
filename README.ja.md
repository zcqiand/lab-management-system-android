# Lab管理システム Android版

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | 日本語

Lab管理システムのAndroidクライアント（`lab-management-system-android`）——システム位置づけの一文（未定）。

本リポジトリは『（書籍情報未定）』ケース（未定）の実行可能な連動プロジェクトであり、書籍コードブロックの **source of truth** です。

## クイックスタート

```bash
export PATH="/d/qiand-life/3-resources/8-ego/software/gradle-9.8.1/bin:$PATH"
export ANDROID_HOME="/d/qiand-life/3-resources/8-ego/software/android-sdk"
gradle test            # JVM 単体テスト（デバイス非依存）
gradle assembleDebug   # APK をビルド
```

> 依存ミラーとwrapper規律はCLAUDE.mdを参照。リポジトリ内gradlewでの導入は禁止（グローバルgradleをPATHで使用）。

## 実行時設定（アプリ内設定ページ）

バックエンドのベースURLはenvからは取らず、アプリ初回起動時に**設定ページ**で手入力します（swiftリポジトリのConfigViewと同構造。欠損時は即ブロック、デフォルト値フォールバックは禁止——
suite-hard-rules §1）。labログインはプロキシ化されclientIdなし（REQ-2026-023）。SSOのclientId/callBackScheme設定はSSOスライスの担当です。

| 項目 | dev値 | 説明 |
| :--- | :--- | :--- |
| APIアドレス | `http://10.0.2.2:5204`（エミュレータ内からホストマシンへ）/ `http://localhost:5204`（ホストで直接実行） | X04 aspnetcoreスロット。バックエンド切替はbackend-configスイッチャーが担当 |

## 機能特性

コア機能を機能ごとに分けて記述します（`docs/functions/function-tree.md` 参照）。

## 技術スタック

| 技術 | バージョン |
| :--- | :--- |
| Kotlin（AGP 9.4.1 内蔵）+ Jetpack Compose（BOM）+ Ktor Client（ktor-bom、生成領域のトランスポートスタック）+ kotlinx-serialization-json | 2.2.10 / 2026.09.00 / 3.6.0 / 1.11.0 |

> 依存バージョンは `version-lock.json` の `version_lock` と一致。lock外のライブラリは導入しません。

## 関連書籍と章マッピング

| 章 | テーマ | 対応ソースファイル |
| :--- | :--- | :--- |
| （未定） | | |

### 書籍1『Android 基礎から実プロジェクトまで』（巻4）

- 書稿ポジション：xr-know-021。第25・26・27・28・29・34章の本文コードブロックに本リポジトリの `source=` アンカーを付与
- 連動バージョン：`v0.1.0-20261031`（registry凍結タグ。コードはこれを正とする）

| 章 | 章題 | 対応ソースファイル |
| :--- | :--- | :--- |
| 25 | バックエンド結合実戦 | `app/src/main/kotlin/io/xr/lab/shared/api/AuthApi.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/ApiClient.kt` + `app/src/main/kotlin/io/xr/lab/shared/infrastructure/RequestConfig.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/RefreshTokenRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CurrentUserSession.kt` |
| 26 | ケース1：プロジェクト立ち上げとアーキテクチャ設計 | `app/src/main/kotlin/io/xr/lab/shared/models/LoginRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/LoginResponse.kt` + `app/src/main/kotlin/io/xr/harness/app/LoginWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AuthViewModel.kt` + `app/src/main/kotlin/io/xr/harness/app/EncryptedTokenStore.kt` + `app/src/main/kotlin/io/xr/harness/app/KeystoreTokenCipher.kt` + `app/src/main/kotlin/io/xr/harness/core/ApiGlue.kt` + `app/src/main/kotlin/io/xr/harness/core/SessionStore.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/app/EncryptedTokenStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` |
| 27 | ケース1：業務モジュールCRUD | `app/src/main/kotlin/io/xr/lab/shared/api/ReceiptsApi.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptWire.kt` + `app/src/main/kotlin/io/xr/harness/app/ReceiptScreens.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptsViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptFormViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDetailViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReceiptDeleteViewModel.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/SampleReceipt.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/CreateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/UpdateSampleReceiptRequest.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowHistoryEntry.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionRequest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` |
| 28 | ケース1：フローエンジン | `app/src/main/kotlin/io/xr/harness/ReportPhase.kt` + `app/src/main/kotlin/io/xr/harness/app/AssignWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/AssignTaskViewModel.kt` + `app/src/main/kotlin/io/xr/harness/AssignmentScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/AssignTaskRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/DataEntryWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/DataEntryViewModel.kt` + `app/src/main/kotlin/io/xr/harness/DataEntryScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/TestRecordsSetVerdictRequest.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportWire.kt` + `app/src/main/kotlin/io/xr/harness/ReportScreens.kt` + `app/src/main/kotlin/io/xr/harness/app/ReportPreviewWire.kt` + `app/src/main/kotlin/io/xr/harness/ui/ReportPreviewViewModel.kt` + `app/src/main/kotlin/io/xr/harness/ReportPreviewScreens.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowStatus.kt` + `app/src/main/kotlin/io/xr/lab/shared/models/FlowActionResult.kt` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AssignTaskViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` |
| 29 | ケース1：テストとデリバリー | `app/src/test/kotlin/io/xr/harness/ui/ReceiptsViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptFormViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDetailViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceiptDeleteViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/DataEntryViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/SampleExtViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReportPreviewViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/ReceivingFlowViewModelTest.kt` + `app/src/test/kotlin/io/xr/harness/Fn.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/build.gradle.kts` + `gradle/libs.versions.toml` |
| 34 | ケース2：結合検収と本番リリース | `app/build.gradle.kts` + `gradle/libs.versions.toml` + `app/src/test/kotlin/io/xr/harness/ReportPhaseTest.kt` + `app/src/test/kotlin/io/xr/harness/HarnessTraceListener.kt` + `app/src/test/kotlin/io/xr/harness/FnAnnotationSmokeTest.kt` + `app/src/test/kotlin/io/xr/harness/core/SessionStoreTest.kt` + `app/src/test/kotlin/io/xr/harness/ui/AuthViewModelTest.kt` |
## クイックリンク

- [CLAUDE.md](CLAUDE.md) —— 開発規律とコーディング規約
- [システム構成](docs/ARCHITECTURE.md) —— 構造／境界／データフロー／決定
- [機能仕様](docs/functions/function-tree.md) —— 機能名・説明・受け入れ基準
- [今後の開発計画](PLAN.md) —— TODOとイテレーション方針
- [更新履歴](CHANGELOG.md) —— バージョン変更記録
