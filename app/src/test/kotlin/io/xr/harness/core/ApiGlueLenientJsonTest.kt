package io.xr.harness.core

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.xr.lab.shared.infrastructure.ApiClient
import io.xr.lab.shared.infrastructure.HttpResponse
import io.xr.lab.shared.infrastructure.RequestConfig
import io.xr.lab.shared.infrastructure.RequestMethod
import io.xr.lab.shared.infrastructure.wrap
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 生成 client 反序列化容差测试（无 @fn 锚——infra 不挂功能 ID）。 根因（2026-12-11 lab live 实证）：生成 ApiClient 装默认严格 kotlinx
 * Json（`json()`，ignoreUnknownKeys=false），后端在 receipts 列表条目多返 `"ext":{}` 未知键 → 解码即炸 （"Encountered an
 * unknown key 'ext'"）；swift Codable / RN TS / flutter 对未知键天然忽略，家族「前端不可区分」容差要求 android 同等宽容。
 * 修复：ApiClient.kt 装 lenient Json + gen-shared.sh 后处理同步（未来 regen 复现同一行）；测试走 ApiClient
 * 子类打真请求管道，守住生成区不再回退严格 Json。
 */
class ApiGlueLenientJsonTest {

  /** 后端 receipts 实返形状的切片：已知键 + 未知键 ext。 */
  @Serializable data class Probe(val code: String, val flowStatus: String? = null)

  private fun mockEngine(): HttpClientEngine = MockEngine { _ ->
    respond(
        content = """{"code":"IP-0178","flowStatus":"task_assigned","ext":{}}""",
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )
  }

  /** 复用生成 ApiClient 全套装配（含其内部 ContentNegotiation 配置——被测面本体）。 */
  private class ProbeClient(engine: HttpClientEngine) :
      ApiClient(baseUrl = "http://mock", httpClientEngine = engine) {
    suspend fun probe(): HttpResponse<Probe> =
        request(
                RequestConfig<Probe>(
                    method = RequestMethod.GET,
                    path = "/probe",
                    requiresAuthentication = false,
                ),
                authNames = emptyList(),
            )
            .wrap()
  }

  @Test
  fun `生成 client 未知键可解——家族前端不可区分容差`() {
    val body = runBlocking { ProbeClient(mockEngine()).probe().body() }
    assertEquals("IP-0178", body.code)
  }

  @Test
  fun `ApiGlue json 手解单源同样吃未知键`() {
    val decoded =
        ApiGlue.json
            .decodeFromString(
                Probe.serializer(),
                """{"code":"IP-0178","ext":{},"unknownFuture":123}""",
            )
            .code
    assertEquals("IP-0178", decoded)
    // 反证：默认严格 Json 同输入必炸（ktor 若改默认此断言先红，提示重评生成区补丁必要性）
    val strictThrows = runCatching {
      Json {}
          .decodeFromString(
              Probe.serializer(),
              """{"code":"IP-0178","ext":{}}""",
          )
          .code
    }
    assertTrue(strictThrows.isFailure, "kotlinx 默认 Json 已转为忽略未知键？则生成区补丁可退役，重评本测试")
  }
}
