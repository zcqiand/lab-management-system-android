package io.xr.harness.core

import io.xr.lab.shared.models.InspectionParameter
import io.xr.lab.shared.models.InspectionStandard
import io.xr.lab.shared.models.StandardParameterLink

/**
 * 接样单依据/参数候选过滤纯函数（spec 2026-12-12「判定依据/检测依据/检测参数」三行；不碰 API）。 全部保 `all` 原序（过滤用 filter，不重排——下拉/chip
 * 组顺序稳定）。
 */

/**
 * 依据候选（判定依据 role=JUDGMENT / 检测依据 role=TESTING 共用一份过滤语义）： linkedCodes=reportNameStandardLinks 该角色关联的
 * standard code 集。**纯过滤，与 web 正典 `allStandards.filter { set.has(s.code) }` 同构**——空集（未选报告名称 /
 * success-but-empty / 拉取失败三路同形）→ 空候选 + 屏层提示「（该报告名称未关联标准）」。 2026-12-12 裁定：「退化全量」仅属样品四码表 object
 * links（Task 5），依据面不适用。
 */
fun candidatesForRole(
    all: List<InspectionStandard>,
    linkedCodes: Set<String>,
): List<InspectionStandard> = all.filter { it.code in linkedCodes }

/** 选中标准并集：每组=一条选中标准的 standardParameterLinks，跨组去重并成参数 code 集 （多条标准勾到同一参数时只出现一次）。 */
fun unionParamCodes(linkGroups: List<List<StandardParameterLink>>): Set<String> =
    linkGroups.flatten().map { it.inspectionParameterCode }.toSet()

/**
 * 检测参数候选三态优先级：**selectedUnion 非空→按其过滤；否则 reportLinked 非空→按其过滤； 否则全部**（选中标准并集 > 报告名称关联参数 >
 * 全部参数；优先级错置=Review Focus 钉面）。
 */
fun parameterCandidates(
    all: List<InspectionParameter>,
    selectedUnion: Set<String>,
    reportLinked: Set<String>,
): List<InspectionParameter> =
    when {
      selectedUnion.isNotEmpty() -> all.filter { it.code in selectedUnion }
      reportLinked.isNotEmpty() -> all.filter { it.code in reportLinked }
      else -> all
    }
