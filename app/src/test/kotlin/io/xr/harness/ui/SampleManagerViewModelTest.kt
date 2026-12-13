package io.xr.harness.ui

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.xr.harness.Fn
import io.xr.harness.core.PreferencesStore
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.TokenStoring
import io.xr.lab.shared.api.InspectionCatalogApi
import io.xr.lab.shared.api.ReportNameInterfacesApi
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.api.SamplesApi
import io.xr.lab.shared.models.FlowStatus
import io.xr.lab.shared.models.SampleReceipt
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 样品管理 VM 测试（spec 2026-12-12「样品管理分区」钉面：编号自增 / object links 失败退化全量 / links 成功空集=空选项 / save body
 * 原样发（ext 与显式空串）/ delete 204 后样品刷新 / 界面 schema 挂载解析）。
 *
 * 网络面：MockEngine 注入生成 API 真 wire（ReceiptFormViewModelTest 同形），四 API 同 engine 路由； 请求体经 ApiClient 默认
 * ContentNegotiation（explicitNulls=false）真实序列化后捕获。 退化全量裁定（2026-12-12 用户钉，仅属样品四码表）：links
 * 拉取失败→不过滤全量；成功空集→空选项。
 */
class SampleManagerViewModelTest {

  private companion object {
    const val FAKE_BASE = "http://mock"
    const val NOW = "2026-12-13T00:00:00Z"

    /** SampleReceipt 必填字段最小构造（commissionCode=样品编号前缀真源）。 */
    val RECEIPT =
        SampleReceipt(
            id = "r-1",
            tenantId = "t-1",
            contractId = "c-1",
            commissionCode = "WT-1",
            commissionDate = "2026-12-13",
            categoryCode = "RN-1",
            receivedBy = "alice",
            sampleSource = "施工送检",
            testCategory = "委托检验",
            flowStatus = FlowStatus.receiving,
            flowHistory = emptyList(),
            createdAt = NOW,
            updatedAt = NOW,
        )
  }

  /** Sample 最小 JSON（必填：id/tenantId/receiptId/sampleCode/ext/createdAt/updatedAt）。 */
  private fun sampleJson(id: String, code: String): String =
      """{"id":"$id","tenantId":"t-1","receiptId":"r-1","sampleCode":"$code","ext":{},""" +
          """"createdAt":"$NOW","updatedAt":"$NOW"}"""

  /** 分页列表壳。 */
  private fun listJson(vararg items: String): String =
      """{"items":[${items.joinToString(",")}],"page":1,"pageSize":200,"total":${items.size}}"""

  /** 码表行最小 JSON（四码表 models/specs/grades/brands 同形状；objCode=null 缺键——不落 "null" 字符串伪影）。 */
  private fun catalogItemJson(code: String, name: String, objCode: String?): String {
    val objJson = if (objCode == null) "" else ""","inspectionObjectCode":"$objCode""""
    return """{"code":"$code","tenantId":"t-1","name":"$name","sortOrder":1,"createdAt":"$NOW",""" +
        """"updatedAt":"$NOW"$objJson}"""
  }

  /** 报告名称界面最小 JSON（config.fields 即表单 schema）。 */
  private fun interfaceJson(code: String, fieldsJson: String): String =
      """{"code":"$code","version":1,"createdAt":"$NOW","updatedAt":"$NOW",""" +
          """"config":{"fields":[$fieldsJson]}}"""

  /** 路由引擎壳：method+path→(status, bodies 顺序响应)；带体请求逐条捕获；未命中 404。 */
  private class RoutedApi {
    private data class Entry(
        val method: HttpMethod,
        val path: String,
        val status: HttpStatusCode,
        val bodies: List<String>,
    )

    private data class Captured(val method: HttpMethod, val path: String, val body: String)

    private val entries = mutableListOf<Entry>()
    private val cursors = mutableMapOf<Entry, Int>()
    private val captured = Collections.synchronizedList(mutableListOf<Captured>())

    fun on(
        method: HttpMethod,
        path: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        vararg bodies: String,
    ) {
      entries += Entry(method, path, status, if (bodies.isEmpty()) listOf("") else bodies.toList())
    }

    /** 第 index 笔 method+path 捕获的请求体（save/delete body 断言用）；无捕获抛 IndexOutOfBounds。 */
    fun bodyOf(method: HttpMethod, path: String, index: Int = 0): String =
        captured.filter { it.method == method && it.path == path }[index].body

