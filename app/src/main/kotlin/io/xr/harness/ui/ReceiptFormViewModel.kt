package io.xr.harness.ui

import io.xr.harness.app.receiptsApi
import io.xr.harness.app.requireOk
import io.xr.harness.core.ReceiptFormSources
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.lab.shared.api.ReceiptsApi
import io.xr.lab.shared.models.Contract
import io.xr.lab.shared.models.CreateSampleReceiptRequest
import io.xr.lab.shared.models.RetestMode
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.UpdateSampleReceiptRequest
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 表单当前用户身份（receivedBy 真源，T4 从登录态装配）：displayName 允许空串—— receivedBy 走 `displayName.ifEmpty { username
 * }` 回退链（**禁 `?:`**：?? 兜不住空串，saas 无显示名会把空串写进接样单，web 2026-09-23 同坑）。
 */
data class UserIdentity(val username: String, val displayName: String)

/** 表单模式：CREATE 新建；EDIT 编辑（含 create 成功后的同屏流转）。 */
enum class ReceiptFormMode {
  CREATE,
  EDIT,
}

/**
 * 接样单表单 17 字段全量状态（spec 2026-12-12 字段清单钉死，字段不能少）。 errors ∈ {"contractId","categoryCode",
 * "commissionCode"}（web 正典三键同款）。 contractSummary=选中合同（生成 Contract 模型，六单位只读卡 +
 * projectName/clientUnit 随单落库真源；编辑态 loadForEdit 按 contractId 从 contracts 列表带出）。
 */
data class ReceiptFormUiState(
    val mode: ReceiptFormMode = ReceiptFormMode.CREATE,
    val receiptId: String? = null,
    val contractId: String = "",
    val categoryCode: String = "",
    val commissionCode: String = "",
    val commissionDate: String = "",
    val sampleSource: String = "施工送检",
    val testCategory: String = "委托检验",
    val retestMode: RetestMode = RetestMode.none,
    val samplingLocation: String = "",
    val witness: String = "",
    val witnessPhone: String = "",
    val inspector: String = "",
    val inspectorPhone: String = "",
    val judgmentBasis: List<String> = emptyList(),
    val testingBasis: List<String> = emptyList(),
    val testParameters: List<String> = emptyList(),
    /** 选中标准并集的参数 code 集（墙塌缩过滤第一优先级；2026-12-13 塌缩对齐批收进 VM）。 */
    val selectedParamCodes: Set<String> = emptySet(),
    val remark: String = "",
    val contractSummary: Contract? = null,
    val errors: Set<String> = emptySet(),
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
)

/**
 * 接样单表单 VM（spec 2026-12-12「接样单表单」逐表单镜像 nextjs 正典）：17 字段状态机 + 默认值策略 + 合同预填 + 省键提交 + create→edit
 * 同屏流转。 默认值：委托日期=今天（clock 可注入假今天）；样品来源/检测类别/复验方式=固定首项；选合同预填四联系人。
 *
 * 提交编码（2026-12-12 二次裁定「以 nextjs 为主」）：可选文本 trim 后空→null（省键由 T1 生成 client explicitNulls=false
 * 兜底，后端语义=保持旧值——web「清不掉已填字段」是正典行为同构进 android）；三列表空→null；receivedBy= displayName.ifEmpty { username
 * }；projectName/clientUnit 取 contractSummary 现值随单落库；必填缺→errors 非空不提交。 CREATE 成功→state 切 EDIT +
 * receiptId=新 id（同屏流转，不导航）。
 *
 * 网络缝：生成 ReceiptsApi（构造同 ReceiptsApiSupport 形状，默认 `receiptsApi(store, tokens)`）经内部 scope 异步执行；
 * api/scope 可注入（MockEngine 穿真 wire 测试）。loadFailed=最后一笔 load/submit 网络失败（屏层据渲染错误条，下笔成功即清）。
 */
