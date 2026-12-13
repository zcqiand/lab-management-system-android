package io.xr.harness.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.xr.harness.ReceiptFormTarget
import io.xr.harness.ReportPreviewScreen
import io.xr.harness.core.ApiGlue
import io.xr.harness.core.AuthError
import io.xr.harness.core.ReceiptFormSources
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.WhoamiUser
import io.xr.harness.core.candidatesForRole
import io.xr.harness.core.flowStageLabel
import io.xr.harness.core.loadReceiptFormSources
import io.xr.harness.core.parameterCandidates
import io.xr.harness.core.rulesBaseUrl
import io.xr.harness.ui.ReceiptDeleteViewModel
import io.xr.harness.ui.ReceiptDetailViewModel
import io.xr.harness.ui.ReceiptFormMode
import io.xr.harness.ui.ReceiptFormUiState
import io.xr.harness.ui.ReceiptFormViewModel
import io.xr.harness.ui.SampleManagerViewModel
import io.xr.harness.ui.UserIdentity
import io.xr.lab.shared.api.ContractsApi
import io.xr.lab.shared.api.InspectionDictionaryApi
import io.xr.lab.shared.api.ReportNamesApi
import io.xr.lab.shared.models.Contract
import io.xr.lab.shared.models.FlowHistoryEntry
import io.xr.lab.shared.models.InspectionStandard
import io.xr.lab.shared.models.InspectionStandardRole
import io.xr.lab.shared.models.ReceiptResult
import io.xr.lab.shared.models.RetestMode
import io.xr.lab.shared.models.SampleReceipt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 接样单详情/表单屏（swift ReceiptDetailView 同构，M03.F01.I02/I06）。 旧 5 字段表单件（fieldsFrom/formLabels/
 * ReceiptFormFields 依赖面）已随 ReceiptFormViewModel 重写退役；全字段单屏分区表单本体归 Task 4 重写。
 */

/** 合同下拉分页（三源同款 page=1 单页；与 web store 合同源同语义，页大小 200 覆盖常规量级）。 */
private const val FORM_CONTRACT_PAGE_SIZE = 200

/** 下拉选项（value=提交值，label=显示文案；裸 code 存取，web `value={s.code}` 同款）。 */
private data class FormDropdownOption(val value: String, val label: String)

/** chip 项（code=提交值，label=显示文案）。 */
private data class FormChipItem(val code: String, val label: String)

/** 固定值域（spec 2026-12-12 Global Constraints：值/显示同文）。 */
private val FORM_SAMPLE_SOURCES = listOf("施工送检", "现场抽样", "监督抽查")
private val FORM_TEST_CATEGORIES = listOf("委托检验", "见证取样", "监督抽查")

/** 复验方式 label 映射（web retestMode.ts RETEST_MODE_LABELS 同构）。 */
private val FORM_RETEST_MODE_LABELS =
    mapOf(
        "none" to "无",
        "double" to "双倍复验",
        "original" to "原样复验",
    )

/** 必填三键错误文案（web errors 同款）。 */
private val FORM_ERROR_COPY =
    mapOf(
        "contractId" to "请选择合同",
        "categoryCode" to "请选择报告名称",
        "commissionCode" to "委托书编号必填",
    )

/** 必填键→内联红字（web `{errors.x && <p>}` 同构；未挂错返回 null）。 */
private fun Set<String>.errorCopy(key: String): String? =
    if (key in this) FORM_ERROR_COPY[key] else null

/**
 * 接样单表单屏（Task 4 单屏分区滚动重写，spec 2026-12-12 方案 A；web ReceiptFormModal 逐表单镜像）。 数据面：合同/三源字典屏层装载（T2
 * loader）；依据/参数候选过滤=T2 纯函数引擎；17 字段状态机=T3 VM； 路由面只传 target/user/isProdBuild/store/tokens（onDismiss
 * 关屏；create 成功同屏切编辑态不导航）。 合同/报告名称下拉只列已提供选项——EDIT 态未知 id 险面由此保持不可达。
 */
