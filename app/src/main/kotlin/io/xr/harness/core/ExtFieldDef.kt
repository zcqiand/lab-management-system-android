package io.xr.harness.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * ext 补录字段定义族（app 面本地件，报告 PDF 预览 T7 live 首航实修）：原 shared 契约 ExtFieldDef/
 * ExtFieldDefType/ExtFieldDefSource 三模型已随 2026-12-01 用户裁定退役（预览前补录弹窗退役，ext 字段在样品维护录入）——live 契约
 * report-names 无 ext_fields，本批 ReportNameRow.extFields 恒空数组、补录门显式空态（ReportTemplate KDoc 在案）。react
 * 同场面 retired 后保留本地 ExtFieldDefLike （SampleExtFieldsModal.tsx），android 同姿势把类型落 app
 * 面本地件，生成区保持机械单源（禁手改）。 形状=退役生成模型逐字段照录（key/label/type 必填，required/options/tag/source 可空）。
 */
@Serializable
data class ExtFieldDef(
    @SerialName(value = "key") val key: String,
    @SerialName(value = "label") val label: String,
    @SerialName(value = "type") val type: ExtFieldDefType,
    @SerialName(value = "required") val required: Boolean? = null,
    @SerialName(value = "options") val options: List<String>? = null,
    @SerialName(value = "tag") val tag: String? = null,
    @SerialName(value = "source") val source: ExtFieldDefSource? = null,
)

/** 退役契约枚举照录（Values: text,number,date,select；wire 值由 @SerialName 保真）。 */
@Serializable
enum class ExtFieldDefType(val value: String) {
  @SerialName(value = "text") TEXT("text"),
  @SerialName(value = "number") NUMBER("number"),
  @SerialName(value = "date") DATE("date"),
  @SerialName(value = "select") SELECT("select"),
}

/** 退役契约枚举照录（Values: sample,receipt；wire 值由 @SerialName 保真）。 */
@Serializable
enum class ExtFieldDefSource(val value: String) {
  @SerialName(value = "sample") SAMPLE("sample"),
  @SerialName(value = "receipt") RECEIPT("receipt"),
}