class ReceiptFormViewModel(
    store: SessionStore,
    tokens: TokenHolder,
    val contracts: List<Contract>,
    val currentUser: UserIdentity,
    val clock: LocalDate = LocalDate.now(),
    internal val api: ReceiptsApi = receiptsApi(store, tokens),
    /** 选中标准→参数 code 集装载缝（rules 域参数字典；屏层装配 client 注入，web 弹窗自持同构）。 */
    internal val standardParamLinks: suspend (String) -> Set<String>,
    internal val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
) {
  private val _state = MutableStateFlow(ReceiptFormUiState(commissionDate = clock.toString()))
  val state: StateFlow<ReceiptFormUiState> = _state.asStateFlow()

  /**
   * 屏层 onDispose 钩（2026-12-13 扫尾批 T3 teardown）：取消 VM scope 在途协程（loadForEdit/并集装载/submit）。 无此缝时关屏后
   * 在途网络跑完才死——白耗连接且回调触达已卸载屏。 取消后本 VM 不可再用（submit/loadForEdit 协程不入执行，ReceiptFormViewModelTest
   * onCancel 钉面）；屏层 DisposableEffect onDispose 一次性调用。
   */
  fun onCancel() {
    scope.cancel()
  }

  /**
   * EDIT 入口：GET 单回填全字段；commissionDate 空串→今天（假时钟）；contractSummary 从 contracts 列表按 contractId 带出（web
   * 同构：六单位卡同源）。失败→loadFailed=true（表单仍可用，web 容错同款）。
   */
  fun loadForEdit(receiptId: String) {
    scope.launch {
      // 容错不抛（ReceiptFormSources.loadSource 同形 runCatching——detekt TooGenericExceptionCaught 在案）：
      // 失败→loadFailed=true，表单仍可用；CancellationException 原样重抛（禁吞协程取消）
      runCatching {
            val resp = api.receiptsGetReceipt(receiptId)
            requireOk(resp)
            resp.body()
          }
          .fold(
              onSuccess = { receipt ->
                _state.value = _state.value.fromReceipt(receipt, receiptId)
                // 回填依据→并集装载（web 打开弹窗 initialValues 回填→useEffect 重跑同构；
                // 2026-12-13 塌缩对齐批：重载/重进=回填即塌缩，收进 VM 与手选同一触发链）
                refreshSelectedParamUnion()
              },
              onFailure = { e ->
                if (e is CancellationException) throw e
                _state.value = _state.value.copy(loadFailed = true)
              },
          )
    }
  }

  /**
   * 选合同：CREATE 预填四联系人（contract.witness→witness；witnessPhone/inspectionPerson→inspector/
   * inspectionPhone→inspectorPhone，**contract 字段非 null 才覆写**，仍可手改，2026-12-12 用户裁定）+ contractSummary
   * 带出六单位只读卡。未知 id→只落 contractId（web `if (c)` 同构）。
   */
  fun onContractSelected(id: String) {
    val contract = contracts.firstOrNull { it.id == id }
    _state.value = _state.value.copy(contractId = id, contractSummary = contract)
    if (contract != null) {
      val cur = _state.value
      _state.value =
          cur.copy(
              witness = contract.witness,
              witnessPhone = contract.witnessPhone ?: cur.witnessPhone,
              inspector = contract.inspectionPerson ?: cur.inspector,
              inspectorPhone = contract.inspectionPhone ?: cur.inspectorPhone,
          )
    }
  }

  /** 换报告名称：落 categoryCode 并清空判定依据/检测依据/检测参数与选中并集（web onChange 同构；并集同步清=墙立即回报告关联层）。 */
  fun onReportNameSelected(code: String) {
    _state.value =
        _state.value.copy(
            categoryCode = code,
            judgmentBasis = emptyList(),
            testingBasis = emptyList(),
            testParameters = emptyList(),
            selectedParamCodes = emptySet(),
        )
  }

  /** 文本/下拉统一入口（复验方式/来源/类别同走此门；retestMode 走契约 decode，未知名静默不动）。 */
  fun onFieldChange(key: String, value: String) {
    _state.value = _state.value.patchField(key, value)
  }

  /** 依据 toggle：role ∈ {"JUDGMENT","TESTING"}（裸 code 存取，web `value={s.code}` 同款）；并集随勾选重装。 */
  fun onToggleBasis(role: String, code: String) {
    _state.value =
        when (role) {
          "JUDGMENT" -> _state.value.copy(judgmentBasis = _state.value.judgmentBasis.toggled(code))
          "TESTING" -> _state.value.copy(testingBasis = _state.value.testingBasis.toggled(code))
          else -> _state.value
        }
    if (role == "JUDGMENT" || role == "TESTING") {
      refreshSelectedParamUnion()
    }
  }

  /**
   * 选中标准并集装载（2026-12-13 用户裁令「参数候选墙塌缩与 web 正典对齐」）：web ReceiptFormModal 的 selectedParamCodes
   * useEffect 跟随 judgmentBasis/testingBasis **每次**变化重跑——含打开弹窗 initialValues 回填（重载/重进）与手选；android
   * 原实现把并集放屏层 composable LaunchedEffect， 编辑重进时排在 receipt GET 之后且混入入口请求突发，失败/取消被静默吞成空集且无重试——塌缩
   * 只在首选时发生、重载不塌缩（T7 live 指纹）。收进 VM：回填/手选同一触发链。落位前快照比对 basis 未再变才写（防旧响应覆盖新状态）；单标准装载失败→该组按空集计（web
   * `.catch(() => [])` 同构），不吞其余标准的并集。
   */
  private fun refreshSelectedParamUnion() {
    val basis = _state.value.let { it.judgmentBasis + it.testingBasis }
    scope.launch {
      // 多标准 links 并行装载（2026-12-13 扫尾批 T4③，web Promise.all 同构）：全数在途，
      // 单标准失败按空组计（下方 fold），任一取消原样上抛。落位前快照比对防旧响应覆盖新状态。
      val union = coroutineScope {
        basis.map { code -> async { loadStandardParamLinks(code) } }.awaitAll().flatten().toSet()
      }
      val cur = _state.value
      if (cur.judgmentBasis + cur.testingBasis == basis) {
        _state.value = cur.copy(selectedParamCodes = union)
      }
    }
  }

  /** 单标准并集装载容错：网络/解码异常按空组计（web `.catch(() => [])` 同构）；取消原样上抛。 */
  private suspend fun loadStandardParamLinks(code: String): Set<String> = runCatching {
    standardParamLinks(code)
  }
      .fold(
          onSuccess = { it },
          onFailure = { e ->
            if (e is CancellationException) throw e
            emptySet()
          },
      )

  /** 参数 toggle（裸 code）。 */
  fun onToggleParameter(code: String) {
    _state.value = _state.value.copy(testParameters = _state.value.testParameters.toggled(code))
  }

  /**
   * 提交：必填缺→errors 三键域、不发起请求、onDone 同步回调；合法→saving=true 异步走 create/update。 sources=屏侧已装载三源 （T2 装载 +
   * T2 helpers 过滤的候选面在屏层消费；VM 不复拉，随签名传入保持屏/VM 分工单源）。
   */
  fun submit(sources: ReceiptFormSources, onDone: (ReceiptFormUiState) -> Unit) {
    val errors = requiredErrors()
    if (errors.isNotEmpty()) {
      val failed = _state.value.copy(errors = errors, saving = false)
      _state.value = failed
      onDone(failed)
      return
    }
    val start = _state.value.copy(errors = emptySet(), saving = true)
    _state.value = start
    scope.launch { submitNetwork(start, onDone) }
  }

  private suspend fun submitNetwork(
      start: ReceiptFormUiState,
      onDone: (ReceiptFormUiState) -> Unit,
  ) {
    // 网络失败→saving 复位 + loadFailed=true（onDone 带失败态回屏层渲染错误条）；取消原样重抛
    runCatching {
          val resp =
              if (start.mode == ReceiptFormMode.EDIT && start.receiptId != null) {
                api.receiptsUpdateReceipt(start.receiptId, updateRequest(start))
              } else {
                api.receiptsCreateReceipt(createRequest(start))
              }
          requireOk(resp)
          resp.body()
        }
        .fold(
            onSuccess = { receipt ->
              val done =
                  _state.value.copy(
                      mode = ReceiptFormMode.EDIT,
                      receiptId = receipt.id,
                      saving = false,
                      loadFailed = false,
                  )
              _state.value = done
              onDone(done)
            },
            onFailure = { e ->
              if (e is CancellationException) throw e
              val failed = _state.value.copy(saving = false, loadFailed = true)
              _state.value = failed
              onDone(failed)
            },
        )
  }

  /** 必填校验三键（web 正典同款）：contractId/categoryCode 非空；commissionCode trim 后非空。 */
  private fun requiredErrors(): Set<String> = buildSet {
    val s = _state.value
    if (s.contractId.isBlank()) add("contractId")
    if (s.categoryCode.isBlank()) add("categoryCode")
    if (s.commissionCode.trim().isEmpty()) add("commissionCode")
  }

  private fun ReceiptFormUiState.fromReceipt(r: SampleReceipt, id: String): ReceiptFormUiState =
      copy(
          mode = ReceiptFormMode.EDIT,
          receiptId = id,
          contractId = r.contractId,
          categoryCode = r.categoryCode,
          commissionCode = r.commissionCode,
          commissionDate = r.commissionDate.ifEmpty { clock.toString() },
          sampleSource = r.sampleSource,
          testCategory = r.testCategory,
          retestMode = r.retestMode ?: RetestMode.none,
          samplingLocation = r.samplingLocation.orEmpty(),
          witness = r.witness.orEmpty(),
          witnessPhone = r.witnessPhone.orEmpty(),
          inspector = r.inspector.orEmpty(),
          inspectorPhone = r.inspectorPhone.orEmpty(),
          judgmentBasis = r.judgmentBasis.orEmpty(),
          testingBasis = r.testingBasis.orEmpty(),
          testParameters = r.testParameters.orEmpty(),
          remark = r.remark.orEmpty(),
          contractSummary = contracts.firstOrNull { it.id == r.contractId },
          errors = emptySet(),
          loadFailed = false,
      )

  /** receivedBy 真源：displayName 空串回退 username（ifEmpty 链，禁 ?:——空串回退坑）。 */
  private fun receivedBy(): String = currentUser.displayName.ifEmpty { currentUser.username }

  /** create 请求全参构造：17 字段内字段按提交编码落位，表单外字段显式 null（省键由 T1 兜）。 */
  private fun createRequest(s: ReceiptFormUiState): CreateSampleReceiptRequest =
      CreateSampleReceiptRequest(
          contractId = s.contractId,
          commissionCode = s.commissionCode.trim(),
          commissionDate = s.commissionDate.ifBlank { clock.toString() },
          categoryCode = s.categoryCode,
          receivedBy = receivedBy(),
          sampleSource = s.sampleSource,
          testCategory = s.testCategory,
          commissionRegisterCode = null,
          commissionRegisterDate = null,
          projectName = s.contractSummary?.projectName ?: "",
          clientUnit = s.contractSummary?.clientUnit ?: "",
          buildingUnit = s.contractSummary?.buildingUnit,
          supervisorUnit = s.contractSummary?.supervisorUnit,
          constructionUnit = s.contractSummary?.constructionUnit,
          witnessUnit = s.contractSummary?.witnessUnit,
          samplingLocation = s.samplingLocation.trim().ifEmpty { null },
          witness = s.witness.trim().ifEmpty { null },
          witnessPhone = s.witnessPhone.trim().ifEmpty { null },
          inspector = s.inspector.trim().ifEmpty { null },
          inspectorPhone = s.inspectorPhone.trim().ifEmpty { null },
          testEnvironment = null,
          mainEquipment = null,
          testOperator = null,
          testStartDate = null,
          testEndDate = null,
          originalRecordNo = null,
          retestMode = s.retestMode,
          remark = s.remark.trim().ifEmpty { null },
          judgmentBasis = s.judgmentBasis.ifEmpty { null },
          testingBasis = s.testingBasis.ifEmpty { null },
          testParameters = s.testParameters.ifEmpty { null },
      )

  /** update 请求全参构造（web 编辑同款全量形状：未提及字段经省键保持旧值）。 */
  private fun updateRequest(s: ReceiptFormUiState): UpdateSampleReceiptRequest =
      UpdateSampleReceiptRequest(
          contractId = s.contractId,
          commissionCode = s.commissionCode.trim(),
          commissionDate = s.commissionDate.ifBlank { clock.toString() },
          commissionRegisterCode = null,
          commissionRegisterDate = null,
          categoryCode = s.categoryCode,
          projectName = s.contractSummary?.projectName ?: "",
          clientUnit = s.contractSummary?.clientUnit ?: "",
          buildingUnit = s.contractSummary?.buildingUnit,
          supervisorUnit = s.contractSummary?.supervisorUnit,
          constructionUnit = s.contractSummary?.constructionUnit,
          witnessUnit = s.contractSummary?.witnessUnit,
          samplingLocation = s.samplingLocation.trim().ifEmpty { null },
          witness = s.witness.trim().ifEmpty { null },
          witnessPhone = s.witnessPhone.trim().ifEmpty { null },
          inspector = s.inspector.trim().ifEmpty { null },
          inspectorPhone = s.inspectorPhone.trim().ifEmpty { null },
          receivedBy = receivedBy(),
          sampleSource = s.sampleSource,
          testCategory = s.testCategory,
          testEnvironment = null,
          mainEquipment = null,
          testOperator = null,
          testStartDate = null,
          testEndDate = null,
          originalRecordNo = null,
          retestMode = s.retestMode,
          remark = s.remark.trim().ifEmpty { null },
          judgmentBasis = s.judgmentBasis.ifEmpty { null },
          testingBasis = s.testingBasis.ifEmpty { null },
          testParameters = s.testParameters.ifEmpty { null },
      )

  private fun ReceiptFormUiState.patchField(key: String, value: String): ReceiptFormUiState =
      when (key) {
        "retestMode" -> RetestMode.decode(value)?.let { copy(retestMode = it) } ?: this
        else -> patchText(key, value)
      }

  private fun ReceiptFormUiState.patchText(key: String, value: String): ReceiptFormUiState =
      when (key) {
        "contractId" -> copy(contractId = value)
        "categoryCode" -> copy(categoryCode = value)
        "commissionCode" -> copy(commissionCode = value)
        "commissionDate" -> copy(commissionDate = value)
        "sampleSource" -> copy(sampleSource = value)
        "testCategory" -> copy(testCategory = value)
        "samplingLocation" -> copy(samplingLocation = value)
        "witness" -> copy(witness = value)
        "witnessPhone" -> copy(witnessPhone = value)
        "inspector" -> copy(inspector = value)
        "inspectorPhone" -> copy(inspectorPhone = value)
        "remark" -> copy(remark = value)
        else -> this
      }

  private fun List<String>.toggled(code: String): List<String> =
      if (code in this) this - code else this + code
}