// @entry M03.F01.I02 — 接样单新建/编辑全字段表单（单屏分区滚动）
// LongParameterList 定向豁免（2026-12-13 扫尾批 T4：文件级排除收窄至此）：路由适配面
// target/user/isProdBuild/onDismiss/store/tokens 六参=SDD brief 钉签名（原 detekt.yml 文件级排除
// 附带覆盖同文件 ReceiptDetailScreen，收窄为逐函数豁免）
@Suppress("LongParameterList")
@Composable
internal fun ReceiptFormScreen(
    target: ReceiptFormTarget,
    user: WhoamiUser?,
    isProdBuild: Boolean,
    onDismiss: () -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  var contracts by remember { mutableStateOf<List<Contract>?>(null) }
  LaunchedEffect(Unit) {
    runCatching { loadFormContracts(store, tokens) }
        .fold(
            onSuccess = { contracts = it },
            onFailure = { e ->
              if (e is CancellationException) throw e
              contracts = emptyList()
            },
        )
  }
  val loadedContracts = contracts
  if (loadedContracts == null) {
    FormLoadingScaffold(onDismiss = onDismiss)
    return
  }
  val reportNamesClient = remember { formReportNamesApi(store, tokens, isProdBuild) }
  val dictionaryClient = remember { formDictionaryApi(store, tokens, isProdBuild) }
  val vm =
      rememberReceiptFormViewModel(
          store = store,
          tokens = tokens,
          user = user,
          contracts = loadedContracts,
          // 选中标准并集装载缝（rules 域参数字典；2026-12-13 塌缩对齐批收进 VM，屏层只装配 client）
          standardParamLinks = { code -> loadStandardParameterCodes(dictionaryClient, code) },
      )
  var sources by remember { mutableStateOf<ReceiptFormSources?>(null) }
  LaunchedEffect(Unit) {
    runCatching { loadReceiptFormSources(reportNamesClient, dictionaryClient) }
        .fold(
            onSuccess = { sources = it },
            onFailure = { e ->
              if (e is CancellationException) throw e
              sources = ReceiptFormSources(emptyList(), emptyList(), emptyList(), failed = true)
            },
        )
  }
  LaunchedEffect(vm) { target.id?.let { vm.loadForEdit(it) } }

  // 样品管理分区（T6 实装 T4 槽位）：receipt 本体补拉+VM 构造收进 rememberSampleReceipt/SampleSectionSlot
  // （样品 VM 需 receipt 本体——id+commissionCode 编号前缀真源；表单 VM 只留 receiptId）。
  val formState by vm.state.collectAsState()
  val sampleReceipt =
      rememberSampleReceipt(store = store, tokens = tokens, receiptId = formState.receiptId)

  ReceiptFormBody(
      vm = vm,
      contracts = loadedContracts,
      sources = sources,
      reportNamesClient = reportNamesClient,
      onDismiss = onDismiss,
      sampleSection = {
        val r = sampleReceipt
        if (r != null) {
          SampleSectionSlot(store = store, tokens = tokens, receipt = r, isProdBuild = isProdBuild)
        }
      },
  )
}

/** 表单 VM 构造（合同装载完成后按 contracts remember）；identity 空值回退链注释见函数体。 */
@Composable
private fun rememberReceiptFormViewModel(
    store: SessionStore,
    tokens: TokenHolder,
    user: WhoamiUser?,
    contracts: List<Contract>,
    standardParamLinks: suspend (String) -> Set<String>,
): ReceiptFormViewModel {
  val vm =
      remember(contracts) {
        ReceiptFormViewModel(
            store = store,
            tokens = tokens,
            contracts = contracts,
            currentUser =
                UserIdentity(
                    username = user?.username ?: store.username.orEmpty(),
                    // displayName 允许空串——receivedBy 走 VM 内 ifEmpty 回退链（禁 ?: 兜空串坑）
                    displayName = user?.displayName.orEmpty(),
                ),
            standardParamLinks = standardParamLinks,
        )
      }
  // teardown（2026-12-13 扫尾批 T3）：关屏取消在途 loadForEdit/并集装载/submit 协程
  DisposableEffect(vm) { onDispose { vm.onCancel() } }
  return vm
}

/**
 * EDIT 态按 receiptId 补拉 receipt 本体（样品 VM 构造需 id+commissionCode 编号前缀真源；表单 VM 只留 receiptId）。EDIT
 * 态（loadForEdit 成功或 create 同屏切 EDIT）id 到位时拉一次，已拉到同 id 不重拉； 补拉失败→保持 null=分区不渲染，表单主流程不受影响（额外 GET
 * 记录在案，T3 VM 未动）。
 */
@Composable
private fun rememberSampleReceipt(
    store: SessionStore,
    tokens: TokenHolder,
    receiptId: String?,
): SampleReceipt? {
  var sampleReceipt by remember { mutableStateOf<SampleReceipt?>(null) }
  LaunchedEffect(receiptId) {
    val id = receiptId ?: return@LaunchedEffect
    if (sampleReceipt?.id == id) {
      return@LaunchedEffect
    }
    runCatching { receiptsApi(store, tokens).receiptsGetReceipt(id) }
        .fold(
            onSuccess = { resp ->
              requireOk(resp)
              sampleReceipt = resp.body()
            },
            onFailure = { e -> if (e is CancellationException) throw e },
        )
  }
  return sampleReceipt
}

