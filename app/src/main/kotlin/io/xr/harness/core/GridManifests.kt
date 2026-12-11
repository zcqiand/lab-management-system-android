package io.xr.harness.core

import java.io.InputStream
import kotlinx.serialization.Serializable

/**
 * grid manifest 单格映射（react canonical src/data/templates 下各 .inject.json 的 cells[] 项同构）：
 * (table,row,col) 三元组定位格子，tag 对齐字段锚，source 是取值路径（如 sample.sampleCode），可空。
 */
@Serializable
data class GridManifestCell(
    val table: Int,
    val row: Int,
    val col: Int,
    val tag: String,
    val source: String? = null,
)

/** grid manifest 顶层（react canonical 同构）：mode/reportNameCode/comment 描述位 + cells 格子集。 */
@Serializable
data class GridManifest(
    val mode: String? = null,
    val reportNameCode: String? = null,
    val comment: String? = null,
    val cells: List<GridManifestCell> = emptyList(),
)

/**
 * grid manifest 解析/装载单源（报告 PDF 预览链 T1 产物，Task 3/5 消费）：parse 走 ApiGlue.json
 * （ignoreUnknownKeys，manifest 含生成器不消费的附加键），禁旁路手写第二解析面。
 */
object GridManifestStore {
  private const val SUFFIX = ".inject.json"

  /**
   * manifest basename 注册表（29 份，自 assets/templates 拷贝面提取，与 react canonical 生成件
   * manifests.ts 的 MANIFEST_BY_BASENAME 键集同源）。单参 loadAll 的 open 语义是「按名开流」，
   * 无法自举名单，靠本表枚举——增删 manifest 资源时两处同批。
   */
  private val BASENAMES =
      listOf(
          "101_水泥检测报告",
          "102_钢筋力学性能、工艺性能、重量偏差检测报告",
          "102_钢筋机械连接接头检测报告",
          "102_钢筋焊接接头检测报告",
          "103_建设用砂检测报告",
          "103_建设用碎（卵）石检测报告",
          "103_普通混凝土用砂检测报告",
          "103_普通混凝土用碎（卵）石检测报告",
          "103_轻集料检测报告",
          "104_墙板检测报告",
          "104_混凝土瓦检测报告",
          "104_烧结瓦检测报告",
          "104_砖检测报告",
          "104_蒸压加气混凝土砌块检测报告",
          "105_混凝土抗压强度检测报告",
          "105_混凝土抗渗性能检测报告",
          "105_混凝土拌合用水检测报告",
          "106_混凝土外加剂检测报告",
          "106_混凝土膨胀剂检测报告",
          "107_矿粉检测报告",
          "107_粉煤灰检测报告",
          "108_建筑砂浆检测报告",
          "109_土工击实检测报告",
          "109_土工压实度检测报告（灌砂法）",
          "109_土工压实度检测报告（环刀法）",
          "110_防水卷材检测报告",
          "110_防水密封材料检测报告",
          "110_防水材料检测报告",
          "110_防水涂料检测报告",
      )

  /** 解析一份 manifest JSON 文本（无静默兜底：解析失败即抛）。 */
  fun parse(json: String): GridManifest =
      ApiGlue.json.decodeFromString(GridManifest.serializer(), json)

  /** 逐份装载 BASENAMES 注册表所列 manifest；键=basename（文件名去 `.inject.json` 后缀）。 */
  fun loadAll(open: (String) -> InputStream): Map<String, GridManifest> =
      BASENAMES.associateWith { name ->
        parse(open("$name$SUFFIX").use { stream -> stream.readBytes().decodeToString() })
      }
}
