@file:Suppress(
    "CyclomaticComplexMethod", // jsNum/mockResult 分支树=JS number→string 语义逐字移植，分支即正典本身——T2
    // 2026-12-11
    "ComplexCondition", // requirementFor 三重守卫与 TS 同序逐字
    "ReturnCount", // TS 早退守卫链位级同形
    "MagicNumber", // JS 数值字面量（哈希/区间/.toFixed 位级钉数）=移植本体
    "TooManyFunctions", // seed 生成器函数集=canonical reportTemplateSeed.ts 单文件同构
)

package io.xr.harness.core

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** 技术要求（react canonical reportTemplateSeed.ts 的 TechReq 同构）。仅声明 mock 生成器用到的字段。 */
data class TechReq(
    val inspectionParameterCode: String,
    val valueType: String,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val comparison: String? = null,
    /** 等级（Ⅰ类/Ⅱ类/Ⅲ类…）。砂石类标准按类别给不同限值，报告要分列展示。 */
    val grade: String? = null,
    /** 筛孔（颗粒级配/筛分试验专用，如 4.75mm/2.36mm），与 grade（=级配区）联合唯一定位。 */
    val sieve: String? = null,
    val remark: String? = null,
)

data class TemplateParameter(val code: String, val name: String)

data class MockResult(val jcz: String, val dw: String, val jd: String)

data class RequirementFor(val jz: String, val req: TechReq? = null)

/**
 * reportTemplateSeed 移植（报告 PDF 预览 T2，Task 3/5 消费；react canonical
 * src/features/data-entry/reportTemplateSeed.ts 位级同构）：
 * - init 幂等刷新缓存（TS initReportTemplateSeed 注入臂；生产取数链由 Task 3 在调用侧组装）
 * - mockResult/requirementFor/requirementsByGrade/requirementByZoneAndSieve/inferUnit 文案与 数值必须与 web
 *   同数据同输出——哈希 UInt 环绕、双精度浮点同序运算、JS number→string 插值同形
 */
object ReportTemplateSeed {

  /** 报告里「技术要求」分类列的顺序（GB/T 14684 / GB/T 14685 等砂石标准通用）。 */
  private val REQUIREMENT_GRADES = listOf("Ⅰ类", "Ⅱ类", "Ⅲ类")

  private var parametersCache: List<TemplateParameter> = emptyList()
  private var techReqsCache: List<TechReq> = emptyList()
  private var nameByCode: Map<String, String> = emptyMap()

  /** 装载参数字典 + 技术要求缓存（幂等，可重复调用刷新）。 */
  fun init(parameters: List<TemplateParameter>, techReqs: List<TechReq>) {
    parametersCache = parameters
    techReqsCache = techReqs
    nameByCode = parameters.associate { it.code to it.name }
  }

  /** 关键字 → 单位 推断表（按顺序首匹配）。无匹配返回空串。 */
  private val UNIT_RULES =
      listOf(
          // 强度/力/应力 → MPa。注意：不含"模数/模量"——细度模数无单位，单独留空。
          Regex("强度|力|应力|抗拔|承载") to "MPa",
          Regex("含[水泥气]|含泥|含粉|含量|率|偏差|损失|饱和|吸附") to "%",
          Regex("凝结时间|时间") to "min",
          Regex("密度|容重") to "kg/m³",
          Regex("尺寸|直径|长度|厚度|间距|宽度|粒径") to "mm",
          Regex("质量|重量") to "kg",
          Regex("温度") to "℃",
      )

  /** 关键字 → 数值区间 推断表（用于无真技术要求时的 mock 值）。 */
  private val RANGE_RULES =
      listOf(
          Regex("屈服|抗拉|抗拔") to Pair(400.0, 550.0), // 钢筋类 MPa
          Regex("抗压强度") to Pair(25.0, 50.0), // 混凝土/水泥 MPa
          Regex("抗折|抗拉强度") to Pair(4.0, 8.0),
          Regex("凝结时间") to Pair(90.0, 300.0),
          Regex("含泥|含粉|石粉|泥块") to Pair(0.2, 2.8),
          Regex("亚甲蓝") to Pair(0.4, 1.3), // MB 值，GB/T 14684 以 1.4 为界
          Regex("针片状|贝壳|云母|轻物质|有机物|硫化物|硫酸盐") to Pair(0.3, 6.0),
          Regex("压碎") to Pair(8.0, 22.0),
          Regex("坚固性|质量损失") to Pair(2.0, 8.0),
          Regex("空隙率") to Pair(38.0, 44.0),
          Regex("吸水率") to Pair(0.5, 3.0),
          Regex("含水|含气") to Pair(0.2, 4.0),
          Regex("细度模数") to Pair(2.3, 3.0),
          Regex("密度|容重") to Pair(2300.0, 2500.0),
      )