/** 分区槽内容（T6）：按 receipt id remember VM（重进编辑换单不串 VM；SampleManagerSection 自行 reload）。 */
@Composable
private fun SampleSectionSlot(
    store: SessionStore,
    tokens: TokenHolder,
    receipt: SampleReceipt,
    isProdBuild: Boolean,
) {
  val vm =
      remember(receipt.id) {
        SampleManagerViewModel(
            store = store,
            tokens = tokens,
            receipt = receipt,
            isProdBuild = isProdBuild,
        )
      }
  // teardown（2026-12-13 扫尾批 T6+Minor-9）：关屏取消在途协程并 close 自建 engine
  DisposableEffect(vm) { onDispose { vm.onCancel() } }
  SampleManagerSection(vm)
}

/** 合同列表装载（下拉选项真源；失败→空列表=无选项，禁 demo 字面量兜底）。 */
private suspend fun loadFormContracts(store: SessionStore, tokens: TokenHolder): List<Contract> {
  val resp =
      formContractsApi(store, tokens)
          .contractsListContracts(page = 1, pageSize = FORM_CONTRACT_PAGE_SIZE)
  requireOk(resp)
  return resp.body().items
}

/**
 * 依据/参数候选关联面（屏层拉取的角色标准 code 集 + 报告参数 code 集；过滤引擎=T2 纯函数）。 选中标准并集（selectedParamCodes）已收进
 * VM（2026-12-13 塌缩对齐批——回填/手选同一触发链）。
 */
private data class BasisLinkState(
    val judgmentCodes: Set<String>,
    val testingCodes: Set<String>,
    val reportParamCodes: Set<String>,
)

/** 关联面装载（web useEffect 两面同构：报告名称→角色标准/报告参数；选中并集装载在 VM refreshSelectedParamUnion）。 */
@Composable
private fun rememberBasisLinkState(
    categoryCode: String,
    reportNamesClient: ReportNamesApi,
): BasisLinkState {
  var judgmentCodes by remember { mutableStateOf(emptySet<String>()) }
  var testingCodes by remember { mutableStateOf(emptySet<String>()) }
  var reportParamCodes by remember { mutableStateOf(emptySet<String>()) }

  // 报告名称→角色标准关联 + 报告参数关联（web useEffect 同构，顺序装载确定性）
  LaunchedEffect(categoryCode) {
    if (categoryCode.isEmpty()) {
      judgmentCodes = emptySet()
      testingCodes = emptySet()
      reportParamCodes = emptySet()
    } else {
      judgmentCodes =
          loadRoleStandardCodes(reportNamesClient, categoryCode, InspectionStandardRole.JUDGMENT)
      testingCodes =
          loadRoleStandardCodes(reportNamesClient, categoryCode, InspectionStandardRole.TESTING)
      reportParamCodes = loadReportParameterCodes(reportNamesClient, categoryCode)
    }
  }
  return BasisLinkState(judgmentCodes, testingCodes, reportParamCodes)
}

/**
 * 表单屏本体：四可折叠分区滚动 + 底部保存条（分区内容拆各 SectionContent； 依据/参数候选关联面屏层拉取， 过滤引擎=T2 纯函数
 * candidatesForRole/parameterCandidates）。 LongParameterList 定向豁免（2026-12-13 扫尾批 T4
 * 收窄）：vm/合同/三源/rules client/ 关屏/样品分区槽六参=分区内容装配面本身。
 */
@Suppress("LongParameterList")
@Composable
private fun ReceiptFormBody(
    vm: ReceiptFormViewModel,
    contracts: List<Contract>,
    sources: ReceiptFormSources?,
    reportNamesClient: ReportNamesApi,
    onDismiss: () -> Unit,
    sampleSection: @Composable () -> Unit,
) {
  val s by vm.state.collectAsState()
  val links =
      rememberBasisLinkState(categoryCode = s.categoryCode, reportNamesClient = reportNamesClient)

  Column(modifier = Modifier.fillMaxSize()) {
    FormHeaderBar(mode = s.mode, onDismiss = onDismiss)
    if (s.loadFailed) {
      Text(
          text = "网络请求失败，请重试",
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(horizontal = 16.dp),
      )
    }
    FormScrollSections(
        vm = vm,
        s = s,
        contracts = contracts,
        sources = sources,
        links = links,
        sampleSection = sampleSection,
        // ColumnScope.weight 须在本 Column 作用域内取——滚动列高度由宿主 Column 分配
        modifier = Modifier.weight(1f),
    )
    SaveBottomBar(vm = vm, saving = s.saving, sources = sources)
  }
}

/**
 * 四可折叠分区滚动列（rememberSaveable 展开态；编辑态追加样品管理分区——T6 SampleManagerSection 实装）。 LongParameterList
 * 定向豁免（2026-12-13 扫尾批 T4 收窄）：vm+s 快照+合同/三源/关联面+样品分区槽+modifier 七参=分区装配面本身。
 */
