package io.xr.harness.ui

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.xr.harness.Fn
import io.xr.harness.core.PreferencesStore
import io.xr.harness.core.ReceiptFormSources
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.TokenStoring
import io.xr.lab.shared.api.ReceiptsApi
import io.xr.lab.shared.models.Contract
import io.xr.lab.shared.models.ContractStatus
import io.xr.lab.shared.models.RetestMode
import java.time.LocalDate
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 接样单表单 VM 全字段状态机测试（spec 2026-12-12 六测：合同预填 / 报告名称清三列表 / 必填校验 / receivedBy 空串回退 / create→edit 同屏流转
 * / 编辑 loadForEdit 全字段回填）。
 *
 * 网络面：MockEngine 注入生成 ReceiptsApi 真 wire（ReceiptWireOmitNullsTest 同形），请求体经 ApiClient 默认
 * ContentNegotiation（explicitNulls=false）真实序列化后捕获——body 断言走 JSON 解析钉**可选键集**（在场集 + 缺席集一起钉，收口 T1 评审
 * parked minor 的单字段钉面）。
 */
class ReceiptFormViewModelTest {

  private companion object {
    const val FAKE_TODAY = "2026-12-13"
    const val FAKE_CLOCK = "http://mock"

    /** SampleReceipt 必填字段最小 200 假体（create/update 响应；断言面在请求 body 与 state）。 */
    const val RECEIPT_200 =
        """{"id":"r-new","tenantId":"t-1","contractId":"c-1","commissionCode":"WT-2026-001",""" +
            """"commissionDate":"$FAKE_TODAY","categoryCode":"RN-1","receivedBy":"alice",""" +
            """"sampleSource":"施工送检","testCategory":"委托检验","flowStatus":"receiving","flowHistory":[],""" +
            """"createdAt":"2026-12-13T00:00:00Z","updatedAt":"2026-12-13T00:00:00Z"}"""

    /** 提交用三源（VM 不复拉三源——过滤在屏层用 T2 helpers 完成，sources 随 submit 传入）。 */
    val EMPTY_SOURCES = ReceiptFormSources(emptyList(), emptyList(), emptyList(), failed = false)
  }

  /** 捕获请求 path/method/body 的记录行。 */
  private data class CapturedRequest(val path: String, val method: HttpMethod, val body: String)

  /** 合同 fixture：四联系人可注 null（null 字段不覆写现值的钉面）。 */
  private fun contract(
      id: String = "c-1",
      witness: String = "王五",
      witnessPhone: String? = "13900000000",
      inspectionPerson: String? = "李四",
      inspectionPhone: String? = "13800000000",
      supervisorUnit: String? = "监理单位甲",
  ): Contract =
      Contract(
          id = id,
          tenantId = "t-1",
          contractCode = "HT-001",
          clientUnit = "委托单位甲",
          projectName = "工程名称甲",
          constructionUnit = "施工单位甲",
          witnessUnit = "见证单位甲",
          witness = witness,
          status = ContractStatus.active,
          createdAt = "2026-12-13T00:00:00Z",
          updatedAt = "2026-12-13T00:00:00Z",
          supervisorUnit = supervisorUnit,
          witnessPhone = witnessPhone,
          inspectionPerson = inspectionPerson,
          inspectionPhone = inspectionPhone,
      )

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

