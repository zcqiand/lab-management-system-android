package io.xr.harness.ui

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.xr.harness.app.requireOk
import io.xr.harness.core.ApiGlue
import io.xr.harness.core.AuthError
import io.xr.harness.core.SampleSchemaField
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.parseSampleFormSchema
import io.xr.harness.core.rulesBaseUrl
import io.xr.lab.shared.api.InspectionCatalogApi
import io.xr.lab.shared.api.ReportNameInterfacesApi
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.api.SamplesApi
import io.xr.lab.shared.models.CreateSampleRequest
import io.xr.lab.shared.models.ReportNameInterface
import io.xr.lab.shared.models.ReportNameInterfaceLink
import io.xr.lab.shared.models.Sample
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.UpdateSampleRequest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** 四码表字典快照：选项存 name（跨对象重名去重保序，web toNames 同款）。 loading=true=字典源加载中（T6 据此门控下拉区，禁静默空渲染）。 */
data class SampleDictOptions(
    val models: List<String> = emptyList(),
    val specifications: List<String> = emptyList(),
    val grades: List<String> = emptyList(),
    val brands: List<String> = emptyList(),
    val loading: Boolean = true,
)

/**
 * 样品表单 15 字段值（spec 2026-12-12「样品表单」字段表钉死；sampleCode 唯一必填）。 全 String 非空——样品正典**原样发**（空值=显式空串 ""，可清空；
 * web SampleManagerModal payload `{...form, ext, receiptId}` 同构，与接样单「空→省键」不同）。
 */
data class SampleFormValues(
    val sampleCode: String,
    val sampleName: String,
    val model: String,
    val specification: String,
    val grade: String,
    val brand: String,
    val manufacturer: String,
    val structuralPart: String,
    val representQuantity: String,
    val sampleQuantity: String,
    val batchNumber: String,
    val supplyUnit: String,
    val arrivalDate: String,
    val samplingDate: String,
    val remark: String,
)

/**
 * 四生成 API 捆绑缝（samples 走会话基址；catalog/report-names/report-name-interfaces 三面走 rules 基址—— rules 域直连改造后
 * nextjs 无同名 route，整站基址打过去=catch-all HTML 静默空选项（T7 live 首航实修， ReceiptScreens formReportNamesApi
 * 同姿势）；public——VM 构造签名暴露，测试注入同形）。 ownedEngine=自建 engine 引用（Minor-9：VM onCancel 随 scope 一并 close；注入
 * engine 归调用方所有，此处 null 不收）。
 */
class SampleManagerApis(
    val samples: SamplesApi,
    val catalog: InspectionCatalogApi,
    val reportNames: ReportNamesApi,
    val reportNameInterfaces: ReportNameInterfacesApi,
    private val ownedEngine: HttpClientEngine? = null,
) {
  /** 自建 engine 关闭（Minor-9：每建 CIO engine 持线程池，无 close 缝则泄漏）；注入 engine no-op。 */
  fun closeOwnedEngine() {
    ownedEngine?.close()
  }
}

/**
 * Api 构造（baseUrl 缺失显式抛，禁 env 兜底；ReceiptsApiSupport 同形）。engine/配置四 API 共享一份；engine/config 可注入（测试
 * MockEngine 同形）。
 */
internal fun sampleManagerApis(
    store: SessionStore,
    tokens: TokenHolder,
    isProdBuild: Boolean,
    httpClientEngine: HttpClientEngine? = null,
    httpClientConfig: ((HttpClientConfig<*>) -> Unit)? = null,
): SampleManagerApis {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  val normalized = ApiGlue.normalizeBaseURL(baseUrl)
  val rulesBase = rulesBaseUrl(isProdBuild)
  val engine = httpClientEngine ?: ApiGlue.httpClientEngine()
  val config = httpClientConfig ?: ApiGlue.bearerClientConfig(tokens, normalized)
  return SampleManagerApis(
      samples = SamplesApi(normalized, engine, config),
      catalog = InspectionCatalogApi(rulesBase, engine, config),
      reportNames = ReportNamesApi(rulesBase, engine, config),
      reportNameInterfaces = ReportNameInterfacesApi(rulesBase, engine, config),
      ownedEngine = if (httpClientEngine == null) engine else null,
  )
}