@Suppress("LongParameterList")
@Composable
private fun FormScrollSections(
    vm: ReceiptFormViewModel,
    s: ReceiptFormUiState,
    contracts: List<Contract>,
    sources: ReceiptFormSources?,
    links: BasisLinkState,
    sampleSection: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
  var basicExpanded by rememberSaveable { mutableStateOf(true) }
  var inspectionExpanded by rememberSaveable { mutableStateOf(true) }
  var basisExpanded by rememberSaveable { mutableStateOf(true) }
  var remarkExpanded by rememberSaveable { mutableStateOf(true) }

  Column(
      modifier =
          modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
  ) {
    FormSection(
        title = "基本信息",
        expanded = basicExpanded,
        onToggle = { basicExpanded = !basicExpanded },
    ) {
      BasicSectionContent(vm = vm, s = s, contracts = contracts, sources = sources)
    }
    FormSection(
        title = "送检信息",
        expanded = inspectionExpanded,
        onToggle = { inspectionExpanded = !inspectionExpanded },
    ) {
      InspectionDomainFields(vm = vm, s = s)
      InspectionContactFields(vm = vm, s = s)
    }
    FormSection(
        title = "依据与参数",
        expanded = basisExpanded,
        onToggle = { basisExpanded = !basisExpanded },
    ) {
      BasisSectionContent(vm = vm, s = s, sources = sources, links = links)
    }
    FormSection(
        title = "备注",
        expanded = remarkExpanded,
        onToggle = { remarkExpanded = !remarkExpanded },
    ) {
      TextFieldField(
          label = "备注",
          value = s.remark,
          onValueChange = { vm.onFieldChange("remark", it) },
      )
    }
    if (s.mode == ReceiptFormMode.EDIT) {
      sampleSection()
    }
  }
}

/** 顶部标题/取消行（create 成功同屏切编辑态——标题随 mode 翻转，不导航）。 */
@Composable
private fun FormHeaderBar(mode: ReceiptFormMode, onDismiss: () -> Unit) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Button(onClick = onDismiss) { Text(text = "取消") }
    Spacer(modifier = Modifier.width(12.dp))
    Text(
        text = if (mode == ReceiptFormMode.EDIT) "编辑接样单" else "新建接样单",
        style = MaterialTheme.typography.headlineMedium,
    )
  }
}

/** 基本信息分区内容：合同/报告名称下拉（编辑态锁死）+ 六单位只读卡 + 委托书编号/委托日期。 */
@Composable
private fun BasicSectionContent(
    vm: ReceiptFormViewModel,
    s: ReceiptFormUiState,
    contracts: List<Contract>,
    sources: ReceiptFormSources?,
) {
  DropdownField(
      label = "所属合同 *",
      value = s.contractSummary?.let { "${it.contractCode}　${it.projectName}" }.orEmpty(),
      enabled = s.mode != ReceiptFormMode.EDIT,
      options =
          contracts.map { c ->
            FormDropdownOption(value = c.id, label = "${c.contractCode}　${c.projectName}")
          },
      errorText = s.errors.errorCopy("contractId"),
      onSelect = { vm.onContractSelected(it.value) },
  )
  DropdownField(
      label = "报告名称 *",
      // 关闭态显选中 option 的 name（web 正典同构，合同下拉同姿势）；未知 code 回退显 code。
      value =
          sources?.reportNames?.firstOrNull { it.code == s.categoryCode }?.name ?: s.categoryCode,
      enabled = s.mode != ReceiptFormMode.EDIT,
      options =
          sources?.reportNames?.map { r -> FormDropdownOption(r.code, r.name) } ?: emptyList(),
      errorText = s.errors.errorCopy("categoryCode"),
      onSelect = { vm.onReportNameSelected(it.value) },
  )
  ContractUnitsCard(contract = s.contractSummary)
  TextFieldField(
      label = "委托书编号 *",
      value = s.commissionCode,
      placeholder = "如 WT-2024-0801-01",
      errorText = s.errors.errorCopy("commissionCode"),
      onValueChange = { vm.onFieldChange("commissionCode", it) },
  )
  DateField(
      label = "委托日期",
      value = s.commissionDate,
      onPick = { vm.onFieldChange("commissionDate", it) },
  )
}

