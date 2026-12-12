#!/usr/bin/env bash
# scripts/gen-shared.sh — 从家族 shared 契约生成 typed client + DTO（openapi-generator kotlin/jvm-ktor）
#
# 三层生成铁律（suite 硬规则 §4「API 面只认生成物」）：
#   整棵生成区 → app/src/main/kotlin/io/xr/lab/shared/ 一棵树（本脚本）：
#     api/               API 缝（suspend fun 返回 HttpResponse<T>，直接进 ViewModel）
#     models/            @Serializable DTO
#     auth/              鉴权方案桩（ApiKey/HttpBasic/HttpBearer/OAuth）
#     infrastructure/    ApiClient + RequestConfig + HttpResponse 等传输基建
#   布局事实与选型依据见 suite 仓 ADR-0052（kotlin/jvm-ktor spike 转正）。
#
# 生成区每次 regen 先删后写——手改会被机械抹掉；禁止任何绕过脚本的手工编辑。
#
# 用法：bash scripts/gen-shared.sh   （无 DB 依赖；L4.codegen.idempotent strict 复放本脚本）

set -euo pipefail

# 本仓是 submodule：git rev-parse 返回外层 suite 根，禁用（fastapi 同款坑）
cd "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/.."

SHARED_PKG=app/src/main/kotlin/io/xr/lab/shared
SHARED_DIR="$(cd ../lab-management-system-shared && pwd)"
GEN_TMP=.openapi-tmp/gen
ZONE_ARGS=(-- "$SHARED_PKG")

echo "[gen-shared] step 1/4 — shared 仓 emit:openapi（TypeSpec SSOT 单 emit）"
(cd "$SHARED_DIR" && npm run emit:openapi)

echo "[gen-shared] step 2/4 — openapi-generator kotlin/jvm-ktor（openapitools.json 钉 7.25.0）"
rm -rf "$GEN_TMP"
npx --yes @openapitools/openapi-generator-cli generate \
  -g kotlin \
  --library jvm-ktor \
  -i "$SHARED_DIR/generated/openapi/openapi.yaml" \
  -o "$GEN_TMP" \
  --package-name io.xr.lab.shared \
  --model-package io.xr.lab.shared.models \
  --api-package io.xr.lab.shared.api \
  --additional-properties=hideGenerationTimestamp=true \
  --additional-properties=serializationLibrary=kotlinx_serialization \
  --type-mappings "object=JsonElement,kotlin.Any=kotlinx.serialization.json.JsonElement" \
  --import-mappings "UUID=kotlin.uuid.Uuid,JsonElement=kotlinx.serialization.json.JsonElement"

echo "[gen-shared] step 3/4 — 搬运生成区（显式白名单四件，先删后写；ADR-0052 client 布局）"
GEN_SHARED="$GEN_TMP/src/main/kotlin/io/xr/lab/shared"
for d in "$GEN_SHARED/api" "$GEN_SHARED/models" "$GEN_SHARED/auth"; do
  if [ ! -d "$d" ] || [ -z "$(find "$d" -name '*.kt' -print -quit)" ]; then
    echo "[gen-shared] FATAL: 生成产物包目录缺失或为空：$d（布局漂移？对 ADR-0052）" >&2
    exit 1
  fi
done
if [ ! -f "$GEN_SHARED/infrastructure/ApiClient.kt" ]; then
  echo "[gen-shared] FATAL: 生成产物支撑件缺失：$GEN_SHARED/infrastructure/ApiClient.kt（布局漂移？对 ADR-0052）" >&2
  exit 1
