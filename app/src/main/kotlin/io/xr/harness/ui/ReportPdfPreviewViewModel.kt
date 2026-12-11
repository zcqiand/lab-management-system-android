package io.xr.harness.ui

import io.xr.harness.core.GridManifest
import io.xr.harness.core.PrintApi
import io.xr.harness.core.ReportNameRow
import io.xr.harness.core.ReportTemplate
import io.xr.harness.core.ReportTemplateSeed
import io.xr.harness.core.RnParamLink
import io.xr.harness.core.TechReq
import io.xr.harness.core.TemplateAssembleInput
import io.xr.harness.core.TemplateParameter
import io.xr.harness.core.renderReportPdfWithCode
import io.xr.lab.shared.models.Sample
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.TestRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 报告 PDF 预览 VM（报告 PDF 预览 T5；react canonical ReportPreviewModal.renderPreview 链位级同构， T6 预览屏消费）。
 *
 * load 编排（顺序钉死）：并发 receiptLoad/reportNamesLoad/linksLoad/seedLoad → ReportTemplateSeed.init +
 * ReportTemplate.init → samplesLoad → 逐样品 recordsLoad → templatePathFor 门（isNullOrBlank，含 T3
 * deferred minor 的空串行）→ grid manifest 登记门 → assembleReport → flattenForDocx（applyComposedSampleName
 * 后的样品， ypmc 与 web 同源）→ renderReportPdfWithCode 三步链 → Ready。 任何缝抛错 → Error(e.message ?: "加载预览失败")，
 * fail-fast 不渲染（D6.1）；PrintError/PrintServiceUnreachable message 原样上浮。 CancellationException 透传（家族
 * VM 同款）。
 */
class ReportPdfPreviewViewModel(
    internal val receiptLoad: suspend (String) -> SampleReceipt,
    internal val samplesLoad: suspend (String) -> List<Sample>,
    internal val recordsLoad: suspend (String) -> List<TestRecord>,
    internal val reportNamesLoad: suspend () -> List<ReportNameRow>,
    internal val linksLoad: suspend () -> List<RnParamLink>,
    internal val seedLoad: suspend () -> Pair<List<TemplateParameter>, List<TechReq>>,
    internal val printApi: () -> PrintApi,
    internal val manifestsLoad: () -> Map<String, GridManifest>,
) {

  /** 三态：装载中 / 失败（message 原样上浮）/ 就绪（成品 PDF 字节 + print manifest 反查的模板 code）。 */
  sealed interface PdfState {
    data object Loading : PdfState

    data class Error(val message: String) : PdfState

    data class Ready(val pdfBytes: ByteArray, val templateCode: String) : PdfState
  }

  private val _state = MutableStateFlow<PdfState>(PdfState.Loading)
  val state: StateFlow<PdfState> = _state.asStateFlow()

  /** 当前单据样品（T6 ext 补录门消费：needsForm 判定取首样品 ext 覆盖面）。 */
  private val _samples = MutableStateFlow<List<Sample>>(emptyList())
  val samples: StateFlow<List<Sample>> = _samples.asStateFlow()

  /** 并发四取的落袋（coroutineScope 内 async 任一失败即整体抛出，fail-fast）。 */
  private data class MasterData(
      val receipt: SampleReceipt,
      val reportNames: List<ReportNameRow>,
      val links: List<RnParamLink>,
      val seed: Pair<List<TemplateParameter>, List<TechReq>>,
  )

  suspend fun load(receiptId: String) {
    _state.value = PdfState.Loading
    _samples.value = emptyList()
    try {
      val master = coroutineScope {
        val rReceipt = async { receiptLoad(receiptId) }
        val rNames = async { reportNamesLoad() }
        val rLinks = async { linksLoad() }
        val rSeed = async { seedLoad() }
        MasterData(rReceipt.await(), rNames.await(), rLinks.await(), rSeed.await())
      }
      ReportTemplateSeed.init(master.seed.first, master.seed.second)
      ReportTemplate.init(master.reportNames, master.links)

      val fetched = samplesLoad(receiptId)
      _samples.value = fetched
      val records = mutableListOf<TestRecord>()
      for (s in fetched) records += recordsLoad(s.id)

      val categoryCode = master.receipt.categoryCode
      // isNullOrBlank 而非 null 判定：T3 deferred minor——过滤晚到的行 templatePath 可能为空串
      val templatePath = ReportTemplate.templatePathFor(categoryCode)
      if (templatePath.isNullOrBlank()) {
        _state.value = PdfState.Error("当前报告类别（$categoryCode）暂无报告模板")
        return
      }
      // basename 去 .docx 后缀（react registeredBasename 同构）；GridManifestStore 登记面外 = 未登记
      val basename = templatePath.removeSuffix(".docx")
      val manifests = manifestsLoad()
      if (manifests[basename] == null) {
        _state.value = PdfState.Error("模板未登记")
        return
      }

      val displaySamples = applyComposedSampleName(fetched)
      val structured =
          ReportTemplate.assembleReport(
              TemplateAssembleInput(master.receipt, displaySamples, records)
          )
      val flat =
          ReportTemplate.flattenForDocx(
              categoryCode,
              basename,
              structured,
              displaySamples,
              records,
              manifests,
          )
      val (templateCode, bytes) = renderReportPdfWithCode(printApi(), basename, flat)
      _state.value = PdfState.Ready(bytes, templateCode)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      _samples.value = emptyList()
      _state.value = PdfState.Error(e.message ?: "加载预览失败")
    }
  }
}

/**
 * 预览用样品名合成（react ReportPreviewModal.applyComposedSampleName 位级同构）： 把首样品的 sampleName 合成成 `${model}
 * ${grade} ${brand}`——ext 补录值（sampleModel/sampleGrade/sampleBrand，历史数据迁移期）优先， 再回退内建字段； 空段滤除后 " "
 * 连接，三段全空原样返回。 不改 DB，只改本次预览用的内存列表（ypmc 与 web 同源）。
 */
internal fun applyComposedSampleName(samples: List<Sample>): List<Sample> {
  if (samples.isEmpty()) return samples
  val s0 = samples.first()
  val model = s0.ext["sampleModel"] ?: s0.model ?: ""
  val grade = s0.ext["sampleGrade"] ?: s0.grade ?: ""
  val brand = s0.ext["sampleBrand"] ?: s0.brand ?: ""
  val composed = listOf(model, grade, brand).filter { it.trim().isNotEmpty() }.joinToString(" ")
  if (composed.isEmpty()) return samples
  return listOf(s0.copy(sampleName = composed)) + samples.drop(1)
}