/** 送检信息分区内容（值域面）：样品来源/检测类别/复验方式三固定域下拉 + 取样地点。 */
@Composable
private fun InspectionDomainFields(vm: ReceiptFormViewModel, s: ReceiptFormUiState) {
  DropdownField(
      label = "样品来源",
      value = s.sampleSource,
      enabled = true,
      options = FORM_SAMPLE_SOURCES.map { FormDropdownOption(it, it) },
      errorText = null,
      onSelect = { vm.onFieldChange("sampleSource", it.value) },
  )
  DropdownField(
      label = "检测类别",
      value = s.testCategory,
      enabled = true,
      options = FORM_TEST_CATEGORIES.map { FormDropdownOption(it, it) },
      errorText = null,
      onSelect = { vm.onFieldChange("testCategory", it.value) },
  )
  DropdownField(
      label = "复验方式",
      value = FORM_RETEST_MODE_LABELS[s.retestMode.value] ?: s.retestMode.value,
      enabled = true,
      options =
          RetestMode.entries.map { m ->
            FormDropdownOption(m.value, FORM_RETEST_MODE_LABELS[m.value] ?: m.value)
          },
      errorText = null,
      onSelect = { vm.onFieldChange("retestMode", it.value) },
  )
  TextFieldField(
      label = "取样地点",
      value = s.samplingLocation,
      onValueChange = { vm.onFieldChange("samplingLocation", it) },
  )
}

/** 送检信息分区内容（联系人面）：见证人/电话 + 送检人/电话（电话 KeyboardType.Phone）。 */
@Composable
private fun InspectionContactFields(vm: ReceiptFormViewModel, s: ReceiptFormUiState) {
  TextFieldField(
      label = "见证人",
      value = s.witness,
      onValueChange = { vm.onFieldChange("witness", it) },
  )
  TextFieldField(
      label = "见证人电话",
      value = s.witnessPhone,
      keyboardType = KeyboardType.Phone,
      onValueChange = { vm.onFieldChange("witnessPhone", it) },
  )
  TextFieldField(
      label = "送检人",
      value = s.inspector,
      onValueChange = { vm.onFieldChange("inspector", it) },
  )
  TextFieldField(
      label = "送检人电话",
      value = s.inspectorPhone,
      keyboardType = KeyboardType.Phone,
      onValueChange = { vm.onFieldChange("inspectorPhone", it) },
  )
}

/** 依据与参数分区内容：sources 门控（加载中行内 loading/失败红条）+ 三 chip 组（T2 过滤引擎）。 */
@Composable
private fun BasisSectionContent(
    vm: ReceiptFormViewModel,
    s: ReceiptFormUiState,
    sources: ReceiptFormSources?,
    links: BasisLinkState,
) {
  val src = sources
  if (src == null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CircularProgressIndicator(modifier = Modifier.size(16.dp))
      Text(text = "来源加载中…", style = MaterialTheme.typography.bodySmall)
    }
    return
  }
  if (src.failed) {
    Text(
        text = "来源数据加载失败，部分选项可能缺失",
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
  }
  BasisGroup(
      label = "判定依据",
      candidates = candidatesForRole(src.standards, links.judgmentCodes),
      selected = s.judgmentBasis,
      onToggle = { vm.onToggleBasis("JUDGMENT", it) },
  )
  BasisGroup(
      label = "检测依据",
      candidates = candidatesForRole(src.standards, links.testingCodes),
      selected = s.testingBasis,
      onToggle = { vm.onToggleBasis("TESTING", it) },
  )
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(
        text = "检测参数" + paramHint(s.selectedParamCodes, links.reportParamCodes),
        style = MaterialTheme.typography.bodyMedium,
    )
    ChipGroup(
        items =
            parameterCandidates(src.parameters, s.selectedParamCodes, links.reportParamCodes).map {
                p ->
              val label = p.unit?.let { unit -> "${p.name}（$unit）" } ?: p.name
              FormChipItem(code = p.code, label = label)
            },
        selected = s.testParameters,
        emptyCopy = "（无参数）",
        onToggle = { vm.onToggleParameter(it) },
    )
  }
}

/** 底部保存条：saving 禁连点；sources 未装载禁提交；errors 内联红字在各字段下（上同）。 */
@Composable
private fun SaveBottomBar(vm: ReceiptFormViewModel, saving: Boolean, sources: ReceiptFormSources?) {
  val src = sources
  Button(
      onClick = { if (src != null) vm.submit(src) {} },
      enabled = !saving && src != null,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    Text(text = if (saving) "保存中…" else "保存")
  }
}

/** 检测参数 label 三态提示（web 同款：选中并集空时注明当前候选面）。 */
private fun paramHint(selectedUnion: Set<String>, reportLinked: Set<String>): String =
    if (selectedUnion.isEmpty()) {
      if (reportLinked.isNotEmpty()) "（未选标准时显示报告关联参数）" else "（未选标准时显示全部）"
    } else {
      ""
    }

/** 可折叠分区（header 行点击翻转；内容 AnimatedVisibility）。 */
@Composable
private fun FormSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f),
      )
      Text(text = if (expanded) "▾" else "▸", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    AnimatedVisibility(visible = expanded) { Column(content = content) }
  }
}

