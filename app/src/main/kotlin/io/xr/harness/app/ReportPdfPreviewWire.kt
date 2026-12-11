package io.xr.harness.app

import io.ktor.client.call.body
import io.xr.harness.core.ApiGlue
import io.xr.harness.core.AuthError
import io.xr.harness.core.ReportNameRow
import io.xr.harness.core.RnParamLink
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TechReq
import io.xr.harness.core.TemplateParameter
import io.xr.harness.core.TokenHolder
import io.xr.lab.shared.api.InspectionDictionaryApi
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.api.TechnicalRequirementsApi
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.TechnicalRequirement

/**
 * 报告 PDF 预览缝组（报告 PDF 预览 T5；samples/records 复用 reportPreviewSamplesSeam/reportPreviewRecordsSeam
 * 不另设）。 print 缝见 app/PrintWire.kt `printApi(store, tokens, isProdBuild)`。 非 2xx 手解（生成 client 不抛）→
 * requireOk；传输层异常归一 AuthError.Unreachable（家族 seam 边界同款），VM 捕获落 Error 态。
 */

/** 接样单详情缝单件臂（ReceiptWire.receiptsDetailSeam 的 receipt 半边同形）。 */
fun reportPdfReceiptSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend (String) -> SampleReceipt {
  return { id ->
    try {
      val resp = pdfReceiptsApi(store, tokens).receiptsGetReceipt(id)
      requireOk(resp)
      resp.body()
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

/** 报告名称清单缝（react initReportTemplateData 的 reportNamesListReportNames 半边同位；页大小 200 镜像家族）。 */
fun reportPdfReportNamesSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend () -> List<ReportNameRow> {
  return {
    try {
      val resp =
          pdfReportNamesApi(store, tokens)
              .reportNamesListReportNames(page = 1, pageSize = 200, keyword = null)
      requireOk(resp)
      resp.body().items.map { r ->
        ReportNameRow(
            code = r.code,
            fullName = r.fullName,
            templatePath = r.templatePath,
            extFields = r.extFields ?: emptyList(),
        )
      }
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

/** RN→参数关联缝（react initReportTemplateData 的 reportNameParameterLinks 半边同位）。 */
fun reportPdfLinksSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend () -> List<RnParamLink> {
  return {
    try {
      val resp = pdfReportNamesApi(store, tokens).reportNamesListReportNameParameterLinks()
      requireOk(resp)
      resp.body().items.map { l ->
        RnParamLink(
            reportNameCode = l.reportNameCode,
            inspectionParameterCode = l.inspectionParameterCode,
        )
      }
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

/**
 * seed 缝（react initReportTemplateData→initReportTemplateSeed 生产路径同位）： 参数字典 + 技术要求一次取齐投影成
 * TemplateParameter/TechReq（限值 Int→Double 数值同域，comparison/valueType 取枚举 .value 文案）。
 */
fun reportPdfSeedSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend () -> Pair<List<TemplateParameter>, List<TechReq>> {
  return {
    try {
      val respParams =
          pdfDictionaryApi(store, tokens)
              .inspectionDictionaryListParameters(page = 1, pageSize = 200, keyword = null)
      requireOk(respParams)
      val respReqs = pdfTechReqsApi(store, tokens).technicalRequirementsListTechnicalRequirements()
      requireOk(respReqs)
      val parameters = respParams.body().items.map { TemplateParameter(it.code, it.name) }
      val techReqs = respReqs.body().map(::toTechReq)
      Pair(parameters, techReqs)
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

/** 生成模型 TechnicalRequirement → core TechReq 投影（mockResult/requirement 渲染消费面单源）。 */
private fun toTechReq(r: TechnicalRequirement): TechReq =
    TechReq(
        inspectionParameterCode = r.inspectionParameterCode,
        valueType = r.valueType.value,
        minValue = r.minValue?.toDouble(),
        maxValue = r.maxValue?.toDouble(),
        comparison = r.comparison?.value,
        grade = r.grade,
        sieve = r.sieve,
        remark = r.remark,
    )

private fun pdfReceiptsApi(
    store: SessionStore,
    tokens: TokenHolder,
): io.xr.lab.shared.api.ReceiptsApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return io.xr.lab.shared.api.ReceiptsApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens),
  )
}

private fun pdfReportNamesApi(
    store: SessionStore,
    tokens: TokenHolder,
): ReportNamesApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return ReportNamesApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens),
  )
}

private fun pdfDictionaryApi(
    store: SessionStore,
    tokens: TokenHolder,
): InspectionDictionaryApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return InspectionDictionaryApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens),
  )
}

private fun pdfTechReqsApi(
    store: SessionStore,
    tokens: TokenHolder,
): TechnicalRequirementsApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return TechnicalRequirementsApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens),
  )
}