  private val DEFAULT_RANGE = Pair(1.0, 100.0)

  /**
   * 百分比类参数在「无技术要求 + 无关键字命中」时的兜底区间（canonical 注记：原来一律落到 1..100 出现「泥块含量 61.4%」这类物理上不可能的演示值，收窄到 0.5..8
   * 至少量级可信； 只是演示数据兜底，不是判定依据，真限值应补进技术要求，mockResult 会优先用它）。
   */
  private val PERCENT_FALLBACK_RANGE = Pair(0.5, 8.0)

  /** 未知 code（参数名查不到）的固定 fallback。 */
  private val UNKNOWN_RESULT = MockResult("—", "", "合格")

  fun inferUnit(name: String): String {
    for ((re, unit) in UNIT_RULES) if (re.containsMatchIn(name)) return unit
    return ""
  }

  /**
   * JS `String(v)` 同形渲染（`${v}` 插值位级一致的关键）：Kotlin Double.toString 与 JS 同为 最短往返数字串，但整数恒带
   * `.0`、科学计数域也不同（Java ≥1e7 转计数控 vs JS ≥1e21）， 故解析数字位重新按 JS 规则排版：-6 < k < 21（k=数量级指数）走平文，否则
   * `d.ddde±k`。
   */
  /** JS `String(v)` 同形渲染（T3 报告投影 fmtNum/pickResultDisplay/sN/record: 插值共用）。 */
  internal fun jsNum(v: Double): String {
    if (v.isNaN()) return "NaN"
    if (v.isInfinite()) return if (v > 0) "Infinity" else "-Infinity"
    if (v == 0.0) return "0"
    val sign = if (v < 0) "-" else ""
    val s = abs(v).toString()
    val eIdx = s.indexOf('E')
    var digits: String
    var p: Int
    if (eIdx >= 0) {
      val mant = s.substring(0, eIdx)
      val exp = s.substring(eIdx + 1).toInt()
      val dot = mant.indexOf('.')
      digits = if (dot >= 0) mant.substring(0, dot) + mant.substring(dot + 1) else mant
      p = exp + dot
    } else {
      val dot = s.indexOf('.')
      val intLen = if (dot >= 0) dot else s.length
      digits = if (dot >= 0) s.substring(0, dot) + s.substring(dot + 1) else s
      p = intLen
    }
    // 去前导零（Java 平文小数形 "0.001" → digits "0001"），同步收缩 p
    val firstNonZero = digits.indexOfFirst { it != '0' }
    if (firstNonZero > 0) {
      digits = digits.substring(firstNonZero)
      p -= firstNonZero
    }
    // 去尾零（Java 计数控尾零是排版填充，JS 最短串无尾零；保最后一位）
    while (digits.length > 1 && digits.endsWith('0')) {
      digits = digits.substring(0, digits.length - 1)
    }
    val k = p - 1
    val text =
        if (k < -6 || k >= 21) {
          val mant = if (digits.length > 1) digits[0] + "." + digits.substring(1) else digits
          mant + "e" + (if (k >= 0) "+" else "") + k
        } else if (p <= 0) {
          "0." + "0".repeat(-p) + digits
        } else if (p >= digits.length) {
          digits + "0".repeat(p - digits.length)
        } else {
          digits.substring(0, p) + "." + digits.substring(p)
        }
    return sign + text
  }

  /** JS `value.toFixed(d)` 同形：BigDecimal(精确 double).setScale(d, HALF_UP) 平文串（T3 mock:<key> 共用）。 */
  internal fun toFixed(v: Double, d: Int): String =
      BigDecimal(v).setScale(d, RoundingMode.HALF_UP).toPlainString()

  /** 参数 code → 参数名（T3 reportTemplateData 的 PARAM_NAME IP→name 反查共用，T2 review 补装）。 */
  fun parameterName(code: String): String? = nameByCode[code]

  /** 把一条技术要求渲染成「≤ 3.0」这类文案；无可比较值 → null。 */
  private fun formatReq(req: TechReq?): String? {
    if (req == null || req.comparison.isNullOrEmpty()) return null
    val v = req.minValue ?: req.maxValue ?: return null
    return "${req.comparison} ${jsNum(v)}"
  }