/**
 * 合同下拉（只列已提供合同；编辑态禁改；显示 `contractCode　projectName` 全角空格连接）。 LongParameterList 定向豁免 （2026-12-13 扫尾批
 * T4 收窄）：label/value/enabled/options/errorText/onSelect=下拉字段面本身。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList")
@Composable
private fun DropdownField(
    label: String,
    value: String,
    enabled: Boolean,
    options: List<FormDropdownOption>,
    errorText: String?,
    onSelect: (FormDropdownOption) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
    ) {
      OutlinedTextField(
          value = value,
          onValueChange = {},
          readOnly = true,
          enabled = enabled,
          label = { Text(text = label) },
          singleLine = true,
          isError = errorText != null,
          modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        options.forEach { option ->
          DropdownMenuItem(
              text = { Text(text = option.label) },
              onClick = {
                expanded = false
                onSelect(option)
              },
          )
        }
      }
    }
    errorText?.let {
      Text(
          text = it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/** 依据 chip 组（标准 `code name`；空候选=（该报告名称未关联标准），web 同文案）。 */
@Composable
private fun BasisGroup(
    label: String,
    candidates: List<InspectionStandard>,
    selected: List<String>,
    onToggle: (String) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium)
    ChipGroup(
        items =
            candidates.map { std ->
              FormChipItem(code = std.code, label = "${std.code} ${std.name}")
            },
        selected = selected,
        emptyCopy = "（该报告名称未关联标准）",
        onToggle = onToggle,
    )
  }
}

/** chip 组（FilterChip FlowRow；空集显示 emptyCopy，web 空候选文案同款）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(
    items: List<FormChipItem>,
    selected: List<String>,
    emptyCopy: String,
    onToggle: (String) -> Unit,
) {
  if (items.isEmpty()) {
    Text(
        text = emptyCopy,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  } else {
    FlowRow(modifier = Modifier.fillMaxWidth()) {
      items.forEach { item ->
        FilterChip(
            selected = item.code in selected,
            onClick = { onToggle(item.code) },
            label = { Text(text = item.label) },
        )
      }
    }
  }
}

/**
 * 文本字段（label/placeholder/错误红字；电话面传 KeyboardType.Phone）。 LongParameterList 定向豁免（2026-12-13 扫尾批 T4
 * 收窄）：label/value/errorText/placeholder/keyboardType/onValueChange=文本字段面本身。
 */