/**
 * 样品管理 VM（spec 2026-12-12「样品管理分区」，逐表单镜像 nextjs SampleManagerModal 正典）。
 *
 * - reload/delete/save 成功路径都经 refreshSamples 刷新 samples（onResult 在刷新完成后回调——屏层 await 回调即可断言刷新）。
 * - delete/save 回调 `onResult(Boolean)`：true=成功；false=网络失败（save 还含 sampleCode 空白早退）——T6 失败可视红条依赖，
 *   禁静默（2026-12-13 控制器裁定：原 `onDone()` 形状 save/delete 失败对调用方不可辨）。
 * - nextSampleCode=`${receipt.commissionCode}-S${已有数+1}`（自动预填，可手改，纯计数不网络）。
 * - dictOptions(reportNameCode)：四码表各 200 + object links；**links 拉取失败→退化全量不过滤；成功空集→空选项如实呈现**
 *   （2026-12-12 用户裁定，仅属样品四码表；依据 role links 的纯过滤裁定是另一面，勿混）。同一 reportNameCode 只拉一次。
 * - interfaceFields(reportNameCode)：界面字典(200)+links 启动装载（init，容错失败→空，扩展属性退化空面板，web 同构）， 找
 *   reportNameCode 挂载的界面 → parseSampleFormSchema(config.fields)。
 * - save：sampleCode trim 后空白→不发起请求直接回调（web 保存钮 disabled 同构）；create→POST /api/samples、 update→PUT
 *   /api/samples/{id}，body `{...form, ext, receiptId}` 原样发（空串显式 ""）。
 *
 * TooManyFunctions 定向豁免（2026-12-13 扫尾批 T6+Minor-9）：onCancel teardown 缝入列后 11 函数—— 样品分区 15
 * 字段构造/装载/保存/删除/取消职责族单类收口（web SampleManagerModal 单文件同构），拆类反伤镜像对齐。
 */