fi
rm -rf "$SHARED_PKG"
# 后处理（python，禁 sed 拼 \n——Git Bash sed 不展开替换串里的 \n，
# 2026-10-19 实证把 package 行糊成 packagesaas...，见 suite 记忆 android-stack-ledger）：
#   1) Uuid OptIn：import-mapping 落 kotlin.uuid.Uuid，在 Kotlin 2.2.10 是实验态 API，
#      含它的文件须 @file:OptIn(ExperimentalUuidApi)（ktor 栈 2.4.21 已转正故无此步）
#   2) 空名枚举项定点补名：generator 对空串枚举值给空标识符（产非法 Kotlin `("")`）；
#      @SerialName 保 wire 值，补名对齐 java generator 的 EMPTY 惯例。无命中即无操作，天然幂等。
#   3) ContentNegotiation 补 json{ignoreUnknownKeys=true}：jvm-ktor 模板产空块
#      `install(ContentNegotiation) {}`——kotlinx_serialization 序列化器未注册，一切带
#      body 的 POST 真连即炸（"Fail to prepare request body"；2026-10-20 saas 仓 live
#      冒烟实证，同 generator 同缺陷）。ignoreUnknownKeys=true（2026-12-11 lab 仓 live
#      实证）：后端在 receipts 列表条目多返 `"ext":{}` 未知键，默认严格 Json 解码即炸；
#      swift Codable / RN TS / flutter 对未知键天然忽略，此键对齐「前端不可区分」容差。
#      注：此补丁与生成区 ApiClient.kt 手改一次同步落地（2026-12-11），后续 regen 由本
#      后处理复现同一行，不需要也不允许其它绕过脚本的手工编辑。
#   4) decimal（BigDecimal）contextual 序列化器注线（2026-12-11 techreq decimal 契约批，
#      shared cd8938c 人批甲案）：kotlin 生成面对 tsp decimal 落
#      `@Contextual val x: java.math.BigDecimal?`——@Contextual 要求 Json 注册 contextual
#      serializer，缺注册 live 解码即炸「Serializer for class 'BigDecimal' is not found」
#      （模拟器实锤，截图 _work/pdf-preview-live/）。serializer 本体是 checked-in 模板
#      scripts/gen-shared-support/BigDecimalJsonSupport.kt（生成区支撑件，单源在 scripts/），
#      本后处理复制进 infrastructure/ 并给 ApiClient.kt 的 Json 注 serializersModule。
#   5) explicitNulls=false（2026-12-12 接样单表单批，spec docs/superpowers/specs/
#      2026-12-12-android-receipt-form-design.md 提交规则二次裁定「以 nextjs 为主」：
#      接样单可选文本空→省键（键不出现）→后端保持旧值，与显式 "key":null（后端语义=清空）
#      不同）——生成 client Json 字面量统一 explicitNulls=false；它是实验态 API，含它的
#      文件由条件补丁给 @file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)。
find "$GEN_SHARED" -name '*.kt' -print0 | python -c '
import sys, re
for path in sys.stdin.buffer.read().split(b"\0"):
    if not path:
        continue
    p = path.decode("utf-8")
    with open(p, encoding="utf-8") as f:
        text = f.read()
    orig = text
    if "kotlin.uuid.Uuid" in text and "ExperimentalUuidApi" not in text:
        text = re.sub(r"^(package .*)$",
                      "@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)\n\n\\1",
                      text, count=1, flags=re.M)
    text = re.sub(r"^    (\"\")([,;]?)$", r"    EMPTY(\"\")\1", text, flags=re.M)
    if re.search(r"install\(ContentNegotiation\) \{\s*\}", text):
        text = re.sub(r"install\(ContentNegotiation\) \{\s*\}",
                      "install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false }) }", text)
        text = text.replace(
            "import io.ktor.client.plugins.contentnegotiation.ContentNegotiation",
            "import io.ktor.client.plugins.contentnegotiation.ContentNegotiation\n"
            "import io.ktor.serialization.kotlinx.json.json\n"
            "import kotlinx.serialization.json.Json",
        )
    if p.endswith("infrastructure/ApiClient.kt") and "BigDecimalJsonSupport.module" not in text:
        text = text.replace(
            "Json { ignoreUnknownKeys = true; explicitNulls = false }",
            "Json { ignoreUnknownKeys = true; serializersModule = BigDecimalJsonSupport.module; explicitNulls = false }",
        )
    if "explicitNulls" in text and "ExperimentalSerializationApi" not in text:
        text = re.sub(r"^(package .*)$",
                      "@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)\n\n\\1",
                      text, count=1, flags=re.M)
    if text != orig:
        with open(p, "w", encoding="utf-8", newline="") as f:
            f.write(text)
'
mkdir -p "$SHARED_PKG"
cp -r "$GEN_SHARED/api" "$SHARED_PKG/api"
cp -r "$GEN_SHARED/models" "$SHARED_PKG/models"
cp -r "$GEN_SHARED/auth" "$SHARED_PKG/auth"
cp -r "$GEN_SHARED/infrastructure" "$SHARED_PKG/infrastructure"
# decimal 支撑件落位（后处理 #4 的单源模板 → 生成区 infrastructure/）
cp "scripts/gen-shared-support/BigDecimalJsonSupport.kt" "$SHARED_PKG/infrastructure/"
rm -rf .openapi-tmp

# 漂移 fail-loud（fastapi 同款）：生成区与 git HEAD 不一致即红。untracked 也算——
# 防生成漏 git add 后门禁读旧产物假绿（池项 5.31 教训）。
if ! git diff --exit-code --quiet "${ZONE_ARGS[@]}" 2>/dev/null \
  || [ -n "$(git ls-files --others --exclude-standard -- "$SHARED_PKG")" ]; then
  echo "[gen-shared] FATAL: 生成区与 git HEAD 不一致（含 untracked 新文件）" >&2
  echo "[gen-shared]        处理：确认 shared .tsp 变更合法后 git add 生成区并 commit，再重跑本脚本核绿" >&2
  exit 1
fi
echo "[gen-shared] OK — 生成区已与 HEAD 同步（API 面只认生成物，硬规则 §4）"