  /** 按等级取技术要求文案，供报告「技术要求」的 Ⅰ类/Ⅱ类/Ⅲ类 三列使用。 某等级查不到 → 返回空串（模板兜底成「—」），不拿别的等级顶替。 */
  fun requirementsByGrade(parameterCode: String): List<String> = REQUIREMENT_GRADES.map { g ->
    val req = techReqsCache.find { it.inspectionParameterCode == parameterCode && it.grade == g }
    formatReq(req) ?: ""
  }

  /** 取该参数的真技术要求文案（「≥ 32.5」形），无则 jz 兜底「符合相应标准要求」。 */
  fun requirementFor(parameterCode: String): RequirementFor {
    val req = techReqsCache.find { it.inspectionParameterCode == parameterCode }
    if (
        req != null &&
            !req.comparison.isNullOrEmpty() &&
            (req.minValue != null || req.maxValue != null)
    ) {
      val v = req.minValue ?: req.maxValue ?: 0.0
      return RequirementFor("${req.comparison} ${jsNum(v)}", req)
    }
    return RequirementFor("符合相应标准要求")
  }

  /**
   * 按「级配区 × 筛孔」唯一定位技术要求（GB/T 14684-2022 表 3 二维限值表专用）。 返回 minValue~maxValue 渲染字符串（如 "0~10"）；无匹配 →
   * null（模板兜底 "—"）。
   */
  fun requirementByZoneAndSieve(parameterCode: String, grade: String, sieve: String): String? {
    val req = techReqsCache.find {
      it.inspectionParameterCode == parameterCode && it.grade == grade && it.sieve == sieve
    }
    val min = req?.minValue
    val max = req?.maxValue
    if (min != null && max != null) return "${jsNum(min)}~${jsNum(max)}"
    return null
  }

  private fun inferRange(name: String): Pair<Double, Double> {
    for ((re, range) in RANGE_RULES) if (re.containsMatchIn(name)) return range
    // 单位是 % 却没命中任何关键字 → 用百分比兜底，别落到 1..100
    if (inferUnit(name) == "%") return PERCENT_FALLBACK_RANGE
    return DEFAULT_RANGE
  }

  private fun decimals(min: Double, max: Double): Int {
    val span = max - min
    if (span < 10) return 2
    if (span < 100) return 1
    return 0
  }

  /**
   * 按 parameterCode 生成确定性 mock 结果（canonical mockResult 位级同构；TS 的 requirement 形参弃——其本就 void 不影响数值）。
   *
   * - 未知 code（参数表查不到）→ 固定 fallback `{ jcz:'—', dw:'', jd:'合格' }`
   * - 有真技术要求：≥ min → [min, min(推断上沿, min+50))；≤ max → [max-窗口, max]，窗口=min(50, max/2)
   * - 无真技术要求：按参数名关键字推断区间，哈希均匀取值
   */
  fun mockResult(parameterCode: String): MockResult {
    val name = nameByCode[parameterCode] ?: return UNKNOWN_RESULT.copy()

    val req = requirementFor(parameterCode).req
    val dw = inferUnit(name)
    val frac = (stableHash(parameterCode) % 1000u).toDouble() / 1000.0

    val value: Double
    var rangeMin: Double
    var rangeMax: Double
    if (req?.minValue != null && req.comparison == "≥") {
      // [min, upper)：upper 取推断区间上沿（如抗压强度 50）或 min+50 的较小者，
      // 保证 mock 既合规又不超出该参数的常识范围。
      val inferred = inferRange(name)
      rangeMin = req.minValue
      rangeMax = minOf(inferred.second, req.minValue + 50.0)
      if (rangeMax <= rangeMin) rangeMax = rangeMin + 1.0
      value = rangeMin + frac * (rangeMax - rangeMin)
    } else if (req?.maxValue != null && req.comparison == "≤") {
      // [max-窗口, max]：窗口=min(50, max/2)，避免越过上限
      rangeMax = req.maxValue
      val window = minOf(50.0, req.maxValue / 2)
      value = rangeMax - frac * window
      rangeMin = rangeMax - window
    } else {
      val r = inferRange(name)
      rangeMin = r.first
      rangeMax = r.second
      value = r.first + frac * (r.second - r.first)
    }

    val d = decimals(rangeMin, rangeMax)
    return MockResult(jcz = toFixed(value, d), dw = dw, jd = "合格")
  }
}