    fun engine(): HttpClientEngine = MockEngine { request ->
      val entry =
          synchronized(entries) {
            entries.firstOrNull {
              it.method == request.method && it.path == request.url.encodedPath
            }
          }
      if (entry == null) {
        respond(
            content = """{"code":"NOT_FOUND","message":"no route"}""",
            status = HttpStatusCode.NotFound,
            headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
      } else {
        val text = (request.body as? TextContent)?.text
        if (text != null) {
          captured.add(Captured(request.method, request.url.encodedPath, text))
        }
        val idx =
            synchronized(cursors) {
              val c = cursors.getOrDefault(entry, 0).coerceAtMost(entry.bodies.size - 1)
              cursors[entry] = c + 1
              c
            }
        respond(
            content = entry.bodies[idx],
            status = entry.status,
            headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
      }
    }
  }

  private class MemPrefs : PreferencesStore {
    val map = mutableMapOf<String, String>()

    override fun getString(key: String): String? = map[key]

    override fun putString(key: String, value: String) {
      map[key] = value
    }

    override fun remove(key: String) {
      map.remove(key)
    }
  }

  private class MemTokens : TokenStoring {
    override fun loadAccess(): String? = null

    override fun loadRefresh(): String? = null

    override fun save(accessToken: String?, refreshToken: String?) {
      // 测试不发真网络，token 存取不入库（占位实现体）
    }
  }

  /** VM 工厂：四生成 API 强制走注入 engine（store/tokens 只喂默认构造路径，测试不触发）。 */
  private fun newVm(engine: HttpClientEngine): SampleManagerViewModel =
      SampleManagerViewModel(
          store = SessionStore(MemPrefs(), MemTokens()),
          tokens = TokenHolder(),
          receipt = RECEIPT,
          isProdBuild = false,
          apis =
              SampleManagerApis(
                  samples = SamplesApi(FAKE_BASE, engine),
                  catalog = InspectionCatalogApi(FAKE_BASE, engine),
                  reportNames = ReportNamesApi(FAKE_BASE, engine),
                  reportNameInterfaces = ReportNameInterfacesApi(FAKE_BASE, engine),
              ),
      )

  /** 轮询等待异步段落完成（VM 内部 scope 跑，测试侧 deadline 轮询）。 */
  private fun awaitUntil(timeoutMs: Long = 10_000, cond: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!cond()) {
      if (System.currentTimeMillis() > deadline) {
        error("awaitUntil 超时")
      }
      Thread.sleep(10)
    }
  }

  /** 样品表单值（15 字段，supplyUnit 可留空串——显式 "" 钉面）。 */
  private fun form(
      sampleCode: String = "WT-1-S1",
      supplyUnit: String = "",
      model: String = "HRB400",
  ): SampleFormValues =
      SampleFormValues(
          sampleCode = sampleCode,
          sampleName = "螺纹钢",
          model = model,
          specification = "Φ25",
          grade = "二级",
          brand = "品牌甲",
          manufacturer = "钢厂甲",
          structuralPart = "一层柱",
          representQuantity = "60t",
          sampleQuantity = "3 根",
          batchNumber = "GB2024-0832",
          supplyUnit = supplyUnit,
          arrivalDate = "2026-12-12",
          samplingDate = "2026-12-12",
          remark = "",
      )

  @Test
  @Fn(["M03.F03.I01"])
  fun `reload 按 receiptId 拉样品列表且 nextSampleCode 按 commissionCode 自增`() {
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/samples",
        bodies = arrayOf(listJson(sampleJson("s-1", "WT-1-S1"), sampleJson("s-2", "WT-1-S2"))),
    )
    val vm = newVm(api.engine())
    assertEquals("WT-1-S1", vm.nextSampleCode(), "空列表首样=S1（纯计数，不网络）")

    vm.reload()
    awaitUntil { vm.samples.value.size == 2 }
    assertEquals("WT-1-S2", vm.samples.value[1].sampleCode)
    assertEquals("WT-1-S3", vm.nextSampleCode(), "编号=commissionCode-S(已有数+1)")
  }

