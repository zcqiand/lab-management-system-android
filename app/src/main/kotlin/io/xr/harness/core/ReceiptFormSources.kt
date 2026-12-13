package io.xr.harness.core

import io.xr.lab.shared.api.InspectionDictionaryApi
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.models.InspectionParameter
import io.xr.lab.shared.models.InspectionReportName
import io.xr.lab.shared.models.InspectionStandard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 三源字典分页常量（spec 2026-12-12「三源字典启动加载」，门控与容错同 web REQ-2026-040）。 parameters=1000 钉死：>500 条，拉小了高位编码参数
 * IP-0548.. 被分页截断勾不到（实付坑）。
 */
const val SOURCE_PAGE_SIZE_REPORT_NAMES = 200
const val SOURCE_PAGE_SIZE_STANDARDS = 200
const val SOURCE_PAGE_SIZE_PARAMETERS = 1000

/** 接样单表单三源字典快照。failed=三源任一失败（非 2xx 或网络异常）→ 合并错误条，表单仍可用（不停加载态，web 同构）。 */
data class ReceiptFormSources(
    val reportNames: List<InspectionReportName>,
    val standards: List<InspectionStandard>,
    val parameters: List<InspectionParameter>,
    val failed: Boolean,
)

/**
 * 三源字典启动装载：report-names / standards / parameters 各拉一页（page=1，常量 pageSize）。 每源独立容错→空列表 +
 * failed=true—— **`requireOk` 在此不适用**（容错不抛：任一源失败不得阻断其余两源），直接取 `resp.success` 分支。 三源并行装载 （2026-12-13
 * 扫尾批 T2①，web Promise.all 同构）：async 全数在途，尾部 awaitAll 汇合——原顺序装载的串行墙撤除。 显式 Dispatchers.Default：调用方可能落
 * runBlocking/单线程事件循环（测试），继承上下文会退化回串行。
 */
suspend fun loadReceiptFormSources(
    reportNames: ReportNamesApi,
    dictionary: InspectionDictionaryApi,
): ReceiptFormSources = coroutineScope {
  val namesDeferred =
      async(Dispatchers.Default) {
        loadSource {
          val resp =
              reportNames.reportNamesListReportNames(
                  page = 1,
                  pageSize = SOURCE_PAGE_SIZE_REPORT_NAMES,
              )
          if (resp.success) resp.body().items else null
        }
      }
  val standardsDeferred =
      async(Dispatchers.Default) {
        loadSource {
          val resp =
              dictionary.inspectionDictionaryListStandards(
                  page = 1,
                  pageSize = SOURCE_PAGE_SIZE_STANDARDS,
              )
          if (resp.success) resp.body().items else null
        }
      }
  val parametersDeferred =
      async(Dispatchers.Default) {
        loadSource {
          val resp =
              dictionary.inspectionDictionaryListParameters(
                  page = 1,
                  pageSize = SOURCE_PAGE_SIZE_PARAMETERS,
              )
          if (resp.success) resp.body().items else null
        }
      }
  val (names, namesOk) = namesDeferred.await()
  val (standards, standardsOk) = standardsDeferred.await()
  val (parameters, parametersOk) = parametersDeferred.await()

  ReceiptFormSources(
      reportNames = names,
      standards = standards,
      parameters = parameters,
      failed = !(namesOk && standardsOk && parametersOk),
  )
}

/**
 * 单源容错装载：块返回 null=非 2xx（生成 client 不抛，resp.success 分支）→ 空列表 + failed； 块抛非取消异常（网络/解码）→ 同法。
 * CancellationException 原样重抛（禁吞协程取消，ApiGlue 同款纪律）。runCatching 而非裸 catch——detekt
 * TooGenericExceptionCaught/SwallowedException 在案。
 */
private suspend fun <T> loadSource(block: suspend () -> List<T>?): Pair<List<T>, Boolean> =
    runCatching {
      block()
    }
    .fold(
        onSuccess = { items -> if (items != null) items to true else emptyList<T>() to false },
        onFailure = { e ->
          if (e is CancellationException) throw e
          emptyList<T>() to false
        },
    )