  /** VM 工厂：api 强制走注入 engine 的生成 ReceiptsApi（store/tokens 只喂默认构造路径，测试不触发）。 */
  private fun newVm(
      contracts: List<Contract> = listOf(contract()),
      currentUser: UserIdentity = UserIdentity(username = "alice", displayName = ""),
      engine: HttpClientEngine? = null,
      clock: LocalDate = LocalDate.of(2026, 12, 13),
      standardParamLinks: suspend (String) -> Set<String> = { emptySet() },
  ): ReceiptFormViewModel {
    val api =
        ReceiptsApi(
            baseUrl = FAKE_CLOCK,
            httpClientEngine =
                engine
                    ?: MockEngine { _ ->
                      respond(
                          content = RECEIPT_200,
                          status = HttpStatusCode.OK,
                          headers = headersOf(HttpHeaders.ContentType, "application/json"),
                      )
                    },
        )
    return ReceiptFormViewModel(
        store = SessionStore(MemPrefs(), MemTokens()),
        tokens = TokenHolder(),
        contracts = contracts,
        currentUser = currentUser,
        clock = clock,
        api = api,
        standardParamLinks = standardParamLinks,
    )
  }

  /** 捕获引擎：请求逐条记录（synchronizedList——VM scope 线程与测试线程不同侧），响应一律 200 假体。 */
  private fun capturingEngine(
      content: String = RECEIPT_200
  ): Pair<HttpClientEngine, MutableList<CapturedRequest>> {
    val captured = Collections.synchronizedList(mutableListOf<CapturedRequest>())
    val engine: HttpClientEngine = MockEngine { request ->
      captured.add(
          CapturedRequest(
              path = request.url.encodedPath,
              method = request.method,
              body = (request.body as? TextContent)?.text ?: "",
          )
      )
      respond(content, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
    }
    return engine to captured
  }

  /** 路由引擎：path→body 精确匹配（loadForEdit GET 单），未命中 404。 */
  private fun routedEngine(routes: Map<String, String>): HttpClientEngine = MockEngine { request ->
    val body = routes[request.url.encodedPath]
    respond(
        content = body ?: """{"code":"NOT_FOUND","message":"no route"}""",
        status = if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )
  }

  /** 轮询等待异步段落完成（VM submit/loadForEdit 在内部 scope 上跑，测试侧 deadline 轮询）。 */
  private fun awaitUntil(timeoutMs: Long = 10_000, cond: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!cond()) {
      if (System.currentTimeMillis() > deadline) {
        error("awaitUntil 超时")
      }
      Thread.sleep(10)
    }
  }