  @Test
  fun `object links 500——四码表退化全量不过滤`() {
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/catalog/models",
        bodies =
            arrayOf(
                listJson(
                    catalogItemJson("M-1", "C30", "OBJ-A"),
                    catalogItemJson("M-2", "C40", "OBJ-B"),
                )
            ),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/specs",
        bodies = arrayOf(listJson(catalogItemJson("SP-1", "Φ25", "OBJ-B"))),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/grades",
        bodies = arrayOf(listJson(catalogItemJson("G-1", "二级", "OBJ-A"))),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/brands",
        bodies = arrayOf(listJson(catalogItemJson("B-1", "品牌甲", null))),
    )
    // links 拉取失败（500）→ null=不过滤（2026-12-12 裁定退化全量）
    api.on(
        HttpMethod.Get,
        "/api/report-names/links/object",
        status = HttpStatusCode.InternalServerError,
    )

    val vm = newVm(api.engine())
    val flow = vm.dictOptions("RN-1")
    awaitUntil { !flow.value.loading }
    assertEquals(listOf("C30", "C40"), flow.value.models, "links 失败→全量不过滤（OBJ-A/OBJ-B 都在）")
    assertEquals(listOf("Φ25"), flow.value.specifications)
    assertEquals(listOf("二级"), flow.value.grades)
    assertEquals(listOf("品牌甲"), flow.value.brands)
  }

  @Test
  fun `object links 成功空集——四码表空选项如实呈现`() {
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/catalog/models",
        bodies =
            arrayOf(
                listJson(
                    catalogItemJson("M-1", "C30", "OBJ-A"),
                    catalogItemJson("M-2", "C30", "OBJ-B"),
                )
            ),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/specs",
        bodies = arrayOf(listJson(catalogItemJson("SP-1", "Φ25", "OBJ-A"))),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/grades",
        bodies = arrayOf(listJson(catalogItemJson("G-1", "二级", "OBJ-A"))),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/brands",
        bodies = arrayOf(listJson(catalogItemJson("B-1", "品牌甲", "OBJ-A"))),
    )
    // links 成功但空集→过滤集空→空选项（过滤语义如实呈现，不退化全量）
    api.on(HttpMethod.Get, "/api/report-names/links/object", bodies = arrayOf(listJson()))

    val vm = newVm(api.engine())
    val flow = vm.dictOptions("RN-1")
    awaitUntil { !flow.value.loading }
    assertTrue(flow.value.models.isEmpty(), "links 成功空集→空选项")
    assertTrue(flow.value.specifications.isEmpty())
    assertTrue(flow.value.grades.isEmpty())
    assertTrue(flow.value.brands.isEmpty())
  }

  @Test
  fun `dict options 跨对象重名去重保序且按关联集过滤`() {
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/catalog/models",
        bodies =
            arrayOf(
                listJson(
                    catalogItemJson("M-1", "C30", "OBJ-A"),
                    catalogItemJson("M-2", "C30", "OBJ-B"),
                    catalogItemJson("M-3", "C40", "OBJ-B"),
                )
            ),
    )
    api.on(HttpMethod.Get, "/api/catalog/specs", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/grades", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/brands", bodies = arrayOf(listJson()))
    api.on(
        HttpMethod.Get,
        "/api/report-names/links/object",
        bodies = arrayOf(listJson("""{"inspectionObjectCode":"OBJ-B","reportNameCode":"RN-1"}""")),
    )

    val vm = newVm(api.engine())
    val flow = vm.dictOptions("RN-1")
    awaitUntil { !flow.value.loading }
    assertEquals(
        listOf("C30", "C40"),
        flow.value.models,
        "只留 OBJ-B 关联行；跨对象重名 C30 去重保首现序",
    )
  }

  @Test
  @Fn(["M03.F03.I03"])
  fun `save create——body 原样发 ext 与显式空串且成功后样品刷新`() {
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/samples",
        bodies = arrayOf(listJson(sampleJson("s-1", "WT-1-S1"))),
    )
    api.on(HttpMethod.Post, "/api/samples", bodies = arrayOf(sampleJson("s-1", "WT-1-S1")))

    val vm = newVm(api.engine())
    var done = false
    vm.save(form(supplyUnit = ""), ext = mapOf("cure" to "自然养护"), editingId = null) { done = it }
    awaitUntil { done }
    assertTrue(done, "成功路径回调 onResult(true)（2026-12-13 扫尾批 T6①：awaitUntil 只等回调到达，成败须显式钉）")

    val body = Json.parseToJsonElement(api.bodyOf(HttpMethod.Post, "/api/samples")).jsonObject
    assertEquals("WT-1-S1", body["sampleCode"]?.jsonPrimitive?.content, "sampleCode 必填上 wire")
    assertEquals("r-1", body["receiptId"]?.jsonPrimitive?.content, "payload 含 receiptId")
    assertEquals(
        "自然养护",
        body["ext"]!!.jsonObject["cure"]?.jsonPrimitive?.content,
        "ext 原样上 wire（web {...form, ext, receiptId} 同构）",
    )
    assertEquals(
        "",
        body["supplyUnit"]?.jsonPrimitive?.content,
        "空值=显式空串 \"\"（样品正典可清空，不省键）",
    )
    awaitUntil { vm.samples.value.size == 1 }
    assertEquals("WT-1-S1", vm.samples.value[0].sampleCode, "save 成功后样品列表刷新")
  }

  @Test
  @Fn(["M03.F03.I04"])
  fun `save update——走 PUT 且 body 同形状原样发`() {
    val api = RoutedApi()
    api.on(HttpMethod.Get, "/api/samples", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Put, "/api/samples/s-1", bodies = arrayOf(sampleJson("s-1", "WT-1-S1")))

    val vm = newVm(api.engine())
    var done = false
    vm.save(
        form(sampleCode = "WT-1-S1-renamed", supplyUnit = "供货单位甲"),
        ext = emptyMap(),
        editingId = "s-1",
    ) {
      done = it
    }
    awaitUntil { done }
    assertTrue(done, "成功路径回调 onResult(true)（T6① 同款钉面）")

    val body = Json.parseToJsonElement(api.bodyOf(HttpMethod.Put, "/api/samples/s-1")).jsonObject
    assertEquals("WT-1-S1-renamed", body["sampleCode"]?.jsonPrimitive?.content)
    assertEquals("r-1", body["receiptId"]?.jsonPrimitive?.content, "update payload 同样含 receiptId")
    assertEquals("供货单位甲", body["supplyUnit"]?.jsonPrimitive?.content)
    assertTrue(body.containsKey("ext"), "ext 空 map 也显式上 wire（web 同构）")
  }

  @Test
  fun `save sampleCode 空白——不发起请求直接回调`() {
    val api = RoutedApi()
    api.on(HttpMethod.Get, "/api/samples", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Post, "/api/samples", bodies = arrayOf(sampleJson("s-1", "WT-1-S1")))

    val vm = newVm(api.engine())
    var called = false
    vm.save(form(sampleCode = "   "), ext = emptyMap(), editingId = null) { called = true }
    assertTrue(called, "必填缺同步回调（web 保存钮 disabled 同构；onResult(false) 失败可视由 T6 消费）")
    assertThrows(IndexOutOfBoundsException::class.java) {
      api.bodyOf(HttpMethod.Post, "/api/samples")
    }
  }

  @Test
  @Fn(["M03.F03.I05"])
  fun `delete 204——样品列表刷新`() {
    val api = RoutedApi()
    // 首次 GET=删前 1 样；delete 后 refreshSamples 二次 GET=空
    api.on(
        HttpMethod.Get,
        "/api/samples",
        bodies = arrayOf(listJson(sampleJson("s-1", "WT-1-S1")), listJson()),
    )
    api.on(HttpMethod.Delete, "/api/samples/s-1", status = HttpStatusCode.NoContent)

    val vm = newVm(api.engine())
    vm.reload()
    awaitUntil { vm.samples.value.size == 1 }

    var done = false
    vm.delete("s-1") { done = it }
    awaitUntil { done }
    assertTrue(done, "成功路径回调 onResult(true)（T6① 同款钉面）")
    assertTrue(vm.samples.value.isEmpty(), "delete 204→samples 刷新为空（onDone 前完成）")
  }

  @Test
  fun `interfaceFields——links 找挂载界面并解析 config fields`() {
    val api = RoutedApi()
    api.on(HttpMethod.Get, "/api/samples", bodies = arrayOf(listJson()))
    api.on(
        HttpMethod.Get,
        "/api/report-name-interfaces",
        bodies =
            arrayOf(
                listJson(
                    interfaceJson(
                        "IF-1",
                        """{"field":"cure","label":"养护条件","type":"select",""" +
                            """"options":["自然养护","标准养护"],"defaultValue":"自然养护"}""",
                    ),
                    interfaceJson("IF-2", """{"field":"x","label":"甲","type":"input"}"""),
                )
            ),
    )
    api.on(
        HttpMethod.Get,
        "/api/report-name-interfaces/links",
        bodies =
            arrayOf(listJson("""{"reportNameCode":"RN-1","reportNameInterfaceCode":"IF-1"}""")),
    )

    val vm = newVm(api.engine())
    awaitUntil { vm.interfaceFields("RN-1").isNotEmpty() }
    val fields = vm.interfaceFields("RN-1")
    assertEquals(listOf("cure"), fields.map { it.field })
    assertEquals(listOf("自然养护", "标准养护"), fields[0].options)
    assertEquals("自然养护", fields[0].defaultValue)
    assertTrue(vm.interfaceFields("RN-2").isEmpty(), "未挂界面报告名称→空扩展属性")
  }

  @Test
  @Fn(["M03.F03.I01"])
  fun `四码表界面三面走 rules 基址 samples 走会话基址（T7 live 实修钉面）`() {
    // live 首航指纹（2026-12-13）：rules 域直连改造后 nextjs 无同名 route，
    // catalog/report-names/report-name-interfaces 打会话基址=catch-all HTML→静默空选项。
    // 钉面：samples 留会话基址；catalog/links/interfaces 三面=rulesBaseUrl(dev=10.0.2.2:5214)。
    val seen = Collections.synchronizedList(mutableListOf<String>())
    val engine = MockEngine { request ->
      seen.add("${request.url.host}:${request.url.port}${request.url.encodedPath}")
      respond(
          content = """{"items":[]}""",
          status = HttpStatusCode.OK,
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    val store = SessionStore(MemPrefs(), MemTokens())
    store.saveConfig("http://session-host:5201")
    val apis =
        sampleManagerApis(store, TokenHolder(), isProdBuild = false, httpClientEngine = engine)
    runBlocking {
      apis.catalog.catalogListModels(page = 1, pageSize = 200)
      apis.reportNames.reportNamesListObjectReportNameLinks(reportNameCode = "RN-1")
      apis.reportNameInterfaces.reportNameInterfacesListReportNameInterfaces(
          page = 1,
          pageSize = 200,
      )
      apis.samples.samplesListSamples(page = 1, pageSize = 200, receiptId = "r-1")
    }
    assertTrue(
        seen.any { it == "10.0.2.2:5214/api/catalog/models" },
        "catalog/models 须走 rules 基址，实际=$seen",
    )
    assertTrue(
        seen.any { it == "10.0.2.2:5214/api/report-names/links/object" },
        "report-names object links 须走 rules 基址，实际=$seen",
    )
    assertTrue(
        seen.any { it.startsWith("10.0.2.2:5214/api/report-name-interfaces") },
        "report-name-interfaces 须走 rules 基址，实际=$seen",
    )
    assertTrue(
        seen.any { it == "session-host:5201/api/samples" },
        "samples 须走会话基址，实际=$seen",
    )
    assertTrue(
        seen.none { it.startsWith("session-host") && it.contains("catalog") },
        "catalog 不得走会话基址",
    )
  }

  @Test
  @Fn(["M03.F03.I01"])
  fun `rules 码表响应缺 tenantId 无垫照样解析且透传不注入（tenantId 摘键后垫死因消失）`() {
    // 前史（T7 live 实修二，2026-12-13）：shared 契约曾钉四码表 tenantId 必填，rules 平台级
    // 码表响应剥键→strict 解析炸→容错垫在 engine 层逐项补 `"tenantId":""`。2026-12-13 人裁
    // 摘键（shared 4d42191）：生成模型已无 tenantId 字段，垫无对象随裁定撤。钉面：
    // ①缺 tenantId 的 rules 码表响应 DTO 照样解析出码表行（无该字段即无 MissingFieldException）；
    // ②响应体原样透传——不得再注入 tenantId 缺省键（垫在时会注入=红，撤垫后转绿）。
    val engine = MockEngine { request ->
      val body =
          if (request.url.encodedPath.startsWith("/api/catalog/")) {
            listJson(
                """{"code":"M-1","name":"硅酸盐水泥","sortOrder":1,"createdAt":"$NOW",""" +
                    """"updatedAt":"$NOW","inspectionObjectCode":"OBJ-SP01-P1","id":"M-1"}"""
            )
          } else {
            """{"items":[]}"""
          }
      respond(
          content = body,
          status = HttpStatusCode.OK,
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    val store = SessionStore(MemPrefs(), MemTokens())
    store.saveConfig("http://session-host:5201")
    val apis =
        sampleManagerApis(store, TokenHolder(), isProdBuild = false, httpClientEngine = engine)
    runBlocking {
      val resp = apis.catalog.catalogListModels(page = 1, pageSize = 200)
      assertEquals(
          "硅酸盐水泥",
          resp.body().items.single().name,
          "缺 tenantId 的 rules 码表响应须解析出码表行",
      )
      val raw = apis.catalog.catalogListModels(page = 1, pageSize = 200).response.bodyAsText()
      assertTrue(
          !raw.contains("tenantId"),
          "响应体须原样透传（垫已撤，不得再注入 tenantId 缺省键），实际=$raw",
      )
    }
  }

  @Test
  @Fn(["M03.F03.I01"])
  fun `onCancel 取消在途装载——dictOptions 停 loading 且 samples 不落（屏层 onDispose 收口）`() {
    // 2026-12-13 扫尾批 T6 teardown：VM 自有 scope 原无取消缝（关屏后在途协程跑完才死）。
    // 屏层 DisposableEffect onDispose 调 onCancel；本测钉取消语义——取消后 reload/dictOptions 不入执行。
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/samples",
        bodies = arrayOf(listJson(sampleJson("s-1", "WT-1-S1"))),
    )
    api.on(
        HttpMethod.Get,
        "/api/catalog/models",
        bodies = arrayOf(listJson(catalogItemJson("M-1", "C30", "OBJ-A"))),
    )
    api.on(HttpMethod.Get, "/api/catalog/specs", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/grades", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/brands", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/report-names/links/object", bodies = arrayOf(listJson()))

    val vm = newVm(api.engine())
    vm.onCancel()
    vm.reload()
    val flow = vm.dictOptions("RN-1")
    Thread.sleep(300)
    assertTrue(flow.value.loading, "scope 取消后四码表装载协程不执行（loading 不解除）")
    assertTrue(vm.samples.value.isEmpty(), "取消后 reload 不落列表")
  }

  @Test
  fun `ext 面板时序——同 code dictOptions 不重拉且换 code 立即回 loading 门`() {
    // 2026-12-13 扫尾批 Minor-5 时序钉面：编辑器弹窗 remember(categoryCode) 首帧语义——
    // 同 code 二次取返回现有流不重拉（loading 不翻真、不闪加载）；换 code 立即回 loading 门
    // （屏层据其后门控下拉区，禁静默空渲染），装载完落选项。
    val api = RoutedApi()
    api.on(
        HttpMethod.Get,
        "/api/catalog/models",
        bodies = arrayOf(listJson(catalogItemJson("M-1", "C30", "OBJ-A"))),
    )
    api.on(HttpMethod.Get, "/api/catalog/specs", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/grades", bodies = arrayOf(listJson()))
    api.on(HttpMethod.Get, "/api/catalog/brands", bodies = arrayOf(listJson()))
    api.on(
        HttpMethod.Get,
        "/api/report-names/links/object",
        bodies = arrayOf(listJson("""{"inspectionObjectCode":"OBJ-A","reportNameCode":"RN-1"}""")),
    )

    val vm = newVm(api.engine())
    val flow1 = vm.dictOptions("RN-1")
    awaitUntil { !flow1.value.loading }
    assertEquals(listOf("C30"), flow1.value.models)

    val flow2 = vm.dictOptions("RN-1")
    assertFalse(flow2.value.loading, "同 code 二次取不重拉——不回 loading")
    assertEquals(listOf("C30"), flow2.value.models, "同 code 选项即现值")

    val flow3 = vm.dictOptions("RN-2")
    assertTrue(flow3.value.loading, "换 code 立即回 loading 门（禁静默空渲染）")
    awaitUntil { !flow3.value.loading }
    assertEquals(listOf("C30"), flow3.value.models, "换 code 装载完成落选项")
  }
}
