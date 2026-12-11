package io.xr.harness.core

import io.xr.lab.shared.models.ExtFieldDef
import io.xr.lab.shared.models.Sample
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.TestRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * reportTemplateData 装配/投影移植（报告 PDF 预览 T3，Task 4/5 消费；react canonical
 * src/features/data-entry/reportTemplateData.ts 位级同构）：
 * - assembleConcreteReport/assembleReport 装配（试件轴 15 行钉死 + 参数轴 RN→param items）
 * - resolveTemplateCode basename 全等反查（禁数字前缀推导——ADR-0019）
 * - flattenForDocx grid manifest source 解析（10 种前缀 + walkJsonPath + 「—」空值兜底）
 *   数值插值（fmtNum/pickResultDisplay/record: 取数）一律走 Seed.jsNum 的 JS number→string 同形渲染；mock:<key> 走
 *   stableHash + Seed.toFixed（toFixed(1) 同形）。
 */
data class OrgInfo(
    val orgName: String,
    val registeredAddress: String,
    val testingSiteAddress: String,
    val postalCode: String,
    val contactPhone: String,
    val email: String,
    val qualificationCertNo: String,
    val updatedAt: String,
)

/** 检测数据表的一行 = 一个样品（105_混凝土抗压强度检测报告.docx 填充行，字段名与 TS 逐字同）。 */
data class SpecimenRow(
    val ybbh: String,
    val gcbw: String,
    val sjdj: String,
    val gccm: String,
    val cxrq: String,
    val jcrq: String,
    val lq: String,
    val yhtj: String,
    val kyqd0: String,
    val kyqd1: String,
    val kyqd2: String,
    val kyqd: String,
    val dbz: String,
)

/**
 * 通用表头字段（= TS ConcreteReportData 去 rows，29 字段名逐字同）。 试件轴/参数轴两份模板共用；grid 模板里经 flattenForDocx strip 尾部
 * padLine 填充。
 */
data class CommonReportFields(
    // —— 报告标题 ——
    val jgmc: String, // 检验检测机构名称（org.orgName，整行）
    val bgmc: String, // 报告名称（RN 对应的 fullName）
    // —— 表头 / 基本信息 ——
    val wtdw: String, // 委托单位
    val bgbh: String, // 报告编号
    val gcmc: String, // 工程名称
    val sgdw: String, // 施工单位
    val sylr: String, // 收样日期
    val jzdw: String, // 见证单位
    val jzr: String, // 见证人
    val ypms: String, // 样品描述
    val sccj: String, // 生产厂家/商标
    val jcyj: String, // 检测依据
    val jcbl: String, // 检测类别
    val zysb: String, // 主要设备
    val jcdz: String, // 检测地址
    val yply: String, // 样品来源
    val jchj: String, // 检测环境
    val pz: String, // 批准人
    val sh: String, // 审核人
    val jc: String, // 检测人
    val qfrq: String, // 签发日期
    // —— 检测单位基本信息（OrgInfo）——
    val zcdz: String, // 注册地址
    val jcnlcdz: String, // 检测能力场所地址
    val yzbm: String, // 邮政编码
    val lxdh: String, // 联系电话
    val dzxx: String, // 电子信箱
    val zzszsbh: String, // 资质证书编号
    // —— 表尾 ——
    val jcl: String, // 检测结论
    val bz: String, // 备注
) {
  /** 字段名字典（resolveSource common.<field> 反查 + flattenForDocx 通用投影共用单源）。 */
  fun toMap(): Map<String, String> =
      linkedMapOf(
          "jgmc" to jgmc,
          "bgmc" to bgmc,
          "wtdw" to wtdw,
          "bgbh" to bgbh,
          "gcmc" to gcmc,
          "sgdw" to sgdw,
          "sylr" to sylr,
          "jzdw" to jzdw,
          "jzr" to jzr,
          "ypms" to ypms,
          "sccj" to sccj,
          "jcyj" to jcyj,
          "jcbl" to jcbl,
          "zysb" to zysb,
          "jcdz" to jcdz,
          "yply" to yply,
          "jchj" to jchj,
          "pz" to pz,
          "sh" to sh,
          "jc" to jc,
          "qfrq" to qfrq,
          "zcdz" to zcdz,
          "jcnlcdz" to jcnlcdz,
          "yzbm" to yzbm,
          "lxdh" to lxdh,
          "dzxx" to dzxx,
          "zzszsbh" to zzszsbh,
          "jcl" to jcl,
          "bz" to bz,
      )
}

