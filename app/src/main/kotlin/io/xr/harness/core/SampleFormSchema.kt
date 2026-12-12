package io.xr.harness.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 样品表单 schema 单字段（spec 2026-12-12「扩展属性由报告名称界面 schema 承载」）。 options=select 选项；defaultValue
 * 仅字符串收（新建预填真源，web openCreate 同语义）。 渲染语义 （T6 用）：type=="select" 且 options 非空→下拉；其余一律文本输入（web
 * SampleManagerModal 同款）。
 */
data class SampleSchemaField(
    val field: String,
    val label: String,
    val type: String,
    val options: List<String>,
    val defaultValue: String?,
)

/** 合法字段 type 白名单（web schema.ts FIELD_TYPES 8 值照录，越界滤掉）。 */
private val SAMPLE_FIELD_TYPES =
    setOf(
        "input",
        "textarea",
        "number",
        "select",
        "input_series",
        "select_series",
        "number_series",
        "table",
    )

/**
 * 界面 config → 样品扩展属性字段列表；镜像 web parseFormSchema 字段子集（不搬 computed/params——ext 采集面用不到）。 root.fields
 * 数组；field/label 非空串才收；type ∈ 8 FIELD_TYPES；options=字符串数组（保序滤非串）； defaultValue 仅 typeof string 收。
 * config 缺失/非对象/无 fields/fields 空/字段全坏 → 空列表（web parseFormSchema null → extDefs `?? []` 同构）。
 */
fun parseSampleFormSchema(config: JsonElement?): List<SampleSchemaField> {
  val root = config as? JsonObject ?: return emptyList()
  val rawFields = root["fields"] as? JsonArray ?: return emptyList()
  if (rawFields.isEmpty()) return emptyList()
  return rawFields.mapNotNull(::parseSampleSchemaField)
}

/** 单字段解析：非对象/键型不符/type 越界 → null 滤掉（web parseField 同构）。 */
private fun parseSampleSchemaField(raw: JsonElement): SampleSchemaField? {
  val obj = raw as? JsonObject ?: return null
  val field = obj.stringOf("field")?.takeIf { it.isNotEmpty() } ?: return null
  val label = obj.stringOf("label")?.takeIf { it.isNotEmpty() } ?: return null
  val type = obj.stringOf("type")?.takeIf { it in SAMPLE_FIELD_TYPES } ?: return null
  val options =
      (obj["options"] as? JsonArray)?.mapNotNull { el ->
        (el as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
      } ?: emptyList()
  val defaultValue = (obj["defaultValue"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
  return SampleSchemaField(field, label, type, options, defaultValue)
}

/** 仅收字符串值（typeof string 语义：数字/布尔/对象/null 全拒）。 */
private fun JsonObject.stringOf(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
