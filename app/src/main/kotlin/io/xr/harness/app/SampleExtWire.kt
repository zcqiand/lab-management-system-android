package io.xr.harness.app

import io.xr.harness.core.ApiGlue
import io.xr.harness.core.AuthError
import io.xr.harness.core.ReportNameRow
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.api.SamplesApi
import io.xr.lab.shared.models.UpdateSampleExtRequest

/** 报告名目录缝（swift APIGlue.reportNames 同位，M03.F01.I07）：页大小 200 镜像家族，Q1 裁定走 live 契约端点。 */
fun sampleExtReportNamesSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend (Int) -> List<ReportNameRow> {
  return { pageSize ->
    try {
      val resp =
          reportNamesApi(store, tokens)
              .reportNamesListReportNames(page = 1, pageSize = pageSize, keyword = null)
      requireOk(resp)
      // 生成契约 InspectionReportName 已退役 ext_fields（2026-12-01 用户裁定）→ extFields 恒空，
      // 补录门显式空态（ReportNameRow KDoc / SampleExtViewModel KDoc 在案）。
      resp.body().items.map { r ->
        ReportNameRow(code = r.code, fullName = r.fullName, templatePath = r.templatePath)
      }
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

/** 样品 ext 持久化缝（swift APIGlue.updateSampleExt 同位）：合并语义在 VM，端点收合并后全量 ext。 */
fun sampleExtPersistSeam(
    store: SessionStore,
    tokens: TokenHolder,
): suspend (String, Map<String, String>) -> Unit {
  return { id, ext ->
    try {
      val resp =
          samplesExtApi(store, tokens).samplesUpdateSampleExt(id, UpdateSampleExtRequest(ext = ext))
      requireOk(resp)
      Unit
    } catch (e: AuthError) {
      throw e
    } catch (e: Exception) {
      throw AuthError.Unreachable(e)
    }
  }
}

private fun reportNamesApi(
    store: SessionStore,
    tokens: TokenHolder,
): ReportNamesApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return ReportNamesApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens, ApiGlue.normalizeBaseURL(baseUrl)),
  )
}

private fun samplesExtApi(
    store: SessionStore,
    tokens: TokenHolder,
): SamplesApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return SamplesApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens, ApiGlue.normalizeBaseURL(baseUrl)),
  )
}