/** 105_混凝土抗压强度检测报告.docx 的填充数据 = 通用表头字段 + 检测数据表（固定 15 行）。 */
data class ConcreteReportData(val common: CommonReportFields, val rows: List<SpecimenRow>)

/** 参数轴结果表一行。 */
data class ParameterItem(
    val xh: String, // 序号
    val mc: String, // 项目名称
    val jz: String, // 检测值/技术指标（要求）——单列模板用
    /** 技术要求分类列（Ⅰ类/Ⅱ类/Ⅲ类），砂石类报告的 {pN_jz1..3} 用 */
    val jzByGrade: List<String>,
    val jcz: String, // 检测值
    val dw: String, // 单位
    val jd: String, // 判定
    val jcyj: String, // 检测依据/标准（per-row，为空表示无 per-param 检测标准）
    /**
     * 每个试件的单个强度值（强度类参数），来自 TestRecord.result JSON。 成员保留可空（JSON null 元素占位保索引，与 TS `strengths as
     * number[]` 含 null 位级同形）。
     */
    val strengths: List<Double?>? = null,
)

/** print 仓 GET /api/print/templates 清单行（前端只消费 fileName/code）。 */
data class PrintTemplateItem(val code: String, val fileName: String)

/** assembleReport 产物：通用表头 + （参数轴 items ｜ 试件轴 rows）二选一。 */
data class AssembledReport(
    val common: CommonReportFields,
    val items: List<ParameterItem> = emptyList(),
    val rows: List<SpecimenRow> = emptyList(),
)

data class TemplateAssembleInput(
    val receipt: SampleReceipt,
    val samples: List<Sample>,
    val records: List<TestRecord>,
    val org: OrgInfo? = null,
)

/**
 * RN 原始行（init 注入臂用）。 extFields=类别级扩展属性补录字段定义（报告 PDF 预览 T5 补装，react REPORT_NAMES_RAW 的 extFields
 * 臂同位）：live 契约已退役 ext_fields 时恒空数组，补录门显式空态。
 */
data class ReportNameRow(
    val code: String,
    val fullName: String?,
    val templatePath: String?,
    val extFields: List<ExtFieldDef> = emptyList(),
)

data class RnParamLink(val reportNameCode: String, val inspectionParameterCode: String)

object ReportTemplate {

  /** 表格固定行数：与预印表单一致，套打对齐用。 */
  private const val CONCRETE_TABLE_ROW_COUNT = 15

  // —— 表头对齐：9pt 宋体下整行约 49 个汉字宽（与下方表格对齐）。
  // 显示宽度按 CJK/全角=2、ASCII=1 计；不足时补全角空格，使两字段行的第二标签列对齐。
  private const val LINE_DISPLAY_WIDTH = 98 // 整行（与表格同宽）
  private const val LABEL_DISPLAY_WIDTH = 10 // 「委托单位：」5 汉字
  private const val FIRST_VALUE_WIDTH = 38 // 两字段行第一个值的列宽
  private const val SECOND_VALUE_WIDTH =
      LINE_DISPLAY_WIDTH - LABEL_DISPLAY_WIDTH * 2 - FIRST_VALUE_WIDTH // = 40
  private const val SINGLE_VALUE_WIDTH = LINE_DISPLAY_WIDTH - LABEL_DISPLAY_WIDTH // = 88

  /** IP-0055 = 抗压强度检测参数（混凝土）。 */
  private const val CONCRECE_STRENGTH_PARAM = "IP-0055"

  /** 走试件轴的报告编号（沿用 105 的 10 列试件表）。 */
  private val SPECIMEN_AXIS_RN = setOf("RN-105-1", "RN-108-2")

  private val EXT_SUFFIX = Regex("\\.[^.]+$")
  private val JZ_FIELD = Regex("^jz(\\d+)$")
  private val S_FIELD = Regex("^s(\\d+)$")
  private val JSON_PATH_SEGMENT = Regex("([^.\\[\\]]+)|\\[(\\d+)\\]")

  // B1 Phase3 Task 11 同构：可变缓存 + init 装载（未 init = 空 = 显式空态）。
  // PARAM_NAME 不落本对象缓存——IP→name 反查直走 Seed.parameterName（T2 review 补装的单源）。
  private var reportFullName: Map<String, String> = emptyMap()
  private var rnParams: List<RnParamLink> = emptyList()
  private var templatePathByCode: Map<String, String> = emptyMap()
  private var reportNamesRaw: List<ReportNameRow> = emptyList()