  /** 最小合法填单：选合同 + 选报告名称 + 委托编号。 */
  private fun fillMinimum(vm: ReceiptFormViewModel) {
    vm.onContractSelected("c-1")
    vm.onReportNameSelected("RN-1")
    vm.onFieldChange("commissionCode", "WT-2026-001")
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `contract prefill 覆写四联系人——null 字段不覆写现值`() {
    val contracts =
        listOf(
            contract(id = "c-full"),
            contract(
                id = "c-sparse",
                witnessPhone = null,
                inspectionPerson = null,
                inspectionPhone = null,
            ),
        )
    val vm = newVm(contracts = contracts)
    vm.onContractSelected("c-full")
    var s = vm.state.value
    assertEquals("c-full", s.contractId)
    assertEquals("王五", s.witness, "见证人覆写")
    assertEquals("13900000000", s.witnessPhone, "见证人电话覆写")
    assertEquals("李四", s.inspector, "contract.inspectionPerson → 送检人")
    assertEquals("13800000000", s.inspectorPhone, "contract.inspectionPhone → 送检人电话")
    assertEquals("c-full", s.contractSummary?.id, "contractSummary 带出选中合同")

    // 手改送检人后换选 null 字段合同：null 不覆写现值，非 null 覆写
    vm.onFieldChange("inspector", "手改人")
    vm.onContractSelected("c-sparse")
    s = vm.state.value
    assertEquals("c-sparse", s.contractId)
    assertEquals("手改人", s.inspector, "contract.inspectionPerson=null 不覆写现值")
    assertEquals("13800000000", s.inspectorPhone, "contract.inspectionPhone=null 不清现值")
    assertEquals("王五", s.witness, "非 null 见证人照常覆写")
    assertEquals("13900000000", s.witnessPhone, "非 null 见证人电话照常覆写")
    assertNull(s.contractSummary?.inspectionPerson)
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `reportName 变更清空三列表`() {
    val vm = newVm()
    vm.onReportNameSelected("RN-1")
    vm.onToggleBasis("JUDGMENT", "GB-1")
    vm.onToggleBasis("JUDGMENT", "GB-2")
    vm.onToggleBasis("TESTING", "GB-3")
    vm.onToggleParameter("P-1")
    var s = vm.state.value
    assertEquals(listOf("GB-1", "GB-2"), s.judgmentBasis, "前置：判定依据已勾两依据")
    assertEquals(listOf("GB-3"), s.testingBasis, "前置：检测依据已勾")
    assertEquals(listOf("P-1"), s.testParameters, "前置：参数已勾一")

    vm.onReportNameSelected("RN-2")
    s = vm.state.value
    assertEquals("RN-2", s.categoryCode)
    assertTrue(s.judgmentBasis.isEmpty(), "判定依据清空")
    assertTrue(s.testingBasis.isEmpty(), "检测依据清空")
    assertTrue(s.testParameters.isEmpty(), "检测参数清空")
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `required validation——三必填缺 errors 齐且不发起请求`() {
    val (engine, captured) = capturingEngine()
    val vm = newVm(engine = engine)
    var done: ReceiptFormUiState? = null
    vm.submit(EMPTY_SOURCES) { done = it }
    assertEquals(
        setOf("contractId", "categoryCode", "commissionCode"),
        done?.errors,
        "三必填全空→errors 三键齐",
    )
    assertFalse(done!!.saving)
    assertTrue(captured.isEmpty(), "校验失败不许打端点")
    assertEquals(done?.errors, vm.state.value.errors, "errors 同步进 state")

    // 单缺 contractId/categoryCode：errors 只含两键，仍不打端点（断言落 vm2 自己的捕获列表——
    // 评审 Important 修复：旧写法丢弃 vm2 捕获列表、错assert vm1 列表恒空，「不发请求」未被验证）
    val (engine2, captured2) = capturingEngine()
    val vm2 = newVm(engine = engine2)
    vm2.onFieldChange("commissionCode", "WT-2026-001")
    var done2: ReceiptFormUiState? = null
    vm2.submit(EMPTY_SOURCES) { done2 = it }
    assertEquals(setOf("contractId", "categoryCode"), done2?.errors, "已填键不再标错")
    assertTrue(captured2.isEmpty(), "两缺键情形同样提前返回，不打端点")
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `receivedBy fallback——displayName 空串回退 username 且可选键集按省键钉死`() {
    val (engine, captured) = capturingEngine()
    val vm =
        newVm(engine = engine, currentUser = UserIdentity(username = "alice", displayName = ""))
    fillMinimum(vm)
    vm.onToggleParameter("P-1") // 一列表非空：在场集里多一员
    var done: ReceiptFormUiState? = null
    vm.submit(EMPTY_SOURCES) { done = it }
    awaitUntil { done != null }

    val body = Json.parseToJsonElement(captured.single().body).jsonObject
    assertEquals(
        "alice",
        body["receivedBy"]?.jsonPrimitive?.content,
        "displayName 空串必须回退 username（ifEmpty 链，禁 ?:）",
    )
    assertEquals("WT-2026-001", body["commissionCode"]?.jsonPrimitive?.content, "委托编号 trim")
    // 可选键集断言（控制器裁定：键集钉死，不单钉一个字段）
    val expectedPresent =
        setOf(
            "commissionCode",
            "commissionDate",
            "categoryCode",
            "contractId",
            "receivedBy",
            "sampleSource",
            "testCategory",
            "retestMode",
            "projectName",
            "clientUnit",
            "supervisorUnit",
            "constructionUnit",
            "witnessUnit",
            "witness",
            "witnessPhone",
            "inspector",
            "inspectorPhone",
            "testParameters",
        )
    val expectedAbsent =
        setOf(
            "buildingUnit",
            "samplingLocation",
            "remark",
            "judgmentBasis",
            "testingBasis",
            "commissionRegisterCode",
            "commissionRegisterDate",
            "testEnvironment",
            "mainEquipment",
            "testOperator",
            "testStartDate",
            "testEndDate",
            "originalRecordNo",
        )
    assertTrue(
        body.keys.containsAll(expectedPresent),
        "在场键缺失：${expectedPresent - body.keys}",
    )
    assertTrue(
        body.keys.none { it in expectedAbsent },
        "空可选键必须省键（explicitNulls=false 兜底面）：${body.keys intersect expectedAbsent}",
    )

    // displayName 非空 → 覆写为显示名
    val (engine2, captured2) = capturingEngine()
    val vm2 =
        newVm(
            engine = engine2,
            currentUser = UserIdentity(username = "alice", displayName = "张三"),
        )
    fillMinimum(vm2)
    var done2: ReceiptFormUiState? = null
    vm2.submit(EMPTY_SOURCES) { done2 = it }
    awaitUntil { done2 != null }
    val body2 = Json.parseToJsonElement(captured2.single().body).jsonObject
    assertEquals(
        "张三",
        body2["receivedBy"]?.jsonPrimitive?.content,
        "displayName 非空直接用显示名",
    )
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `create 2xx → 同屏切 EDIT 且 receiptId=响应 id`() {
    val (engine, captured) = capturingEngine(content = RECEIPT_200)
    val vm = newVm(engine = engine)
    fillMinimum(vm)
    var done: ReceiptFormUiState? = null
    vm.submit(EMPTY_SOURCES) { done = it }
    awaitUntil { done != null }

    val s = done!!
    assertEquals(ReceiptFormMode.EDIT, s.mode, "create 成功同屏流转编辑态（不导航）")
    assertEquals("r-new", s.receiptId, "receiptId=响应 id")
    assertFalse(s.saving)
    assertTrue(vm.state.value.mode == ReceiptFormMode.EDIT, "state 同步流转")
    val req = captured.single()
    assertEquals(HttpMethod.Post, req.method, "create 走 POST")
    assertEquals("/api/receipts", req.path)
    // body 键集二次钉面（控制器裁定）：最小单面下三列表与空可选全省键
    val body = Json.parseToJsonElement(req.body).jsonObject
    val absent =
        setOf(
            "samplingLocation",
            "remark",
            "judgmentBasis",
            "testingBasis",
            "testParameters",
            "commissionRegisterCode",
            "testEnvironment",
            "mainEquipment",
            "testOperator",
            "testStartDate",
            "testEndDate",
            "originalRecordNo",
        )
    assertTrue(body.keys.none { it in absent }, "create body 空可选键全省：${body.keys intersect absent}")
  }

  @Test
  @Fn(["M03.F01.I02"])
  fun `edit loadForEdit 17 字段回填——commissionDate 空串落今天`() {
    val editJson = { date: String ->
      """{"id":"r-1","tenantId":"t-1","contractId":"c-1","commissionCode":"WT-2026-010",""" +
          """"commissionDate":"$date","categoryCode":"RN-1","receivedBy":"alice",""" +
          """"sampleSource":"现场抽样","testCategory":"见证取样","flowStatus":"receiving","flowHistory":[],""" +
          """"createdAt":"2026-12-13T00:00:00Z","updatedAt":"2026-12-13T00:00:00Z",""" +
          """"projectName":"工程名称甲","clientUnit":"委托单位甲","samplingLocation":"工地现场",""" +
          """"witness":"王五","witnessPhone":"13900000000","inspector":"李四","inspectorPhone":"13800000000",""" +
          """"retestMode":"double","remark":"加急","judgmentBasis":["GB-1","GB-2"],""" +
          """"testingBasis":["GB-3"],"testParameters":["P-1","P-2"]}"""
    }
    val vm =
        newVm(
            engine = routedEngine(mapOf("/api/receipts/r-1" to editJson("2026-01-05"))),
        )
    vm.loadForEdit("r-1")
    awaitUntil { vm.state.value.receiptId != null }
    val s = vm.state.value
    assertEquals(ReceiptFormMode.EDIT, s.mode)
    assertEquals("r-1", s.receiptId)
    assertEquals("c-1", s.contractId)
    assertEquals("RN-1", s.categoryCode, "报告名称回填")
    assertEquals("WT-2026-010", s.commissionCode)
    assertEquals("2026-01-05", s.commissionDate)
    assertEquals("现场抽样", s.sampleSource)
    assertEquals("见证取样", s.testCategory)
    assertEquals(RetestMode.double, s.retestMode)
    assertEquals("工地现场", s.samplingLocation)
    assertEquals("王五", s.witness)
    assertEquals("13900000000", s.witnessPhone)
    assertEquals("李四", s.inspector)
    assertEquals("13800000000", s.inspectorPhone)
    assertEquals(listOf("GB-1", "GB-2"), s.judgmentBasis)
    assertEquals(listOf("GB-3"), s.testingBasis)
    assertEquals(listOf("P-1", "P-2"), s.testParameters)
    assertEquals("加急", s.remark)
    assertEquals("c-1", s.contractSummary?.id, "contractSummary 从合同列表按 contractId 带出")
    assertFalse(s.loadFailed)

    // commissionDate 空串 → 注入假时钟今天
    val vm2 =
        newVm(
            engine = routedEngine(mapOf("/api/receipts/r-1" to editJson(""))),
            clock = LocalDate.of(2026, 12, 13),
        )
    vm2.loadForEdit("r-1")
    awaitUntil { vm2.state.value.receiptId != null }
    assertEquals(FAKE_TODAY, vm2.state.value.commissionDate, "空串委托日期落今天（假时钟）")
  }

  /** 编辑回填 fixture：判定依据两条 + 检测依据一条 + 已勾两参数（2026-12-13 塌缩对齐批钉面）。 */
  private fun editJsonWithBasis(): String =
      """{"id":"r-1","tenantId":"t-1","contractId":"c-1","commissionCode":"WT-2026-010",""" +
          """"commissionDate":"2026-01-05","categoryCode":"RN-1","receivedBy":"alice",""" +
          """"sampleSource":"现场抽样","testCategory":"见证取样","flowStatus":"receiving","flowHistory":[],""" +
          """"createdAt":"2026-12-13T00:00:00Z","updatedAt":"2026-12-13T00:00:00Z",""" +
          """"judgmentBasis":["GB-1","GB-2"],"testingBasis":["GB-3"],"testParameters":["P-1"]}"""

  @Test
  @Fn(["M03.F01.I02"])
  fun `重载回填即塌缩——loadForEdit 回填依据后 selectedParamCodes 落选中并集层`() {
    // 2026-12-13 用户裁令「参数候选墙塌缩与 web 正典对齐」：web ReceiptFormModal 打开时 initialValues
    // 回填 judgmentBasis/testingBasis → 并集 useEffect 立即重跑 → 墙塌缩到并集层（重载/重进同语义）。
    // android 原实现并集在屏层 composable LaunchedEffect，编辑重进时塌缩只在首选发生、重载不塌缩
    // （T7 live 指纹）——并集收进 VM 后回填即触发，本测钉「重载回填=塌缩」语义。
    val vm =
        newVm(
            engine = routedEngine(mapOf("/api/receipts/r-1" to editJsonWithBasis())),
            standardParamLinks = { code ->
              when (code) {
                "GB-1" -> setOf("P-1", "P-2")
                "GB-2" -> emptySet()
                "GB-3" -> setOf("P-2", "P-3")
                else -> emptySet()
              }
            },
        )
    assertEquals(
        emptySet<String>(),
        vm.state.value.selectedParamCodes,
        "进表单前并集为空（墙在报告关联/全量层）",
    )
    vm.loadForEdit("r-1")
    awaitUntil { vm.state.value.selectedParamCodes == setOf("P-1", "P-2", "P-3") }
    assertEquals(
        setOf("P-1", "P-2", "P-3"),
        vm.state.value.selectedParamCodes,
        "回填依据（GB-1∪GB-2∪GB-3）→ 并集非空 → 墙塌缩到并集层（GB-2 空组不吞其余）",
    )
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `手选标准墙塌缩到并集层且换报告名称立即清塌缩`() {
    val vm =
        newVm(
            standardParamLinks = { code -> if (code == "GB-1") setOf("P-1") else emptySet() },
        )
    fillMinimum(vm)
    vm.onToggleBasis("JUDGMENT", "GB-1")
    awaitUntil { vm.state.value.selectedParamCodes == setOf("P-1") }
    assertEquals(setOf("P-1"), vm.state.value.selectedParamCodes, "手选标准→并集装载→墙塌缩（首选语义）")

    vm.onReportNameSelected("RN-2")
    assertTrue(
        vm.state.value.selectedParamCodes.isEmpty(),
        "换报告名称清三列表并同步清并集——墙立即回报告关联层（web useEffect 空分支同构）",
    )
  }

  @Test
  @Fn(["M03.F01.I02"])
  fun `并集装载单标准失败不吞其余组——web catch 空数组同构`() {
    val vm =
        newVm(
            engine = routedEngine(mapOf("/api/receipts/r-1" to editJsonWithBasis())),
            standardParamLinks = { code ->
              if (code == "GB-1") error("网络失败")
              else if (code == "GB-3") setOf("P-9") else emptySet()
            },
        )
    vm.loadForEdit("r-1")
    awaitUntil { vm.state.value.selectedParamCodes == setOf("P-9") }
    assertEquals(
        setOf("P-9"),
        vm.state.value.selectedParamCodes,
        "GB-1 装载失败按空组计（web .catch(() => []) 同构），GB-3 并集照常落位",
    )
    assertFalse(vm.state.value.loadFailed, "并集装载失败不碰 loadFailed（表单仍可用）")
  }

  @Test
  @Fn(["M03.F01.I02"])
  fun `并集装载并行——多标准 links 请求在途重叠（web Promise 汇合对齐）`() {
    // 2026-12-13 扫尾批 T4③：web useEffect 并集装载走 Promise.all（全数在途），android 串行 map
    // 逐个 await——首请求等第二请求开工，串行实现永远等不到 → 5s 超时红；并行 async 落地即绿。
    val secondStarted = CountDownLatch(1)
    val timedOut = AtomicBoolean(false)
    val vm =
        newVm(
            engine = routedEngine(mapOf("/api/receipts/r-1" to editJsonWithBasis())),
            standardParamLinks = { code ->
              when (code) {
                "GB-1" -> {
                  if (!secondStarted.await(5, TimeUnit.SECONDS)) timedOut.set(true)
                  setOf("P-1")
                }
                else -> {
                  secondStarted.countDown()
                  if (code == "GB-3") setOf("P-3") else emptySet()
                }
              }
            },
        )
    vm.loadForEdit("r-1")
    awaitUntil { vm.state.value.selectedParamCodes == setOf("P-1", "P-3") }
    assertFalse(
        timedOut.get(),
        "links 装载须并行（web Promise.all 同构）；串行=GB-1 等待超时被钉为红",
    )
  }

  @Test
  @Fn(["M03.F01.I03"])
  fun `onCancel 取消在途提交——回调不触发且请求不发（屏层 onDispose 收口）`() {
    // 2026-12-13 扫尾批 T3 teardown：VM 自有 scope 原无取消缝（关屏后在途协程跑完才死）。
    // 屏层 DisposableEffect onDispose 调 onCancel；本测钉取消语义——取消后 submit 不入执行。
    val (engine, captured) = capturingEngine()
    val vm = newVm(engine = engine)
    fillMinimum(vm)
    vm.onCancel()
    var done: ReceiptFormUiState? = null
    vm.submit(EMPTY_SOURCES) { done = it }
    Thread.sleep(300)
    assertNull(done, "scope 取消后 submit 协程不入执行，onDone 不回调")
    assertTrue(captured.isEmpty(), "取消后不发网络")
  }

  /** 捕获+路由双用引擎：GET 单回 editJsonWithBasis、其余回 RECEIPT_200（PUT wire 面测试专用）。 */
  private fun capturingEditEngine(): Pair<HttpClientEngine, MutableList<CapturedRequest>> {
    val captured = Collections.synchronizedList(mutableListOf<CapturedRequest>())
    val engine: HttpClientEngine = MockEngine { request ->
      captured.add(
          CapturedRequest(
              path = request.url.encodedPath,
              method = request.method,
              body = (request.body as? TextContent)?.text ?: "",
          )
      )
      val content = if (request.method == HttpMethod.Get) editJsonWithBasis() else RECEIPT_200
      respond(content, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
    }
    return engine to captured
  }

  @Test
  @Fn(["M03.F01.I04"])
  fun `edit submit 走 PUT——键集按省键钉死（Minor-8 PUT wire 面）`() {
    // 2026-12-13 扫尾批 Minor-8：create wire 已有键集钉面（receivedBy fallback 测），PUT wire 面
    // 同款形状补钉——edit 全量回填后 submit 必落 PUT /api/receipts/{id}，UpdateSampleReceiptRequest
    // 键集（在场集=回填非空面、缺席集=空可选省键面）一起钉。
    val (engine, captured) = capturingEditEngine()
    val vm = newVm(engine = engine)
    vm.loadForEdit("r-1")
    awaitUntil { vm.state.value.receiptId != null }
    vm.onFieldChange("commissionCode", "WT-2026-011")
    var done: ReceiptFormUiState? = null
    vm.submit(EMPTY_SOURCES) { done = it }
    awaitUntil { done != null }

    val req = captured.single { it.method == HttpMethod.Put }
    assertEquals("/api/receipts/r-1", req.path, "edit 走 PUT /api/receipts/{id}")
    val body = Json.parseToJsonElement(req.body).jsonObject
    val expectedPresent =
        setOf(
            "contractId",
            "commissionCode",
            "commissionDate",
            "categoryCode",
            "projectName",
            "clientUnit",
            "supervisorUnit",
            "constructionUnit",
            "witnessUnit",
            "receivedBy",
            "sampleSource",
            "testCategory",
            "retestMode",
            "judgmentBasis",
            "testingBasis",
            "testParameters",
        )
    val expectedAbsent =
        setOf(
            "commissionRegisterCode",
            "commissionRegisterDate",
            "buildingUnit",
            "samplingLocation",
            "remark",
            "witness",
            "witnessPhone",
            "inspector",
            "inspectorPhone",
            "testEnvironment",
            "mainEquipment",
            "testOperator",
            "testStartDate",
            "testEndDate",
            "originalRecordNo",
        )
    assertTrue(body.keys.containsAll(expectedPresent), "在场键缺失：${expectedPresent - body.keys}")
    assertTrue(
        body.keys.none { it in expectedAbsent },
        "空可选键必须省键（explicitNulls=false 兜底面；fixture 无四联系人→trim 空落 null 省键）：${body.keys intersect expectedAbsent}",
    )
    assertEquals("WT-2026-011", body["commissionCode"]?.jsonPrimitive?.content, "手改值上 wire")
    assertEquals(
        ReceiptFormMode.EDIT,
        done?.mode,
        "update 成功保持 EDIT 态（不重复同屏流转）",
    )
  }
}