@Suppress("LongParameterList")
@Composable
private fun TextFieldField(
    label: String,
    value: String,
    errorText: String? = null,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        singleLine = true,
        isError = errorText != null,
        placeholder = { placeholder?.let { Text(text = it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
    errorText?.let {
      Text(
          text = it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/** 日期字段（只读框 + 覆盖点击层 → Material3 DatePickerDialog；ISO 日期存取）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: String, onPick: (String) -> Unit) {
  var showPicker by rememberSaveable { mutableStateOf(false) }
  Box(modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(text = label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    // 只读框吞点击——透明覆盖层承接点选弹日期选择器
    Box(modifier = Modifier.matchParentSize().clickable { showPicker = true })
  }
  if (showPicker) {
    val dateState = rememberDatePickerState(initialSelectedDateMillis = value.toEpochMillisUtc())
    DatePickerDialog(
        onDismissRequest = { showPicker = false },
        confirmButton = {
          TextButton(
              onClick = {
                dateState.selectedDateMillis?.let { onPick(it.toIsoDateUtc()) }
                showPicker = false
              },
          ) {
            Text(text = "确定")
          }
        },
        dismissButton = { TextButton(onClick = { showPicker = false }) { Text(text = "取消") } },
    ) {
      DatePicker(state = dateState)
    }
  }
}

/** ISO 日期→DatePicker UTC 毫秒（解析失败→null，选择器落默认视图）。 */
private fun String.toEpochMillisUtc(): Long? = runCatching {
  LocalDate.parse(this).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}
    .getOrNull()

/** DatePicker UTC 毫秒→ISO 日期（UTC 取日，防时区偏移翻日）。 */
private fun Long.toIsoDateUtc(): String =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate().toString()

/** 六单位只读卡（选中合同带出；缺失单位显示 —，DetailRow 同款）。 */
@Composable
private fun ContractUnitsCard(contract: Contract?) {
  if (contract == null) {
    return
  }
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceVariant)
              .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    DetailRow(title = "工程名称", value = contract.projectName)
    DetailRow(title = "委托单位", value = contract.clientUnit)
    DetailRow(title = "建设单位", value = contract.buildingUnit)
    DetailRow(title = "监理单位", value = contract.supervisorUnit)
    DetailRow(title = "施工单位", value = contract.constructionUnit)
    DetailRow(title = "见证单位", value = contract.witnessUnit)
  }
}

/** 合同装载期脚手架（VM 依赖 contracts 列表构造——列表到齐前只给取消出口，无表单态）。 */
@Composable
private fun FormLoadingScaffold(onDismiss: () -> Unit) {
  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Button(onClick = onDismiss) { Text(text = "取消") }
      Spacer(modifier = Modifier.width(12.dp))
      Text(text = "加载中…", style = MaterialTheme.typography.headlineMedium)
    }
  }
}

/** 角色→标准 code 集装载（非 2xx/网络失败→空集，web catch 同构；取消原样重抛）。 */
private suspend fun loadRoleStandardCodes(
    api: ReportNamesApi,
    reportNameCode: String,
    role: InspectionStandardRole,
): Set<String> = runCatching {
  val resp =
      api.reportNamesListReportNameStandardLinks(
          reportNameCode = reportNameCode,
          role = role,
      )
  if (resp.success) resp.body().items.map { it.inspectionStandardCode }.toSet() else emptySet()
}
    .fold(
        onSuccess = { it },
        onFailure = { e ->
          if (e is CancellationException) throw e
          emptySet()
        },
    )

/** 报告名称→参数 code 集装载（未选标准时的候选兜底面）。 */
private suspend fun loadReportParameterCodes(
    api: ReportNamesApi,
    reportNameCode: String,
): Set<String> = runCatching {
  val resp = api.reportNamesListReportNameParameterLinks(reportNameCode = reportNameCode)
  if (resp.success) resp.body().items.map { it.inspectionParameterCode }.toSet() else emptySet()
}
    .fold(
        onSuccess = { it },
        onFailure = { e ->
          if (e is CancellationException) throw e
          emptySet()
        },
    )

/** 选中标准→参数 code 集装载（standardParameterLinks，selectedParamCodes 并集的原料）。 */
private suspend fun loadStandardParameterCodes(
    api: InspectionDictionaryApi,
    standardCode: String,
): Set<String> = runCatching {
  val resp =
      api.inspectionDictionaryListStandardParameterLinks(
          inspectionStandardCode = standardCode,
      )
  if (resp.success) resp.body().items.map { it.inspectionParameterCode }.toSet() else emptySet()
}
    .fold(
        onSuccess = { it },
        onFailure = { e ->
          if (e is CancellationException) throw e
          emptySet()
        },
    )

/** 合同 client（会话基址；receiptsApi 同款构造姿势）。 */
private fun formContractsApi(store: SessionStore, tokens: TokenHolder): ContractsApi {
  val baseUrl = store.baseUrl ?: throw AuthError.ClientNotConfigured()
  return ContractsApi(
      baseUrl = ApiGlue.normalizeBaseURL(baseUrl),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens, ApiGlue.normalizeBaseURL(baseUrl)),
  )
}

// rules 域两 client（report-names / 参数字典）：基址走 rulesBaseUrl(isProdBuild)——rules 域直连改造后
// 这两面不在整站后端（ReportPdfPreviewWire 同姿势）；bearer 刷新域一律传会话基址（print 同款不变式）。
/** rules 域 report-names client。 */
private fun formReportNamesApi(
    store: SessionStore,
    tokens: TokenHolder,
    isProdBuild: Boolean,
): ReportNamesApi {
  val sessionBaseUrl =
      ApiGlue.normalizeBaseURL(store.baseUrl ?: throw AuthError.ClientNotConfigured())
  return ReportNamesApi(
      baseUrl = rulesBaseUrl(isProdBuild),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens, sessionBaseUrl),
  )
}

/** rules 域参数字典 client。 */
private fun formDictionaryApi(
    store: SessionStore,
    tokens: TokenHolder,
    isProdBuild: Boolean,
): InspectionDictionaryApi {
  val sessionBaseUrl =
      ApiGlue.normalizeBaseURL(store.baseUrl ?: throw AuthError.ClientNotConfigured())
  return InspectionDictionaryApi(
      baseUrl = rulesBaseUrl(isProdBuild),
      httpClientEngine = ApiGlue.httpClientEngine(),
      httpClientConfig = ApiGlue.bearerClientConfig(tokens, sessionBaseUrl),
  )
}