  /**
   * 装载报告名称 / RN→参数关联 / 模板路径缓存（幂等，可重复调用刷新）。 Seed.init 由调用方先行（TS initReportTemplateData 注入臂同构，本函数装的是
   * Seed.init 之外的 REPORT_FULL_NAME/RN_PARAMS/TEMPLATE_PATH_BY_CODE/REPORT_NAMES_RAW）。
   */
  fun init(reportNames: List<ReportNameRow>, links: List<RnParamLink>) {
    reportFullName =
        reportNames.filter { it.fullName != null }.associate { it.code to it.fullName!! }
    rnParams = links.toList()
    templatePathByCode =
        reportNames.filter { it.templatePath != null }.associate { it.code to it.templatePath!! }
    reportNamesRaw = reportNames.toList()
  }

  /**
   * RN → 类别级扩展属性补录字段定义（react extFieldsFor 同构，报告 PDF 预览 T5 补装； SampleExtFieldsModal 补录门消费）。无 → 空数组。
   * type 兜底「text」不设——生成契约 ExtFieldDef.type 非空，react 的 `type ?? "text"` 面不成立。
   */
  fun extFieldsFor(categoryCode: String): List<ExtFieldDef> =
      reportNamesRaw.firstOrNull { it.code == categoryCode }?.extFields ?: emptyList()

  /** RN → data/templates 模板文件名。无 → null。 */
  fun templatePathFor(categoryCode: String): String? = templatePathByCode[categoryCode]

  /** 报告编号 → 结果表轴："specimen"（试件轴）| "parameter"（参数轴）。 */
  fun reportAxis(reportNameCode: String): String =
      if (reportNameCode in SPECIMEN_AXIS_RN) "specimen" else "parameter"

  /** fileName（任意扩展名）→ print 模板 code：basename 全等反查（禁数字前缀推导兜底——ADR-0019）。 */
  fun resolveTemplateCode(fileName: String, manifest: List<PrintTemplateItem>): String? {
    val stem = EXT_SUFFIX.replace(fileName, "")
    return manifest.firstOrNull { EXT_SUFFIX.replace(it.fileName, "") == stem }?.code
  }

  // —— 表头对齐：CJK/全角=2、ASCII=1 的显示宽度（TS for..of 按码点遍历同构）——

  private fun isWide(cp: Int): Boolean =
      cp in 0x3000..0x9FFF || cp in 0xFF00..0xFFEF || cp in 0x2000..0x206F

  private fun displayWidth(s: String): Int {
    var w = 0
    var i = 0
    while (i < s.length) {
      val cp = s.codePointAt(i)
      w += if (isWide(cp)) 2 else 1
      i += Character.charCount(cp)
    }
    return w
  }

  /** 用全角空格把 s 补到 target 显示宽度（不足才补，超出原样返回）。 */
  private fun padLine(s: String, target: Int): String {
    val need = target - displayWidth(s)
    if (need <= 0) return s
    return s + "　".repeat(need / 2) + if (need % 2 == 1) " " else ""
  }

  /** JS String.prototype.trim / /\s/ 的空白集（含 NBSP/FEFF，Java isWhitespace 不认 NBSP）。 */
  private fun isJsSpace(c: Char): Boolean =
      c == '　' ||
          when (c.code) {
            in 0x0009..0x000D,
            0x0020,
            0x00A0,
            0x1680,
            in 0x2000..0x200A,
            0x2028,
            0x2029,
            0x202F,
            0x205F,
            0x3000,
            0xFEFF -> true
            else -> false
          }

  /** TS `raw.replace(/[\s　]+$/u, "")` 同形：strip 尾部 padLine 填充。 */
  private fun stripTrailing(s: String): String = s.trimEnd { isJsSpace(it) }

  private val EMPTY_ROW = SpecimenRow("", "", "", "", "", "", "", "", "", "", "", "", "")

  private fun padRows(rows: List<SpecimenRow>): List<SpecimenRow> {
    val out = rows.take(CONCRETE_TABLE_ROW_COUNT).toMutableList()
    while (out.size < CONCRETE_TABLE_ROW_COUNT) out.add(EMPTY_ROW)
    return out
  }

