package io.xr.harness

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.xr.harness.app.printApi
import io.xr.harness.app.reportPdfLinksSeam
import io.xr.harness.app.reportPdfReceiptSeam
import io.xr.harness.app.reportPdfReportNamesSeam
import io.xr.harness.app.reportPdfSeedSeam
import io.xr.harness.app.reportPreviewRecordsSeam
import io.xr.harness.app.reportPreviewSamplesSeam
import io.xr.harness.app.sampleExtPersistSeam
import io.xr.harness.app.sampleExtReportNamesSeam
import io.xr.harness.core.GridManifestStore
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.ui.ReportPdfPreviewViewModel
import io.xr.harness.ui.SampleExtViewModel
import io.xr.harness.ui.renderPdfPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 报告 PDF 预览屏（报告 PDF 预览 T6，M03.F09.I03 锚复用设计 D2；react ReportPreviewModal renderPreview 链 展示面同位）：全屏
 * overlay（ReceiptDetailScreen showPreview 先例形状），顶行「关闭」Button +「报告预览」 标题； VM state 分支
 * Loading→「生成预览中…」、Error→红字「预览失败：<message>」（message 原样上浮）、 Ready→renderPdfPages 页图 LazyColumn
 * 纵向滚动（设计 D5 首版无缩放手势/打印）。 ext 补录门照 ReportPreviewScreen 家族形状：装载完成后按首样品判 needsForm，缺则先补录后渲染，onSaved
 * 重跑 load （补录值进合成样品名）。
 */
// @entry M03.F09.I03 — 报告 PDF 预览（审核/批准队列行「预览」入口）
@Composable
internal fun ReportPdfPreviewScreen(
    receiptId: String,
    categoryCode: String,
    isProdBuild: Boolean,
    onClose: () -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val vm = remember {
    ReportPdfPreviewViewModel(
        receiptLoad = reportPdfReceiptSeam(store, tokens),
        samplesLoad = reportPreviewSamplesSeam(store, tokens),
        recordsLoad = reportPreviewRecordsSeam(store, tokens),
        reportNamesLoad = reportPdfReportNamesSeam(store, tokens, isProdBuild),
        linksLoad = reportPdfLinksSeam(store, tokens, isProdBuild),
        seedLoad = reportPdfSeedSeam(store, tokens, isProdBuild),
        printApi = { printApi(store, tokens, isProdBuild) },
        manifestsLoad = { GridManifestStore.loadAll { context.assets.open("templates/$it") } },
    )
  }
  val extVm = remember {
    SampleExtViewModel(
        reportNamesLoad = sampleExtReportNamesSeam(store, tokens),
        persist = sampleExtPersistSeam(store, tokens),
    )
  }
  val state by vm.state.collectAsState()
  val samples by vm.samples.collectAsState()
  val needsForm by extVm.needsForm.collectAsState()
  val extDidSave by extVm.didSave.collectAsState()

  // 门判定在预览装载后（ReportPreviewScreen 家族形状：load 挂起返回即 samples 已落袋）。
  LaunchedEffect(receiptId) {
    vm.load(receiptId)
    extVm.load(categoryCode, vm.samples.value.firstOrNull())
  }

  Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onClose) { Text(text = "关闭") }
      Text(text = "报告预览", style = MaterialTheme.typography.headlineMedium)
    }
    Spacer(modifier = Modifier.height(16.dp))
    when (val s = state) {
      is ReportPdfPreviewViewModel.PdfState.Ready ->
          if (needsForm && !extDidSave && samples.isNotEmpty()) {
            // 补录门：缺 key 先补录，不渲染页图；保存成功重跑链（AC 同款，合成样品名随 ext 更新）。
            SampleExtFormScreen(
                vm = extVm,
                sampleId = samples.first().id,
                onSaved = { scope.launch { vm.load(receiptId) } },
            )
          } else {
            PdfPagesColumn(pdfBytes = s.pdfBytes)
          }
      is ReportPdfPreviewViewModel.PdfState.Error ->
          Text(text = "预览失败：${s.message}", color = MaterialTheme.colorScheme.error)
      ReportPdfPreviewViewModel.PdfState.Loading -> Text(text = "生成预览中…")
    }
  }
}

/**
 * 页图列表（设计 D4）：PdfRenderer 逐页位图落 IO 线程（渲染失败红字呈错不崩），LazyColumn 纵向滚动， 页宽 对齐屏宽等比。 渲染中同文案「生成预览中…」（与 VM
 * 装载共用措辞，brief 钉）。
 */
@Composable
private fun ColumnScope.PdfPagesColumn(pdfBytes: ByteArray) {
  val context = LocalContext.current
  var pages by remember(pdfBytes) { mutableStateOf<List<ImageBitmap>?>(null) }
  var renderError by remember(pdfBytes) { mutableStateOf<String?>(null) }
  LaunchedEffect(pdfBytes) {
    pages =
        withContext(Dispatchers.IO) {
          runCatching { renderPdfPages(context, pdfBytes) }
              .onFailure { f -> renderError = f.message ?: "预览渲染失败" }
              .getOrNull()
        }
  }
  when {
    renderError != null -> Text(text = "预览失败：$renderError", color = MaterialTheme.colorScheme.error)
    pages == null -> Text(text = "生成预览中…")
    else ->
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
          items(pages.orEmpty()) { page ->
            Image(
                bitmap = page,
                contentDescription = "报告页",
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentScale = ContentScale.FillWidth,
            )
          }
        }
  }
}