@Suppress("TooManyFunctions")
class SampleManagerViewModel(
    store: SessionStore,
    tokens: TokenHolder,
    val receipt: SampleReceipt,
    internal val isProdBuild: Boolean,
    internal val apis: SampleManagerApis = sampleManagerApis(store, tokens, isProdBuild),
    internal val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
) {
  private companion object {
    /** 样品列表页大小（web fetchSamples 同款一页拉全）。 */
    const val SAMPLES_PAGE_SIZE = 200

    /** 四码表/界面字典页大小（家族 200 同值）。 */
    const val DICT_PAGE_SIZE = 200
  }

  private val _samples = MutableStateFlow<List<Sample>>(emptyList())
  val samples: StateFlow<List<Sample>> = _samples.asStateFlow()

  /**
   * 屏层 onDispose 钩（2026-12-13 扫尾批 T6 teardown + Minor-9）：取消 VM scope 在途协程（init
   * 界面字典/reload/dictOptions/ save/delete），并 close 自建 engine（注入 engine 归调用方，closeOwnedEngine no-op）。
   * 无此缝时关屏后在途网络跑完才死、CIO engine 线程池泄漏。 取消后本 VM 不可再用（SampleManagerViewModelTest onCancel 钉面）；屏层
   * DisposableEffect onDispose 一次性调用。
   */
  fun onCancel() {
    scope.cancel()
    apis.closeOwnedEngine()
  }

  private val _dictOptions = MutableStateFlow(SampleDictOptions())
  private var dictLoadedCode: String? = null

  /** 界面字典 + links 缓存（init 异步装载；Pair 非 flow——interfaceFields 同步 join，web configFor 同构）。 */
  @Volatile
  private var interfaceBundle: Pair<List<ReportNameInterface>, List<ReportNameInterfaceLink>> =
      emptyList<ReportNameInterface>() to emptyList<ReportNameInterfaceLink>()

  init {
    // 界面字典(200)+links 启动装载：任一失败→空缓存（扩展属性退化空面板，不停主流程，web catch 同构）
    scope.launch {
      runCatching {
            val ifceResp =
                apis.reportNameInterfaces.reportNameInterfacesListReportNameInterfaces(
                    page = 1,
                    pageSize = DICT_PAGE_SIZE,
                )
            requireOk(ifceResp)
            val linkResp =
                apis.reportNameInterfaces.reportNameInterfacesListReportNameInterfaceLinks()
            requireOk(linkResp)
            ifceResp.body().items to linkResp.body().items
          }
          .fold(
              onSuccess = { interfaceBundle = it },
              onFailure = { e ->
                if (e is CancellationException) throw e
                // 界面源缺失不阻塞主流程（缓存保持空——interfaceFields 返回空列表）
              },
          )
    }
  }

  /** 拉本接样单样品列表（page=1/pageSize=200/receiptId=receipt.id）；失败保旧值（web 不清旧列表同构）。 */
  fun reload() {
    scope.launch { refreshSamples() }
  }

  /** 下一样品编号（commissionCode-S(已有数+1)；空列表=S1）。 */
  fun nextSampleCode(): String = "${receipt.commissionCode}-S${_samples.value.size + 1}"

  /** reportNameCode 挂载界面的扩展属性字段（未挂/未装载完→空列表；同步 join 缓存）。 */
  fun interfaceFields(reportNameCode: String): List<SampleSchemaField> {
    val (interfaces, links) = interfaceBundle
    val linkedCodes =
        links
            .filter { it.reportNameCode == reportNameCode }
            .map { it.reportNameInterfaceCode }
            .toSet()
    val linked = interfaces.firstOrNull { it.code in linkedCodes } ?: return emptyList()
    return parseSampleFormSchema(linked.config?.let { JsonObject(it) })
  }

  /**
   * 四码表选项流（换 reportNameCode 触发重拉；同 code 返回现有流不重拉）。 四码表行/links 每源独立容错： 码表失败→空列表（web
   * catch(()=>({items:[]})) 同构）；links 失败→null=退化全量；links 成功空集→空选项。
   */
  fun dictOptions(reportNameCode: String): StateFlow<SampleDictOptions> {
    if (reportNameCode != dictLoadedCode) {
      dictLoadedCode = reportNameCode
      _dictOptions.value = SampleDictOptions(loading = true)
      scope.launch { _dictOptions.value = loadDictOptions(reportNameCode) }
    }
    return _dictOptions.asStateFlow()
  }

  /**
   * 保存样品（editingId=null→create，否则 update）；body 原样发，成功后刷新样品列表再回调 onResult(true)。 sampleCode trim
   * 后空白→不发起请求直接回调 onResult(false)（web 保存钮 disabled 同构）；网络失败→onResult(false)（T6 失败可视）。
   */
  fun save(
      form: SampleFormValues,
      ext: Map<String, String>,
      editingId: String?,
      onResult: (Boolean) -> Unit,
  ) {
    if (form.sampleCode.trim().isEmpty()) {
      onResult(false)
      return
    }
    scope.launch {
      runCatching {
            if (editingId == null) {
              val resp = apis.samples.samplesCreateSample(createRequest(form, ext))
              requireOk(resp)
            } else {
              val resp = apis.samples.samplesUpdateSample(editingId, updateRequest(form, ext))
              requireOk(resp)
            }
          }
          .fold(
              onSuccess = {
                refreshSamples()
                onResult(true)
              },
              onFailure = { e ->
                if (e is CancellationException) throw e
                onResult(false)
              },
          )
    }
  }

  /** 删除样品（无确认逻辑——确认在 UI 层）；成功后刷新样品列表再回调 onResult(true)，失败回调 onResult(false)。 */
  fun delete(id: String, onResult: (Boolean) -> Unit) {
    scope.launch {
      runCatching {
            val resp = apis.samples.samplesDeleteSample(id)
            requireOk(resp)
          }
          .fold(
              onSuccess = {
                refreshSamples()
                onResult(true)
              },
              onFailure = { e ->
                if (e is CancellationException) throw e
                onResult(false)
              },
          )
    }
  }

  /** 列表刷新本体（save/delete 成功路径同协程直调——onDone 时刷新必已完成；reload 走独立协程）。 */
  private suspend fun refreshSamples() {
    runCatching {
          val resp =
              apis.samples.samplesListSamples(
                  page = 1,
                  pageSize = SAMPLES_PAGE_SIZE,
                  receiptId = receipt.id,
              )
          requireOk(resp)
          resp.body().items
        }
        .fold(
            onSuccess = { _samples.value = it },
            onFailure = { e ->
              if (e is CancellationException) throw e
              // 失败保旧值（web fetchSamples 只置错不清列表同构）
            },
        )
  }

  /** 四码表 + object links 装载（每源独立容错；顺序 await 保 MockEngine/真机捕获确定性）。 */
  private suspend fun loadDictOptions(reportNameCode: String): SampleDictOptions {
    val models = catalogItems {
      val resp = apis.catalog.catalogListModels(page = 1, pageSize = DICT_PAGE_SIZE)
      requireOk(resp)
      resp.body().items
    }
    val specs = catalogItems {
      val resp = apis.catalog.catalogListSpecs(page = 1, pageSize = DICT_PAGE_SIZE)
      requireOk(resp)
      resp.body().items
    }
    val grades = catalogItems {
      val resp = apis.catalog.catalogListGrades(page = 1, pageSize = DICT_PAGE_SIZE)
      requireOk(resp)
      resp.body().items
    }
    val brands = catalogItems {
      val resp = apis.catalog.catalogListBrands(page = 1, pageSize = DICT_PAGE_SIZE)
      requireOk(resp)
      resp.body().items
    }
    // links：失败→null（退化全量）；成功→items（空集=过滤集空→空选项）
    val linkedCodes = runCatching {
      val resp =
          apis.reportNames.reportNamesListObjectReportNameLinks(
              reportNameCode = reportNameCode,
          )
      requireOk(resp)
      resp.body().items.map { it.inspectionObjectCode }.filter { it.isNotEmpty() }.toSet()
    }
        .fold(
            onSuccess = { it },
            onFailure = { e ->
              if (e is CancellationException) throw e
              null
            },
        )
    return SampleDictOptions(
        models = dictNames(models, { it.inspectionObjectCode }, { it.name }, linkedCodes),
        specifications = dictNames(specs, { it.inspectionObjectCode }, { it.name }, linkedCodes),
        grades = dictNames(grades, { it.inspectionObjectCode }, { it.name }, linkedCodes),
        brands = dictNames(brands, { it.inspectionObjectCode }, { it.name }, linkedCodes),
        loading = false,
    )
  }

  /** create 请求：`{...form, ext, receiptId}` 原样发（全字段非 null，空串显式 ""——样品正典可清空）。 */
  private fun createRequest(form: SampleFormValues, ext: Map<String, String>): CreateSampleRequest =
      CreateSampleRequest(
          receiptId = receipt.id,
          sampleCode = form.sampleCode,
          sampleName = form.sampleName,
          model = form.model,
          specification = form.specification,
          grade = form.grade,
          brand = form.brand,
          manufacturer = form.manufacturer,
          structuralPart = form.structuralPart,
          representQuantity = form.representQuantity,
          sampleQuantity = form.sampleQuantity,
          batchNumber = form.batchNumber,
          supplyUnit = form.supplyUnit,
          arrivalDate = form.arrivalDate,
          samplingDate = form.samplingDate,
          ext = ext,
          remark = form.remark,
      )

  /** update 请求：同 create 全字段形状（web 编辑 payload 同构，receiptId 照带）。 */
  private fun updateRequest(form: SampleFormValues, ext: Map<String, String>): UpdateSampleRequest =
      UpdateSampleRequest(
          receiptId = receipt.id,
          sampleCode = form.sampleCode,
          sampleName = form.sampleName,
          model = form.model,
          specification = form.specification,
          grade = form.grade,
          brand = form.brand,
          manufacturer = form.manufacturer,
          structuralPart = form.structuralPart,
          representQuantity = form.representQuantity,
          sampleQuantity = form.sampleQuantity,
          batchNumber = form.batchNumber,
          supplyUnit = form.supplyUnit,
          arrivalDate = form.arrivalDate,
          samplingDate = form.samplingDate,
          ext = ext,
          remark = form.remark,
      )
}

/** 单码表容错装载：非 2xx/网络异常→空列表；CancellationException 原样重抛（loadSource 同形 runCatching）。 */
private suspend fun <T> catalogItems(block: suspend () -> List<T>): List<T> = runCatching {
  block()
}
    .fold(
        onSuccess = { it },
        onFailure = { e ->
          if (e is CancellationException) throw e
          emptyList()
        },
    )

/** 码表行→选项名：linkedCodes=null 不过滤（退化全量）；非空过滤 inspectionObjectCode∈关联集；name 去重保序。 */
private fun <T> dictNames(
    items: List<T>,
    objectCode: (T) -> String?,
    name: (T) -> String?,
    linkedCodes: Set<String>?,
): List<String> {
  val filtered =
      if (linkedCodes == null) {
        items
      } else {
        items.filter {
          val c = objectCode(it)
          c != null && c in linkedCodes
        }
      }
  val seen = mutableSetOf<String>()
  val names = mutableListOf<String>()
  for (item in filtered) {
    val n = name(item) ?: continue
    if (seen.add(n)) names.add(n)
  }
  return names
}