  /** fmtNum：JS `String(Math.round(n*100)/100)` 同形（null/NaN → 空串）。 */
  private fun fmtNum(n: Double?): String {
    if (n == null || n.isNaN()) return ""
    return ReportTemplateSeed.jsNum(Math.round(n * 100) / 100.0)
  }

  // —— IP-0055 test record.result 解析（ConcreteCompressCard.emit 的 JSON 形状）——

  private data class ConcreteCompressJson(
      val loads: List<Double>,
      val strengths: List<Double?>,
      val representative: Double?,
  )

  /** 数字原语 → Double（非数字 → null）；TS typeof number 检查同形。 */
  private fun numOrNull(e: JsonElement?): Double? =
      (e as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()

  private fun parseConcreteCompressJson(raw: String?): ConcreteCompressJson? {
    if (raw == null) return null
    val trimmed = raw.trim()
    if (!trimmed.startsWith("{")) return null
    return try {
      val obj = ApiGlue.json.parseToJsonElement(trimmed).jsonObject
      val loads = obj["loads"] as? JsonArray ?: return null
      val strengths = obj["strengths"] as? JsonArray ?: return null
      ConcreteCompressJson(
          loads = loads.map { numOrNull(it) ?: 0.0 },
          strengths = strengths.map { if (it is JsonNull) null else numOrNull(it) },
          representative = numOrNull(obj["representative"]),
      )
    } catch (_: Exception) {
      null
    }
  }

  /** 把接样单/样品/检测记录/机构信息拼成模板填充数据（1 样品 → 1 行 → 占 1 个 vMerge 段）。 */
  fun assembleConcreteReport(input: TemplateAssembleInput): ConcreteReportData {
    val (receipt, samples, records, org) = input

    val rows = samples.map { s ->
      val rec = records.find { it.sampleId == s.id && it.parameterCode == CONCRECE_STRENGTH_PARAM }
      val parsed = parseConcreteCompressJson(rec?.result)
      // 3 个试件强度各填 1 个独立字段；无解析结果回退原始结果串
      val ks = parsed?.strengths ?: emptyList()
      val fallback = rec?.result ?: ""
      SpecimenRow(
          ybbh = s.sampleCode,
          gcbw = s.structuralPart ?: "",
          // 混凝土设计等级即强度等级（如 C30），落在 model；接头/砂石的等级在 grade。
          sjdj = (s.model ?: "").ifEmpty { s.grade ?: "" },
          gccm = s.specification ?: "",
          cxrq = s.arrivalDate ?: "",
          jcrq = receipt.testEndDate ?: "",
          lq = s.ext["age"] ?: "",
          yhtj = s.ext["curingCondition"] ?: "",
          kyqd0 = if (ks.size > 0) fmtNum(ks[0]) else fallback,
          kyqd1 = if (ks.size > 1) fmtNum(ks[1]) else fallback,
          kyqd2 = if (ks.size > 2) fmtNum(ks[2]) else fallback,
          // 合并列：有解析结果按行拼进同一 cell，否则回退原始结果串
          kyqd = if (ks.isNotEmpty()) ks.joinToString("\n") { fmtNum(it) } else fallback,
          // dbz 单值：代表值（3 个强度均值）；老 result 字符串或空 → 回退原样
          dbz = if (parsed != null) fmtNum(parsed.representative) else fallback,
      )
    }

    val firstSample = samples.firstOrNull()
    val common =
        CommonReportFields(
            jgmc = org?.orgName ?: "",
            bgmc = reportFullName[receipt.categoryCode] ?: "",
            // 两字段行：第一值补到 FIRST_VALUE_WIDTH，第二值补到 SECOND_VALUE_WIDTH
            wtdw = padLine(receipt.clientUnit ?: "", FIRST_VALUE_WIDTH),
            bgbh = padLine(receipt.reportCode ?: "", SECOND_VALUE_WIDTH),
            gcmc = padLine(receipt.projectName ?: "", SINGLE_VALUE_WIDTH),
            sgdw = padLine(receipt.constructionUnit ?: "", FIRST_VALUE_WIDTH),
            sylr = padLine(receipt.commissionDate, SECOND_VALUE_WIDTH),
            jzdw = padLine(receipt.witnessUnit ?: "", FIRST_VALUE_WIDTH),
            jzr = padLine(receipt.witness ?: "", SECOND_VALUE_WIDTH),
            ypms =
                padLine(
                    (firstSample?.remark ?: "").ifEmpty { firstSample?.sampleName ?: "" },
                    FIRST_VALUE_WIDTH,
                ),
            sccj = padLine(firstSample?.manufacturer ?: "", SECOND_VALUE_WIDTH),
            jcyj =
                padLine(
                    (receipt.testingBasis ?: emptyList()).joinToString("、"),
                    FIRST_VALUE_WIDTH,
                ),
            jcbl = padLine(receipt.testCategory, SECOND_VALUE_WIDTH),
            zysb = padLine(receipt.mainEquipment ?: "", FIRST_VALUE_WIDTH),
            jcdz = padLine(org?.testingSiteAddress ?: "", SECOND_VALUE_WIDTH),
            yply = padLine(receipt.sampleSource, FIRST_VALUE_WIDTH),
            jchj = padLine(receipt.testEnvironment ?: "", SECOND_VALUE_WIDTH),
            pz = "",
            sh = "",
            jc = receipt.testOperator ?: "",
            qfrq = receipt.reportDate ?: "",
            zcdz = org?.registeredAddress ?: "",
            jcnlcdz = org?.testingSiteAddress ?: "",
            yzbm = org?.postalCode ?: "",
            lxdh = org?.contactPhone ?: "",
            dzxx = org?.email ?: "",
            zzszsbh = org?.qualificationCertNo ?: "",
            jcl = receipt.conclusion ?: "",
            bz = receipt.remark ?: "",
        )
    return ConcreteReportData(common, padRows(rows))
  }

  /**
   * 报告结果单元格展示值：计算型卡片（{loads,strengths,mean|representative} JSON）展示其 代表值；普通纯文本原样返回；空/未录入返回 null 交由
   * mock 回退。
   */
  private fun pickResultDisplay(raw: String?): String? {
    if (raw == null || raw.isEmpty()) return null
    if (raw.trimStart().startsWith("{")) {
      try {
        val o = ApiGlue.json.parseToJsonElement(raw).jsonObject
        val mean = o.present("mean")
        val representative = o.present("representative")
        val el = mean ?: representative
        val v = numOrNull(el)
        if (v != null) return ReportTemplateSeed.jsNum(v)
      } catch (_: Exception) {
        // 非法 JSON → 原样返回
      }
    }
    return raw
  }

  /** 成员存在且非 JSON null → 元素；否则 null（TS `o.mean ?? o.representative` 的 ?? 语义）。 */
  private fun JsonObject.present(key: String): JsonElement? =
      when (val e = this[key]) {
        null,
        is JsonNull -> null
        else -> e
      }

  /** 从强度类 TestRecord.result 解析单个强度值数组；非强度结果返回 null。 */
  private fun parseStrengthsFromResult(raw: String?): List<Double?>? {
    if (raw == null || !raw.trimStart().startsWith("{")) return null
    return try {
      val o = ApiGlue.json.parseToJsonElement(raw).jsonObject
      (o["strengths"] as? JsonArray)?.map { if (it is JsonNull) null else numOrNull(it) }
    } catch (_: Exception) {
      null
    }
  }

  /**
   * 通用报告组装：按报告编号轴分发。试件轴（RN-105-1/RN-108-2）返回 15 行 rows； 参数轴按 RN→参数 关联组装 items，无 TestRecord 时用
   * mockResult 回退。
   */
  fun assembleReport(input: TemplateAssembleInput): AssembledReport {
    val common = assembleConcreteReport(input).common
    val receipt = input.receipt

    if (reportAxis(receipt.categoryCode) == "specimen") {
      return AssembledReport(common, rows = assembleConcreteReport(input).rows)
    }

    // 参数轴：按 RN→参数 关联组装 items
    val paramCodes =
        rnParams
            .filter { it.reportNameCode == receipt.categoryCode }
            .map { it.inspectionParameterCode }

    val items = paramCodes.mapIndexed { i, pc ->
      val rec = input.records.find { it.parameterCode == pc }
      val m = ReportTemplateSeed.mockResult(pc)
      val req = ReportTemplateSeed.requirementFor(pc)
      ParameterItem(
          xh = (i + 1).toString(),
          mc = ReportTemplateSeed.parameterName(pc) ?: pc,
          jz = rec?.requirement ?: req.jz,
          jzByGrade = ReportTemplateSeed.requirementsByGrade(pc),
          jcz = pickResultDisplay(rec?.result) ?: m.jcz,
          dw = m.dw,
          jd = rec?.verdict ?: m.jd,
          // per-row 检测依据 = 该参数记录选定的检测标准；无则留空（—）。
          jcyj = rec?.standardCode ?: "",
          // 强度类参数：解析 result JSON 里的单个强度值数组（{qd*_0..N} 单格填充）。
          strengths = parseStrengthsFromResult(rec?.result),
      )
    }

    return AssembledReport(common, items = items)
  }

  // —— grid manifest 扁平化（Strategy A）——
  //
  // source 短语（冒号分隔）：
  //   common.<field>  取 29 个通用表头字段之一
  //   param:<code>:<field> / param:<code>:<grade>:<sieve>  参数取数/mock 回退/二维限值
  //   sample.<field> / sample:<n>:<field>  首样品/按序号取样品字段
  //   ext:<key>       首样品 ext[key]（类别级扩展属性）
  //   row:<n>:<field> 试件轴按行号取 structured.rows[n]
  //   record:<code>:<jsonPath> / srecord:<n>:<code>:<jsonPath>  记录 JSON 路径取数
  //   static:<text>   字面量
  //   mock:<key>      确定性 mock 数值

  private fun mockField(code: String, field: String): String {
    val m = ReportTemplateSeed.mockResult(code)
    return when (field) {
      "jcz" -> m.jcz
      "dw" -> m.dw
      "jd" -> m.jd
      "jz" -> ReportTemplateSeed.requirementFor(code).jz
      // 检测依据非技术要求：mock 无 per-param 检测标准 → 留空（—）。
      "jcyj" -> ""
      "mc" -> ReportTemplateSeed.parameterName(code) ?: code
      else -> ""
    }
  }

  /** mock:<key> → 确定性百分比样数值（1.0–50.0 之间一位小数，形似合理即可）。 */
  private fun mockValue(key: String): String {
    val v = (stableHash(key) % 490u).toDouble() / 10.0 + 1.0
    return ReportTemplateSeed.toFixed(v, 1)
  }

  /** 样品字段名反查（TS 动态属性读取同形；契约外字段/缺失 → 空串）。 */
  private fun sampleField(s: Sample?, field: String): String {
    if (s == null) return ""
    return when (field) {
      "id" -> s.id
      "tenantId" -> s.tenantId
      "receiptId" -> s.receiptId
      "sampleCode" -> s.sampleCode
      "createdAt" -> s.createdAt
      "updatedAt" -> s.updatedAt
      "sampleName" -> s.sampleName ?: ""
      "model" -> s.model ?: ""
      "specification" -> s.specification ?: ""
      "grade" -> s.grade ?: ""
      "brand" -> s.brand ?: ""
      "manufacturer" -> s.manufacturer ?: ""
      "structuralPart" -> s.structuralPart ?: ""
      "representQuantity" -> s.representQuantity ?: ""
      "sampleQuantity" -> s.sampleQuantity ?: ""
      "batchNumber" -> s.batchNumber ?: ""
      "supplyUnit" -> s.supplyUnit ?: ""
      "arrivalDate" -> s.arrivalDate ?: ""
      "samplingDate" -> s.samplingDate ?: ""
      "curingCondition" -> s.curingCondition ?: ""
      "age" -> s.age ?: ""
      "remark" -> s.remark ?: ""
      else -> ""
    }
  }

  /** 试件轴行字段名反查。 */
  private fun rowField(r: SpecimenRow?, field: String): String {
    if (r == null) return ""
    return when (field) {
      "ybbh" -> r.ybbh
      "gcbw" -> r.gcbw
      "sjdj" -> r.sjdj
      "gccm" -> r.gccm
      "cxrq" -> r.cxrq
      "jcrq" -> r.jcrq
      "lq" -> r.lq
      "yhtj" -> r.yhtj
      "kyqd0" -> r.kyqd0
      "kyqd1" -> r.kyqd1
      "kyqd2" -> r.kyqd2
      "kyqd" -> r.kyqd
      "dbz" -> r.dbz
      else -> ""
    }
  }

  /** 参数轴行字段名反查（TS 动态属性读取同形）。 */
  private fun itemField(it: ParameterItem, field: String): String =
      when (field) {
        "xh" -> it.xh
        "mc" -> it.mc
        "jz" -> it.jz
        "jcz" -> it.jcz
        "dw" -> it.dw
        "jd" -> it.jd
        "jcyj" -> it.jcyj
        else -> ""
      }

  /**
   * JS String(v) 渲染 JSON 路径取数结果：数组=元素 "," 连接递归渲染（JS Array.prototype.toString， JSON null 元素→空段同形）；对象
   * → "[object Object]" 同形。
   */
  private fun jsString(v: JsonElement?): String? =
      when (v) {
        null,
        is JsonNull -> null
        is JsonArray -> v.joinToString(",") { el -> jsString(el) ?: "" }
        is JsonPrimitive ->
            if (v.isString) v.content
            else v.content.toDoubleOrNull()?.let { ReportTemplateSeed.jsNum(it) } ?: v.content
        else -> "[object Object]"
      }

  /** 简易 JSON 路径解析：a / a.b / a[0] / a.b[2].c；越界/类型错返回 null（TS undefined 同形）。 */
  private fun walkJsonPath(obj: JsonElement, path: String): JsonElement? {
    if (path.isEmpty()) return obj
    val segments = mutableListOf<Any>() // String（属性）| Int（下标）
    for (m in JSON_PATH_SEGMENT.findAll(path)) {
      val g1 = m.groups[1]
      if (g1 != null) segments.add(g1.value) else segments.add(m.groups[2]!!.value.toInt())
    }
    var cur: JsonElement? = obj
    for (seg in segments) {
      when {
        cur == null -> return null
        seg is Int -> cur = (cur as? JsonArray)?.getOrNull(seg)
        else -> cur = (cur as? JsonObject)?.get(seg as String)
      }
    }
    return cur
  }

  /** 单个 source 短语 → 值（internal 供测试；生产面走 flattenForDocx）。 空值返回空串，由 flattenForDocx 统一兜底「—」。 */
  internal fun resolveSource(
      src: String,
      common: CommonReportFields,
      itemByCode: Map<String, ParameterItem>,
      samples: List<Sample>,
      rows: List<SpecimenRow>,
      records: List<TestRecord>,
  ): String {
    if (src.startsWith("common.")) {
      // 29 个通用表头字段是 105 段落布局专用、被 padLine 填充；grid 模板进表格/段落会
      // 撑爆变形 → strip 尾部填充恢复原始值。
      return stripTrailing(common.toMap()[src.substring(7)] ?: "")
    }
    if (src.startsWith("param:")) {
      val parts = src.split(":") // ['param', code, field] 或 ['param', code, grade, sieve]
      val code = parts.getOrNull(1) ?: ""
      // param:<code>:<grade>:<sieve> —— 二维限值（颗粒级配表），优先于一维字段检测。
      if (parts.size >= 4) {
        return ReportTemplateSeed.requirementByZoneAndSieve(code, parts[2], parts[3]) ?: ""
      }
      val field = parts.getOrNull(2) ?: ""
      val it = itemByCode[code]
      // field = jzN → 技术要求第 N 个分类列（jz1=Ⅰ类…）；field = sN → 单个强度值。
      val jzMatch = JZ_FIELD.find(field)
      if (jzMatch != null) {
        val idx = jzMatch.groupValues[1].toInt() - 1
        if (it != null) return it.jzByGrade.getOrNull(idx) ?: ""
        return ReportTemplateSeed.requirementsByGrade(code).getOrNull(idx) ?: ""
      }
      val sMatch = S_FIELD.find(field)
      if (sMatch != null) {
        val v = it?.strengths?.getOrNull(sMatch.groupValues[1].toInt())
        return if (v == null) "" else ReportTemplateSeed.jsNum(v)
      }
      if (it != null) return itemField(it, field)
      return mockField(code, field)
    }
    if (src.startsWith("sample.")) {
      return sampleField(samples.firstOrNull(), src.substring(7))
    }
    // sample:<n>:<field> —— 第 n 个样品的字段（n 从 0 起）。
    if (src.startsWith("sample:")) {
      val parts = src.split(":") // ['sample', index, field]
      val idx = parts.getOrNull(1)?.toIntOrNull() ?: -1
      return sampleField(samples.getOrNull(idx), parts.getOrNull(2) ?: "")
    }
    // ext:<key> —— 类别级扩展属性（Sample.ext[key]，SampleExtFieldsModal 补录）。
    if (src.startsWith("ext:")) {
      return samples.firstOrNull()?.ext?.get(src.substring(4)) ?: ""
    }
    // row:<n>:<field> —— 试件轴 grid 模板按行号取 structured.rows[n]。
    if (src.startsWith("row:")) {
      val parts = src.split(":") // ['row', index, field]
      val idx = parts.getOrNull(1)?.toIntOrNull() ?: -1
      return rowField(rows.getOrNull(idx), parts.getOrNull(2) ?: "")
    }
    // record:<code>:<jsonPath> —— 从 TestRecord.result JSON 按路径取数（a.b.c[0].d）。
    if (src.startsWith("record:")) {
      val parts = src.split(":")
      val code = parts.getOrNull(1) ?: ""
      val path = parts.drop(2).joinToString(":")
      val rec = records.find { it.parameterCode == code }
      if (rec == null || rec.result.isEmpty()) return ""
      return try {
        jsString(walkJsonPath(ApiGlue.json.parseToJsonElement(rec.result), path)) ?: ""
      } catch (_: Exception) {
        ""
      }
    }
    // srecord:<n>:<code>:<jsonPath> —— 按样品序号取该样品的记录 JSON（跨样品分块模板）。
    if (src.startsWith("srecord:")) {
      val parts = src.split(":")
      val idx = parts.getOrNull(1)?.toIntOrNull() ?: -1
      val code = parts.getOrNull(2) ?: ""
      val path = parts.drop(3).joinToString(":")
      val sid = samples.getOrNull(idx)?.id ?: return ""
      val rec = records.find { it.sampleId == sid && it.parameterCode == code }
      if (rec == null || rec.result.isEmpty()) return ""
      return try {
        jsString(walkJsonPath(ApiGlue.json.parseToJsonElement(rec.result), path)) ?: ""
      } catch (_: Exception) {
        ""
      }
    }
    if (src.startsWith("static:")) return src.substring(7)
    if (src.startsWith("mock:")) return mockValue(src.substring(5))
    return ""
  }

  /**
   * 把 assembleReport 的结构化数据扁平化成 {tag: value}（docx 填充面）。
   *
   * - grid 模板（manifests 有 basename）：按 source 解析每 cell tag，合并 29 个通用表头 字段（strip 尾部填充）+ 样品摘要
   *   {ypbh/ypmc/gcbw/gccm}；空值一律「—」。
   * - loop/specimen 模板（无 manifest）：TS 返回结构化对象本身（含 items/rows 数组）； Kotlin 契约面是
   *   Map<String,String>，此处返回 strip 前的 29 字段平文表（padded）， items/rows 由调用方直接读
   *   structured——位级同形（padLine 值原样保留）。
   */
  fun flattenForDocx(
      categoryCode: String,
      templateBasename: String,
      structured: AssembledReport,
      samples: List<Sample>,
      records: List<TestRecord>,
      manifests: Map<String, GridManifest>,
  ): Map<String, String> {
    val manifest = manifests[templateBasename] ?: return structured.common.toMap()

    val common = structured.common
    val items = structured.items
    val rowsArr = structured.rows

    // code → item：assembleReport 按 RN_PARAMS 顺序构建 items，这里同序对齐
    val paramCodes =
        rnParams.filter { it.reportNameCode == categoryCode }.map { it.inspectionParameterCode }
    val itemByCode = LinkedHashMap<String, ParameterItem>()
    paramCodes.forEachIndexed { i, pc -> items.getOrNull(i)?.let { itemByCode[pc] = it } }

    // 通用表头字段：grid 模板进 101 式段落/表格，padLine 填充会撑变形 → strip 尾部填充。
    val flat = LinkedHashMap<String, String>()
    for ((k, v) in common.toMap()) flat[k] = stripTrailing(v)
    // 样品摘要（表头里样品编号/名称/工程部位/规格等单元格引用）
    val s0 = samples.firstOrNull()
    flat["ypbh"] = s0?.sampleCode ?: ""
    flat["ypmc"] = s0?.sampleName ?: ""
    flat["gcbw"] = s0?.structuralPart ?: ""
    flat["gccm"] = s0?.specification ?: ""

    for (cell in manifest.cells) {
      flat[cell.tag] =
          if (cell.source != null)
              resolveSource(cell.source, common, itemByCode, samples, rowsArr, records)
          else ""
    }
    // 报告预览约定：任何占位符内容为空 → 一律打印「—」（适用所有 tag）。
    for ((k, v) in flat) {
      if (v.isEmpty() || v.all { isJsSpace(it) }) flat[k] = "—"
    }
    return flat
  }
}