/** 详情（swift ReceiptDetailView 同构）：字段段 + 流程历史（at 倒序）+ 编辑/删除。 */
// @entry M03.F09.I01 — 接样单详情页（接样信息全字段）
@Composable
internal fun ReceiptDetailScreen(
    id: String,
    onBack: () -> Unit,
    onEdit: (SampleReceipt) -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  val scope = rememberCoroutineScope()
  val vm = remember { ReceiptDetailViewModel(fetch = receiptsDetailSeam(store, tokens)) }
  val delVm = remember { ReceiptDeleteViewModel(deleteSeam = receiptsDeleteSeam(store, tokens)) }
  val receipt by vm.receipt.collectAsState()
  val history by vm.history.collectAsState()
  val error by vm.error.collectAsState()
  val delBusy by delVm.isDeleting.collectAsState()
  val delError by delVm.error.collectAsState()
  var showPreview by remember { mutableStateOf(false) }

  LaunchedEffect(id) { vm.load(id) }

  // REQ-2026-007 I03：数据面报告预览（swift sheet 同位，全屏路由家族形态）。
  if (showPreview) {
    ReportPreviewScreen(
        receiptId = id,
        categoryCode = receipt?.categoryCode.orEmpty(),
        onClose = { showPreview = false },
        store = store,
        tokens = tokens,
    )
    return
  }

  Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onBack, enabled = !delBusy) { Text(text = "返回") }
      Text(text = "接样单详情", style = MaterialTheme.typography.headlineMedium)
    }
    Spacer(modifier = Modifier.height(8.dp))
    error?.let {
      Text(text = it, color = MaterialTheme.colorScheme.error)
      Spacer(modifier = Modifier.height(8.dp))
    }
    receipt?.let { r -> ReceiptDetailFields(r) }
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { showPreview = true }, enabled = receipt != null) { Text(text = "报告预览") }
    Spacer(modifier = Modifier.height(8.dp))
    Text(text = "流程历史", style = MaterialTheme.typography.titleMedium)
    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
      items(history, key = { "${it.at}-${it.operator}" }) { h -> HistoryRow(h) }
    }
    delError?.let {
      Text(text = it, color = MaterialTheme.colorScheme.error)
      Spacer(modifier = Modifier.height(8.dp))
    }
    DetailActionsRow(
        canEdit = receipt != null && !delBusy,
        deleting = delBusy,
        onEdit = { onEdit(receipt!!) },
        onDelete = {
          scope.launch {
            delVm.delete(id)
            if (delVm.error.value == null) {
              onBack()
            }
          }
        },
    )
  }
}

/** 详情底部动作行：编辑 + 删除（删除中禁点防连击）。 */
@Composable
private fun DetailActionsRow(
    canEdit: Boolean,
    deleting: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(onClick = onEdit, enabled = canEdit) { Text(text = "编辑") }
    Button(onClick = onDelete, enabled = !deleting) { Text(text = if (deleting) "删除中…" else "删除") }
  }
}

/** 字段段（swift ReceiptDetailView 接样信息全字段同构，REQ-2026-007 I01：缺席字段显示 —）。 */
@Composable
private fun ReceiptDetailFields(r: SampleReceipt) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(text = "接样信息", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    DetailRow("委托编号", r.commissionCode)
    DetailRow("委托日期", r.commissionDate)
    DetailRow("工程名称", r.projectName)
    DetailRow("委托单位", r.clientUnit)
    DetailRow("建设单位", r.buildingUnit)
    DetailRow("监理单位", r.supervisorUnit)
    DetailRow("施工单位", r.constructionUnit)
    DetailRow("见证单位", r.witnessUnit)
    DetailRow("见证人", r.witness)
    DetailRow("送检人", r.inspector)
    DetailRow("取样地点", r.samplingLocation)
    DetailRow("报告类别", r.categoryCode)
    DetailRow("样品来源", r.sampleSource)
    DetailRow("检测性质", r.testCategory)
    DetailRow("合同 ID", r.contractId)
    DetailRow("当前环节", flowStageLabel(status = r.flowStatus))
    DetailRow("检测结果", resultLabel(r.result))
    DetailRow("检测负责人", r.assigneeName)
    DetailRow("计划检测日期", r.plannedTestDate)
    DetailRow("报告编号", r.reportCode)
    DetailRow("报告日期", r.reportDate)
  }
}

/** 检测结果标签（swift ReceiptResult.label 同构；缺席不兜业务值显示 —）。 */
private fun resultLabel(result: ReceiptResult?): String =
    when (result) {
      ReceiptResult.pass -> "合格"
      ReceiptResult.fail -> "不合格"
      ReceiptResult.`_`,
      null -> "—"
    }

/** 详情行（左标题右值，可空值缺席显示 —，REQ-2026-007 AC-2）。 */
@Composable
private fun DetailRow(title: String, value: String?) {
  Row(modifier = Modifier.fillMaxWidth()) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
    )
    Text(text = value ?: "—", style = MaterialTheme.typography.bodySmall)
  }
}

@Composable
private fun HistoryRow(h: FlowHistoryEntry) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(text = "${h.at} · ${h.operator}", style = MaterialTheme.typography.bodySmall)
    Text(
        text = "${h.from.value} → ${h.to.value}" + (h.reason?.let { "（$it）" } ?: ""),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
