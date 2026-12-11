package io.xr.harness.app

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.xr.harness.core.ApiGlue
import io.xr.harness.core.PrintApi
import io.xr.harness.core.PrintError
import io.xr.harness.core.PrintManifestItem
import io.xr.harness.core.PrintServiceUnreachable
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.printBaseUrl
import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** 5xx 起算线（react assertPrintOk `res.status >= 500` 同构；detekt MagicNumber 提名常量）。 */
private const val SERVER_ERROR_FLOOR = 500

/** print manifest 清单行 DTO（契约 name/version 前端不消费，ApiGlue.json ignoreUnknownKeys 收编）。 */
@Serializable private data class PrintManifestDto(val code: String, val fileName: String)

/** print schema 响应 DTO（契约 {code, fieldKeys}；code 不消费）。 */
@Serializable private data class PrintSchemaDto(val fieldKeys: List<String> = emptyList())

/**
 * print 直连 client（报告 PDF 预览 T4；app 面 ktor 实现，不进 JVM 单测）。 三端点： GET /api/print/templates、GET
 * /api/print/templates/{code}/schema、POST /api/print/render （Content-Type application/json，body
 * {templateCode, fields}；成功 200 读 bytes）。
 *
 * store 形参为调用面形状（与 reportPreviewSamplesSeam 等家族 seam 对称，T5 组装处同款）； print 基址不走 store.baseUrl——print
 * 不入 KnownBackends（独立渲染器），基址按设计 D6.2 经 printBaseUrl(isProdBuild) 固定映射独立解析，无 prefs 面。
 *
 * 错误映射照 react assertPrintOk：!ok → 解 {message}；status≥500 或解不动 → PrintServiceUnreachable； 否则
 * PrintError(message)。传输层异常归一 PrintServiceUnreachable（seam 边界同款）。 print 401 走
 * PrintError(UNAUTHORIZED message) 上浮，不触发 Auth bearer 刷新——bearer 插件仅在 401 时按 loadTokens 重试同
 * token，无害。
 */
fun printApi(store: SessionStore, tokens: TokenHolder, isProdBuild: Boolean): PrintApi {
  // store 形参仅占调用面形状（见 KDoc）：print 基址独立于会话后端选择，此处无消费位。
  return KtorPrintApi(
      baseUrl = printBaseUrl(isProdBuild),
      client = HttpClient(ApiGlue.httpClientEngine(), ApiGlue.bearerClientConfig(tokens)),
  )
}

/** ktor 直连实现（private，随 printApi 调用生灭；client 生命周期归调用方组装节奏，家族 seam 同款）。 */
private class KtorPrintApi(
    private val baseUrl: String,
    private val client: HttpClient,
) : PrintApi {

  override suspend fun templates(): List<PrintManifestItem> = guarding {
    val res = client.get("$baseUrl/api/print/templates")
    assertPrintOk(res)
    ApiGlue.json.decodeFromString<List<PrintManifestDto>>(res.bodyAsText()).map {
      PrintManifestItem(code = it.code, fileName = it.fileName)
    }
  }

  override suspend fun schema(templateCode: String): List<String> = guarding {
    val res = client.get("$baseUrl/api/print/templates/${urlEncode(templateCode)}/schema")
    assertPrintOk(res)
    ApiGlue.json.decodeFromString<PrintSchemaDto>(res.bodyAsText()).fieldKeys
  }

  override suspend fun render(templateCode: String, fields: Map<String, String>): ByteArray =
      guarding {
        val payload = buildJsonObject {
          put("templateCode", templateCode)
          put("fields", JsonObject(fields.mapValues { JsonPrimitive(it.value) }))
        }
        val res =
            client.post("$baseUrl/api/print/render") {
              contentType(ContentType.Application.Json)
              setBody(payload.toString())
            }
        assertPrintOk(res)
        res.body()
      }

  /** 传输层异常归一 PrintServiceUnreachable；print 语义错误原样穿透（seam 边界同款）。 */
  private inline fun <T> guarding(block: () -> T): T =
      try {
        block()
      } catch (e: PrintError) {
        throw e
      } catch (e: PrintServiceUnreachable) {
        throw e
      } catch (e: Exception) {
        throw PrintServiceUnreachable(e)
      }

  /** print 响应非 2xx 归一（react assertPrintOk 位级同构）：5xx 或错误体不可解析=不可达；4xx message 原样上浮。 */
  private suspend fun assertPrintOk(res: HttpResponse) {
    if (res.status.isSuccess()) return
    val message = runCatching {
      (ApiGlue.json.parseToJsonElement(res.bodyAsText()).jsonObject["message"] as? JsonPrimitive)
          ?.takeIf { it.isString }
          ?.content
    }
        .getOrNull()
    if (res.status.value >= SERVER_ERROR_FLOOR || message == null) {
      throw PrintServiceUnreachable()
    }
    throw PrintError(message)
  }

  private fun urlEncode(raw: String): String = URLEncoder.encode(raw, Charsets.UTF_8)
}
