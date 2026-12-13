# 更新日志

格式照 `v<MAJOR>.<MINOR>.<PATCH>-<YYYYMMDD>`（tag 即放行：全量回归绿后打 tag）。

尚无 tag。

## [Unreleased]

- **测试增强（2026-12-13 扫尾批 WP-C）**——① 接样单 PUT wire 键集钉面（Minor-8）：`ReceiptFormViewModelTest` 新测「edit submit 走 PUT」挂 M03.F01.I04——loadForEdit→手改→submit 必落 `PUT /api/receipts/{id}`，UpdateSampleReceiptRequest 在场键/省键集全钉（fixture 无四联系人→trim 空落 null 省键属 impl 正确形状，expectedAbsent 收纳）；只补测试零实现变更；② ext 面板时序钉（Minor-5）：`SampleManagerViewModelTest` 新测「同 code dictOptions 不重拉且换 code 立即回 loading 门」——compose 层 `remember(categoryCode)` 首帧语义不入 JVM 面，钉 VM 侧确定性时序（同 code 不翻 loading、换 code 立即回 loading 门）；③ 校验错误按键清除（T3③）侦查结论：web 正典 nextjs `ReceiptFormModal.tsx` 也无按键清错误（errors 仅 submit 落、开弹窗清）——**双侧均无，维持现状不实现**。

- **终审 deferred 清单修复（2026-12-13 扫尾批 WP-B）**——① 表单/样品 VM `onCancel()` teardown 缝（取消自有 scope 在途协程；屏层 `DisposableEffect` onDispose 一次性接线，ReceiptScreens 两处；T3/T6；红先 `onCancel 取消在途…` 两断言挂 M03.F01.I03/M03.F03.I01）；② `SampleManagerApis` 自建 engine 随 onCancel close（Minor-9；注入 engine 归调用方不收）；③ 三源字典装载串行→并行（T2①，`coroutineScope` + 显式 `Dispatchers.Default` async×3——runBlocking 单线程事件循环下继承上下文会退化回串行；红先在途重叠 CountDownLatch 钉）；④ 编辑并集多标准 links 串行→并行（T4③，web `Promise.all` 同构，红先同款钉）；⑤ 测试夹具 `"inspectionObjectCode":"null"` 字符串伪影清除（T5③）；⑥ 成功路径测试补 `assertTrue(done)` 钉（T6①）；⑦ detekt `LongParameterList` 文件级排除收窄为函数级定向 `@Suppress`（原排除附带覆盖同文件 ReceiptDetailScreen）。gate L0-L5 全绿。

- **新建入口按钮文案+样式裁令落地（2026-12-13 扫尾批 WP-A）**——列表头「新建接样单」→「新建」，样式与表单保存条提交钮同款 filled `Button`（`if (entry.filled) Button else TextButton`）；规格缝收口 `receiptCreateEntrySpec()`（`MainActivity.kt` 与路由缝同源收口，ReceiptListScreens 函数计数不越 detekt TooManyFunctions 阈）。红先：`ReceiptFormTargetTest` 新断言（label=「新建」/filled=true，挂 M03.F01.I03），trace_cmd 重灌 trace.json。gate L0-L5 全绿。

- **参数候选墙塌缩与 web 正典对齐（2026-12-13 用户裁令，仓 session open_question 闭环）**——
  选中标准并集收进 `ReceiptFormViewModel`：UiState 新 `selectedParamCodes` + 构造新装载缝
  `standardParamLinks: suspend (String) -> Set<String>`（屏层注入 rules 域参数字典
  `loadStandardParameterCodes`，必填参数无默认=不接缝编译红）；回填（loadForEdit 成功）与
  手选（onToggleBasis）同一触发链，落位前 basis 快照比对防旧响应覆盖新状态；换报告名称
  同步清并集（墙立即回报告关联层）；单标准装载失败按空组计不吞其余（web `.catch(() => [])`
  同构）。屏层 `rememberBasisLinkState` 的并集 LaunchedEffect 退役（BasisLinkState 减一员，
  ReceiptFormBody 甩 dictionaryClient 缝）——「塌缩只在首选时发生、重载不塌缩」（T7 live
  指纹）的根因面（并集 effect 排 receipt GET 之后且混入口请求突发、失败/取消静默吞成空集
  无重试）随之消除。web 正典语义一句话：墙塌缩面=选中标准并集（并集>报告关联>全部），
  并集装载跟随依据列表每次变化——含打开弹窗 initialValues 回填（重载/重进即塌缩）。
  红先：`ReceiptFormViewModelTest` 3 新测挂 M03.F01.I02/I03（Unresolved reference 编译红→
  实现转绿），trace_cmd 重灌 trace.json（新锚入账）。gate L0-L5 全绿。
- **撤 platformDictShimEngine 容错垫（shared 4d42191 四码表 tenantId 摘键后垫死因消失，2026-12-13）**——
  `SampleManagerViewModel.kt` 删 platformDictShimEngine/repackCatalogResponse/injectTenantId
  （engine wrapper、Content-Length 重钉、逐项补 `"tenantId":""` 全套）+五个孤儿导入，
  `sampleManagerApis` catalog 接线回裸 engine（ktor 指纹：wrapper 禁 `by inner` 委托——撤垫后
  wrapper 无存在理由整个删，不留死件）。红先：`SampleManagerViewModelTest` 旧垫钉面测试
  翻转为「缺 tenantId 无垫照样解析且透传不注入」（垫在时透传断言红——实拍注入了
  `"tenantId":""`；撤垫转绿）。gate L0-L5 全绿。
- **契约镜像同步：四码表模型 tenantId 摘键 regen（shared 8546aa6..4d42191，2026-12-13 人裁摘键令）**——
  生成区 InspectionBrand/Model/Spec/Grade 四模型 tenantId 字段及 @doc 行消失；
  容错垫撤除另批（段二）。
- **恢复接样单列表「新建接样单」入口（2026-12-13 用户令，bf0d603 退役按钮回归；spec 条款不翻转——表单新建态本就是 spec 2026-12-12 范围）**——
  `ReceiptListScreens.kt` 列表头行恢复 TextButton「新建接样单」（bf0d603 原 TextButton「新建」同位，
  标签取 web 正典新建语义全称）；`MainActivity.kt` ReceiptsScreen 路由接线：入口 target 收口成可测纯缝
  `receiptFormTargetForCreate()`（id=null→CREATE 态不触发 loadForEdit）+`receiptFormTargetForEdit(id)`
  同源（编辑入口同批换缝，行为零变化）。新建入口红先：`ReceiptFormTargetTest` 2 断言挂
  M03.F01.I03/I02（Unresolved reference 编译红→实现转绿，DictSelectItemsTest 先例同款）；
  trace_cmd 重灌 trace.json（新锚入账）。gate L0-L5 全绿。live 单步闭 T7 挂账「新建路径 live 覆盖
  缺口」：Maestro `flow-create-entry.yaml`（登录→列表→入口→表单新建态→最少必填合同 HT-2026-001/
  报告名称水泥/委托书编号→保存→create 成功同屏切编辑态→取消回列表自动刷新→新单 WT-LIVE-CE-01
  落列，截图 `screenshots-create-entry/` 4 张）；新建单 API 删（用后即清，DELETE 204 复核 total=0）。
  live 指纹在案：表单底部保存条被 IME 覆盖时 Maestro scrollUntilVisible 可见性判定过但点按落 IME
  静默丢失——inputText 后 hideKeyboard 再点即愈（与 T7「IME 已闭时 hideKeyboard 误关 sheet」互为
  反面：IME 开着才安全）。
- **四码表控件回归纯下拉（2026-12-13 用户终裁「web 正典 DictSelect 纯下拉为准」，可输自由值退役）**——
  `SampleEditorSheet.kt` DictComboField（可编辑文本+下拉建议）改 DictSelectField：readOnly 展示
  （MenuAnchorType.PrimaryNotEditable）+点选弹菜单，不可自由键入；首项「——」清值哨兵（选中写空串，
  web `<option value="">——</option>` 同语义）；**回显追加保留**——既有值不在选项集时追加显示不静默
  丢值（web `!known` 同款，历史数据不丢显），抽出纯函数 `dictSelectItems`（JVM 单测锚
  `DictSelectItemsTest` 4 断言，红先：Unresolved reference 编译红→实现转绿）。码表选项来源/过滤
  逻辑（报告名称关联过滤、links 失败退化全量、tenantId 容错垫）零改动。spec 2026-12-12
  「可输自由值兜底」条款随之翻转。gate L0-L5 全绿；Maestro live 码表单步改点选复跑
  （`_work/receipt-form-live/flow-select-regress.yaml`+截图 `screenshots-select-regress/`）。
- **接样单表单批 T7：trace/gate 全绿+live 冒烟收官+两实修（2026-12-13，SDD 批次）**——
  trace_cmd 全量挂锚（92 功能条目引用完整）、L0-L5 全绿、Maestro live 冒烟 17 步全过
  （`_work/receipt-form-live/`：flow.yaml+fixture-receipt.json+截图 01-17；登录→列表→编辑态
  四联系人预填/六单位卡/勾判定依据 GB 175-2023+检测参数 IP-0001/备注→保存→样品管理新建
  （编号自动 `WT-LIVE-T7-03-S1`、码表下拉真选项）→保存→卡片→退出重进回填确认，服务端
  judgmentBasis/testParameters/remark/sample 四面持久化核验）。**live 实修一（rules 基址缝）**：
  `SampleManagerApis` 四生成 API 捆绑缝 samples 走会话基址、catalog/report-names/
  report-name-interfaces 三面走 rules 基址（`rulesBaseUrl(isProdBuild)`）——改造前 nextjs 无
  同名 route，整站基址打过去=catch-all HTML(200) 静默空选项（rules-domain-catchall 假红指纹
  在册）。**live 实修二（rules 四码表 tenantId 容错垫）**：shared 契约钉四码表 tenantId 必填，
  rules 平台级码表无 tenant 列剥键返回——严格 kotlinx MissingFieldException 被 catalogItems
  容错吞空=四下拉全空（单测 fixture 恒带 tenantId 故未拦住，live 才现形）；
  `platformDictShimEngine` 在 engine 层对 /api/catalog/ 响应体逐行注入 `"tenantId":""` 并
  **重钉 Content-Length**（体变长沿用旧头=ktor SavedCall mismatch 抛，真链路实锤；MockEngine
  不发 Content-Length 故单测拦不住，真 CIO 探针钉面）+新增单测「缺 tenantId 响应垫补后可解析」；
  ktor engine 包装坑在案：默认接口方法 install 以被调实例绑定 Engine 阶段拦截，`by inner`
  委托会把 inner 装进管线致垫被旁路（首版实证），须显式实现接口。**契约偏差挂人批候选**：
  shared required tenantId vs rules 平台级码表响应剥键（ADR-0029 禁消费仓单方面改 shared），
  垫随裁定走。detekt ReturnCount 真修（垫补拆 repackCatalogResponse）。T6 观察项闭环：样品
  分区挂载 GET 失败不重试——live 各轮分区均正常挂载，未复现静默缺失，挂账随批关闭。
  Maestro 工具指纹在案：disabled EditText 断言 enabled:false 判 false（截图佐证）；
  IME 已闭时 hideKeyboard 走 BACK 误关 ModalBottomSheet（保存静默丢失，弃用改滚动）；
  Text 节点精确匹配子串不命中（样品卡副标题整行断言）；重载不塌缩参数候选墙（回填断言
  方向性滚动）。
- **接样单表单批 T6：样品管理分区+底部弹窗编辑器（2026-12-13，SDD 批次，跨任务触 T5 件）**——
  新增 `app/SampleManagerSection.kt`（分区：标题「样品管理 — {commissionCode}」+报告类别副行+
  「新建样品」钮+样品卡片（sampleCode 主行+名称/型号/规格/等级摘要副行，缺失「—」；空态
  「暂无样品，请新建」；删除挂卡片级 AlertDialog 确认，文案 web ConfirmModal 同文））与
  `app/SampleEditorSheet.kt`（ModalBottomSheet 编辑器：14 字段单列滚动+扩展属性段——四码表
  型号/规格/等级/牌号 ExposedDropdownMenuBox **可输自由值**（回显值不在选项集→追加显示不静默
  丢值；loading 行内门控）、进场/取（制）样日期 DatePickerDialog（UTC 取日防翻时区）、ext 由
  interfaceFields schema 驱动（select+options→下拉含「—」清值项，其余文本；defaultValue 仅新建
  预填）、编号自动预填可改、sampleCode 空白→内联红字+保存钮禁（唯一必填）、saving 禁连点）。
  T4 槽位实装：`ReceiptFormScreen` 按 `formState.receiptId` 补拉 receipt 本体（样品 VM 需
  id+commissionCode 编号前缀真源；补拉失败→分区不渲染不碰主流程；额外 GET 记录在案）。
  **跨任务触 T5（控制器裁定授权）**：`SampleManagerViewModel.save/delete` 回调 `onDone()` 加宽为
  `onResult(Boolean)`（false=网络失败/save 含 sampleCode 空白早退）——失败可视依赖，原形状对
  调用方不可辨；T5 测试调用点机械随改（无红先要求）。UI 无单测（布局面 T7 live 验收；
  VM 逻辑 T5 已钉）。detekt 真修不豁免：编辑器面按「同 package 拆文件」拆
  SampleEditorSheet.kt（文件级计数各算各）+长函数拆 SampleMetaFields/SampleEditorActions/
  rememberSampleReceipt/rememberReceiptFormViewModel。四门 compileDebugKotlin/ktfmtCheck/
  detekt/testDebugUnitTest 全绿（160 测 0 失败）。家族回放清单：无跨仓面，本仓闭环。
- **接样单表单批 T5：样品 schema 解析器+SampleManagerViewModel（2026-12-12，SDD 批次）**——
  新增 `core/SampleFormSchema.kt`（`SampleSchemaField` + `parseSampleFormSchema`：镜像 web
  `parseFormSchema` 字段子集——root.fields 数组、field/label 非空串才收、8 FIELD_TYPES 白名单、
  options=字符串数组保序滤非串、defaultValue 仅 typeof string 收；config 缺失/坏→空列表）与
  `ui/SampleManagerViewModel.kt`（`SampleManagerViewModel(store, tokens, receipt)`：samples 列表
  reload（200/receiptId 过滤，失败保旧值）、`nextSampleCode()`=`${commissionCode}-S(已有数+1)`、
  `interfaceFields()`=界面字典+links 挂载 join 解析 config fields（启动装载容错失败→空面板）、
  `dictOptions()`=四码表各 200 **按 object links 关联集过滤**（links 拉取失败→**退化全量**不过滤、
  成功空集→空选项如实呈现——2026-12-12 用户裁定仅属样品四码表；name 去重保序）、
  `save()/delete()`=body `{...form, ext, receiptId}` **原样发**（空值=显式空串 ""，样品正典可清空，
  与接样单省键语义分叉；sampleCode 空白不打端点；成功后刷新样品列表再回调）。四生成 API 捆绑缝
  `SampleManagerApis`（engine/配置共享一份，baseUrl 缺失显式抛）。T6 消费面：dictOptions.loading
  门控下拉区、echo 值不在选项集时追加显示。测试 14 项（schema 5+VM 9，MockEngine 穿真 wire；
  @Fn 锚 M03.F03.I01/I03/I04/I05）；detekt 定向豁免二条（MatchingDeclarationName/ReturnCount，
  brief 钉文件名+web 逐 return 守卫链同构）。
- **接样单表单批 T4 评审修复：依据角色链接空集→空候选（2026-12-12，SDD 批次，跨任务触 T2 件）**——
  `candidatesForRole` 退化全量 fallback 退役改纯过滤（`all.filter { it.code in linkedCodes }`），
  镜像 web 正典 `ReceiptFormModal` `filter { set.has }`；空集三路同形（未选报告名称 /
  success-but-empty / 拉取失败）→ 空候选 + 屏层提示「（该报告名称未关联标准）」。
  2026-12-12 人批裁定：「退化全量」仅属样品四码表 object links（Task 5），依据面不适用；
  `parameterCandidates` 三态优先级不动（即 web 正典）。红先证据=翻转测试 `candidatesForRole 按
  linked 集纯过滤——空集返空候选` 旧实现红、修复后绿；屏层 BasisGroup 空候选提示本就随
  过滤后候选列表空触发，零改随绿。
- **接样单表单批 T4：接样单表单屏分区滚动重写（2026-12-12，SDD 批次）**——`ReceiptFormScreen`
  编译占位退役，全字段单屏分区滚动落地（spec 2026-12-12 方案 A）：四可折叠分区（rememberSaveable
  展开态）+ 底部保存条（saving 禁连点，sources 未装载禁提交）。基本信息=合同/报告名称下拉
  （只列已提供选项，编辑态锁死）+ 六单位只读卡（缺失「—」）+ 委托书编号（placeholder 同 web）+
  委托日期（Material3 DatePickerDialog，UTC 取日防翻时区）；送检信息=样品来源/检测类别/复验方式
  三固定域下拉（RetestMode label 映射 web retestMode.ts 同构）+ 取样地点 + 见证人/送检人电话
  （KeyboardType.Phone）；依据与参数=判定/检测依据 FilterChip 组（candidatesForRole 候选，空候选
  「（该报告名称未关联标准）」）+ 检测参数 chip 组（parameterCandidates 三态优先级，
  `name（unit）` label + web 三态提示文案），role 标准/参数关联面屏层装载（web useEffect 三面
  同构，T2 纯函数为过滤引擎），sources.failed 红条「来源数据加载失败，部分选项可能缺失」+
  加载中行内 loading；编辑态追加样品管理槽位（`sampleSection: @Composable () -> Unit = {}`，
  T6 接线）。路由适配（brief 最小适配条款）：ReceiptsScreen/ReadyRouter 增传 user/isProdBuild
  （rules 域两 client 基址 formReportNamesApi/formDictionaryApi 同 ReportPdfPreviewWire 姿势，
  bearer 刷新域=会话基址）；onSaved 退役（create 成功同屏切编辑态不导航）。errors 内联红字三键
  同 web 文案（提交后显示、不随键清——web 正典同构）。detekt 定向豁免两条（TooManyFunctions/
  LongParameterList @ app/ReceiptScreens.kt，布局面小函数集+字段组件参数面，理由随行）；
  LongMethod/CyclomaticComplex 以拆 SectionContent/rememberBasisLinkState 真修不豁免。
  无单测（布局面 T7 live；逻辑面 T2/T3 已钉），四门 compileDebugKotlin/ktfmtCheck/detekt/
  testDebugUnitTest 全绿。
- **接样单表单批 T3：ReceiptFormViewModel 全字段状态机（2026-12-12，SDD 批次）**——旧 5 字段
  PATCH-diff 版整体退役重写：`ReceiptFormMode`/`ReceiptFormUiState`（17 字段全在 spec 表 +
  errors/saving/loadFailed）+ `UserIdentity`（receivedBy 真源，`displayName.ifEmpty { username }`
  空串回退链，禁 `?:`）；默认值（委托日期=今天 clock 可注入假今天/样品来源/检测类别/复验方式=固定
  首项）+ 选合同预填四联系人（contract 字段非 null 才覆写）+ 换报告名称清三列表 + 必填三键校验
  （contractId/categoryCode/commissionCode，缺→errors 不打端点）+ 省键提交（可选文本 trim 后空→null
  由 T1 explicitNulls=false 兜省键；三列表空→null；projectName/clientUnit 取 contractSummary 现值
  随单落库）+ create 2xx 同屏切 EDIT（receiptId=响应 id）+ loadForEdit GET 单全字段回填（空串委托
  日期落今天）。网络缝=生成 ReceiptsApi（ReceiptsApiSupport 同形状）+ api/scope 可注入；容错
  runCatching/fold（ReceiptFormSources 同形）。六测（ReceiptFormViewModelTest 穿生成 ReceiptsApi 真
  wire，MockEngine 捕 body 钉 JSON 可选键集在场+缺席双面，锚 M03.F01.I03/I02）。屏面：旧 form 件
  （fieldsFrom/formLabels/valueOf/withValue）删除，ReceiptFormScreen 置编译保位占位（Task 4 单屏分区
  重写替换），MainActivity ReceiptFormTarget 瘦身去 fields；detekt 定向豁免三条（TooManyFunctions/
  LongParameterList/UnusedParameter，SDD brief 钉签名+状态机单一职责族，理由随行）。
- **接样单表单批 T2：三源字典装载+候选过滤纯函数（2026-12-12，SDD 批次）**——新增
  `core/ReceiptFormSources.kt`（`loadReceiptFormSources`：report-names 200 / standards 200 /
  **parameters 1000**——>500 条分页截断坑钉死；每源独立容错 catch→空列表+failed=true，
  合并错误条+表单仍可用，`requireOk` 不适用）+ `core/ReceiptCandidates.kt`（判定/检测依据
  `candidatesForRole`；`unionParamCodes` 跨组去重并集；`parameterCandidates` 三态优先级
  选中并集>报告关联>全部）。测试 9 条（ReceiptFormSourcesTest 穿生成 ReportNamesApi /
  InspectionDictionaryApi 真 wire 钉 query `pageSize=1000` 与 500/异常容错；
  ReceiptCandidatesTest 纯函数三态），无锚（core 逻辑件，T7 锚清单不含 T2）。
- **接样单表单批 T1：生成区省键编码（2026-12-12，SDD 批次）**——`scripts/gen-shared.sh`
  后处理 #3/#4 Json 字面量统一加 `explicitNulls = false`（spec 2026-12-12 提交规则二次裁定
  「以 nextjs 为主」：接样单可选文本空→省键→后端保持旧值，与显式 `"key":null`=清空区分），
  新增条件补丁给含 `explicitNulls` 的生成文件插 `@file:OptIn(ExperimentalSerializationApi::class)`；
  regen 产物=ApiClient.kt 三行 diff，`ReceiptWireOmitNullsTest`（锚 M03.F01.I04）穿生成
  ReceiptsApi 真 wire（MockEngine）钉省键语义。注：该测试在补丁前后均绿——现行 wire 已省键
  （kotlinx Json encodeDefaults 默认 false，nullable 字段缺省值全 `= null` 不上 wire），
  本补丁为全家族统一钉面与后续表单批兜底，详见批报告红先偏差记录。
- **401 语义批 android 侧收官（2026-12-12，SDD 批次 T4）——D1 401 分流 + D2 单飞
  refresh 链（手解 Send 钩子载体，裸 401 即刷）+ D3 onUnauthorized 接线 +
  D4 矩阵，trace/gate 全绿 + live 回归通过**（commits `d09c92c`→`38626f2`，T1-T3）：
  - D1：`mapHttpError` 401 分流——登录端点 401 → `InvalidCredentials`，其余 401 →
    `SessionExpired`；文案真值=服务器 `message` 非空优先，空则各类 fallback 常量；
    非 401 分支零变化（T1 五测，ApiGlueMapHttpErrorTest，infra 纯映射面无锚）。
  - D2：bearer 手解刷新链（react http-client 正典同形）——401 缝先试 refresh、单飞锁
    并发只刷一次、成功重放一次（再 401 终止防风暴）、refresh 失败不重入、无
    refreshToken 零网络直走 SessionExpired、掉队 401 按发送时 token 快照零二次刷新
    （T2 七测，BearerRefreshChainTest，锚 M01.F05.I04/I06）。载体=ktor Send 钩子
    （评审裁定 B 案）：ktor 3.6 bearer 插件对裸 401（无 `WWW-Authenticate` 挑战头）
    永久休眠，现行后端全仓零挑战头——插件路线 prod 休眠缺口已由手解关闭；
    rules 域三 client 刷新域随会话后端（store 参数接线）。
  - D3：`ApiGlue.onUnauthorized` 回调缝 + MainActivity DisposableEffect 接线——
    refresh 确定失败 → `AuthViewModel.sessionExpired()`（清持久 token + needsLogin
    迁移，幂等，不触 logout seam）（T3 三测，AuthViewModelSessionExpiredTest，
    锚 M01.F05.I06）。
  - **D4 矩阵收官（本任务）**：spec D4 五行逐条指认在案——1→T2「业务 401 refresh
    成功——原请求新 Authorization 重放一次终 200」、2→T2「业务 401 refresh 401
    失败——onUnauthorized 触发且原请求 401 上浮零重放」、3→T2「并发双 401——refresh
    单飞只命中一次且两请求都终 200」、4→T2 同测（refreshCalls=1 断言「refresh 自身
    401 不重入」）、5→T1「401 登录端点 body 带 message——InvalidCredentials 且文案
    取服务器真值」+T2「原生登录 401——零 refresh 零 onUnauthorized 插件不接火空
    token 面」；另加钉：重放再 401 终止 / 无 refreshToken / 掉队 401 + T3 三测。
  - **trace+门禁**：`testDebugUnitTest -Dharness.trace=true` 重灌——BearerRefreshChain
    七测（6×I04+1×I06）+ AuthViewModelSessionExpired 三测（I06）锚映射入 trace.json
    （只经 trace_cmd 产出）；`gate.py` exit 0 L0-L5 全绿（137 测全量，92 条目引用完整）。
  - **live 回归 PASS**（Maestro，`_work/401-semantics-live/` 01-07 截图在案）：登录
    （alice，Next.js API 5201）→工作台→接样列表→报告审核（勾 1 单批量通过，已选
    0 单收口）→报告批准（勾 1 单批量批准，已选 0 单收口）→返回工作台。主流程
    run1 用户名首字符重复（Gboard 竞态指纹，触发 401 → 登录屏实显「用户名或密码
    无效」——D1 InvalidCredentials 服务器真值文案 live 侧意外实证）clearState 重跑
    即过；返回键 tap 竞态断流一次，续段流程（re-login）跑完，全链 exit 0。
  - **过期场景注记**：token TTL 3600 不可 live 等待——过期/续期/会话失效语义以
    单测矩阵为证（T2 七测 MockEngine 时序钉 + T3 三测），live 只证 happy path
    零回归。

- **队列批量动作批收官补记（2026-12-12）：树面 GA 翻转完成，上文 T5「树翻转
  BLOCKED」挂账销账**——REQ-2026-106（队列批量动作）/ REQ-2026-107（报告 PDF
  预览）两份需求文档落 `docs/requirements/`，验收记录含「人工验收…通过」（2026-12-12
  用户模拟器实机复核）；树提案补 REQ-2026-106 锚后走 mirror GA 免批通道 `--apply`
  生效，M03.F02.I04 / M03.F05.I04 / M03.F06.I04 开发中→已上线（令牌一写一焚拆
  两轮提案各单次写入，审计在 `.state/tree-change.applied.json`）。
- **队列批量动作批 T5 收官（2026-12-12，SDD 批次）——trace+门禁全绿，live 三队列走查
  全通过（`_work/queue-batch-live/` 01-22 截图在案）；树面翻转 BLOCKED 挂账（见下）**：
  - 批内容（T1-T4，commits `e1b0aba`→`3a2de27`）：三队列行信息扩充（工程/委托单位/
    送样人 meta 行 + `dateOnly` yyyy-MM-dd）、`ReceiptsActSection` 参数化+`BatchAction`
    （接样「提交所选」改名「提交」/分配 提交+退回带理由）、审核/批准队列批量 bar
    「通过」「批准」「退回」+行 Checkbox（行内通过/退回退役，预览/撤回保留）、三队列
    三态过滤（分配=全部/未分配/已分配、审核=全部/未审核/已审核、批准=全部/未批准/
    已批准，queryValue not_yet/submitted 不变）。
  - **trace+门禁**：`testDebugUnitTest -Dharness.trace=true` 重灌——M03.F02.I04 /
    M03.F05.I04 / M03.F06.I04 各 3 锚入 trace；`gate.py` exit 0 L0-L5 全绿
    （92 条目引用完整，软告警面含三过滤 ID「开发中但无需求文档引用」属翻转挂账预期）。
  - **live 验证 PASS**（Maestro `queue-batch-live.yaml`，D8 链路探活→全量）：登录→
    接样列表（meta 行/日期/「提交所选」零命中/未提交·已提交过滤）→任务分配（过滤三态、
    关键字钉单勾选、批量提交 F0050 分配中→录入中、批量退回 F0128 理由 dialog
    「确认退回/动作：退回/单数：1/退回理由」一次弹出）→报告审核（已选 2 单批量通过
    F0103/F0102 审核中→批准中、退回 dialog）→报告批准（批准、退回 dialog）→返回工作台。
  - **树面翻转 BLOCKED（本批唯一挂账）**：M03.F02.I04/F05.I04/F06.I04 开发中→已上线
    走 mirror GA 免批通道前提不满足——仓内 `docs/requirements/` 无 REQ 文档记录
    「人工验收…通过」（ADR-0042：人的「通过」才是 GA 决策点，本批 push 前截图复核
    尚未发生，不伪造验收记录）。提案已备 `.state/tree-change.json`（mirror 通道
    `--report` 实证报错在案），待用户截图点头后补 REQ 验收记录再 `--apply`。
  - live 观察（非缺陷，知晓即可）：分配三态过滤语义=按检测任务分配行存在性分流
    （F0155 已推进录入中但无分配行，仍在「未分配」视图置灰呈现）；与 web 正典同参数
    （not_yet/submitted）。
  - Maestro 指纹（复跑须知）：本版 Maestro CJK 仅整节点文本匹配（子串断言/regex
    选择器均失败，「全部 ✓」类带缀节点改坐标点）；行 checkbox 坐标=（12%,38%）/
    （12%,47%），bar 钮=（64%,30%）/（84%,30%）（1080x2400 三探针实测）。

- manifest 来源注记（终审补记）：app/src/main/assets/templates/ 29 份 .inject.json 单源=lab-management-system-react 仓 `src/data/templates/`，拷贝时点=本批 T1（拷贝对齐时点 react HEAD=ae14e96，2026-12-11，byte-exact 校验）；react 侧 manifest 变更须同批重拷+同步 GridManifests.kt basename 注册表（CHANGELOG 同步清单已覆盖）
- **报告 PDF 预览批 T7 收官（2026-12-11，SDD 批次）——trace+门禁全绿，live 验证
  全通过（`_work/pdf-preview-live/` 01-05 截图在案）**：
  - **T7 live 首航实修两缺陷+生成链一缺陷**（commit `ce3474f`+`5eb0438`，TDD 红先修）：
    - **rules 域直连**：report-names/参数字典/技术要求三面已迁 lab-rules:5214
      （rulesBaseUrl dev=`http://10.0.2.2:5214` / prod=`https://lab-rules.xiangru.uk`，
      KnownBackends 命名常量+RulesBaseUrlTest 两锚）。ReportPdfPreviewWire 三缝基址
      分流，修 GET /api/report-names/links/parameter 落 nextjs catch-all HTML(200)
      假绿（家族「消费仓缺 rules-dispatch」指纹 android 版首航命中）。
    - **生成区 regen 对齐 shared HEAD**：InspectionReportName.extFields 退役
      （2026-12-01 裁定）→ app 面 ReportNameRow 恒空投影 + `core/ExtFieldDef.kt`
      本地件（react ExtFieldDefLike 先例，枚举 UPPER+@SerialName 保 wire 值）；
      Sample/TestRecord.ext 转必填；curingCondition/age 字段退役分支移除；
      InspectionParameter rawName/canonicalName/aliases 陈旧缺件补齐。
    - **gen-shared.sh 后处理补丁 3 补 Json import**：注入
      `json(Json { ignoreUnknownKeys = true })`（2026-12-11 lab 仓 live 实证：receipts
      列表条目多返 `"ext":{}` 未知键严格解码即炸）同批补
      `kotlinx.serialization.json.Json` import——原为一次性手改断链，regen 即编译红。
  - **trace+门禁**：`testDebugUnitTest -Dharness.trace=true` 重灌（M03.F09.I03 28 锚，
    含 RulesBaseUrlTest 新 2 锚）；`gate.py` exit 0 L0-L5 全绿
    （L4.codegen.idempotent 含 2026-12-11 regen 幂等绿）。
  - **live 验证首航挡在契约缺陷（已随 shared cd8938c 人批甲案同批根治）**：seed 缝拉
    `/api/technical-requirements`（rules 5214，1581 行其中 386 行限值为小数如 0.4/1.2/4.3）
    解码即炸——shared 契约 `technical-requirement.tsp` minValue/maxValue 声明 `int32`
    （45/77/100 行），生成 kotlin `Int?` 严解码撞小数即红（截图在案：预览失败
    「Unexpected symbol '.' in numeric literal at path $[4].minValue」）。**同缺陷家族
    潜伏**：swift `Int?` / flutter `int?` 同型必炸，react/RN TS `number` 天然无感。DB 侧
    numeric(24,12)（migration 0015，见 suite 记忆 techreq-numeric-precision-e11-zeroing）
    ——契约 int32 与存储/数据早已分叉。**处置=用户裁定甲案（改 shared 同批全量收口）**：
    shared `cd8938c` int32→decimal 三处，消费仓 android/flutter/swift/react/react-native/
    nextjs/vue 七仓同批 regen 对齐（ADR-0029 正门流程）。
  - **BigDecimal contextual 序列化器注线（`3a53817`，decimal 批 live 二轮实修）**：
    shared decimal 批后生成面 TechReq minValue/maxValue 落
    `@Contextual java.math.BigDecimal?`，生成区 ContentNegotiation Json 未注册
    contextual serializer，live 解码即炸「Serializer for class 'BigDecimal' is not found」
    （模拟器 step-020 实锤截图在案）。根修走 gen-shared.sh 后处理 #4（ContentNegotiation
    补丁同姿势）：serializer 单源=`scripts/gen-shared-support/BigDecimalJsonSupport.kt`
    （checked-in 模板 regen 机械复制，number 字面量 wire `JsonUnquotedLiteral` 保数字
    语义，反序列化全量精度无 float 损），ApiClient.kt Json 注
    `serializersModule = BigDecimalJsonSupport.module`。
  - **statusBarsPadding 全局根垫（`<本条 commit>`，T7 live 三轮实修）**：targetSdk 35+
    强制 edge-to-edge 且全 app 无 inset 处理——各屏顶行画进状态栏带，左上钮（预览
    overlay「关闭」/队列屏「返回」）触点中心落 status bar 窗口即被吞（模拟器
    inset=128px 实锤：手动 adb tap 同样无效而列表滚动正常，Maestro step-024 假红）。
    MainActivity 根上 `Box(Modifier.fillMaxSize().statusBarsPadding())` 一处收口，
    全屏内容统一下移出状态栏带。
  - **live 验证 PASS（Maestro preview-live.yaml 全步绿）**：登录→审核队列→预览页图
    渲染（混凝土抗压强度检测报告，rules seed+print 5215 全链）→关闭→批准队列→预览
    页图渲染（土工压实度检测报告）→关闭；「预览失败」零命中；五张截图
    `01-logged-in`/`02-review-queue`/`03-review-pdf-preview`/`04-approval-queue`/
    `05-approval-pdf-preview` 在 `_work/pdf-preview-live/`。收官门禁重跑 exit 0
    L0-L5 全绿（trace 28 锚 M03.F09.I03 不变）。
  - **模拟器/环境清理注记**：emulator-5554（xrtest 冷启动）与既有 5201/5101/5214/5215
    dev 服务留置；anr-watcher 守护完成自退。
  - **兄弟仓同步清单（decimal 契约批已随人批甲案同批落实）**：shared `cd8938c` +
    flutter/swift/react/react-native/nextjs/vue 六仓 regen 对齐同批 commit（swift 门禁
    Mac 侧 `swift test` 复核挂账照旧）；仍挂账：`SampleExtWire.store.baseUrl` 仍指
    nextjs（F09 接样 ext 面域直连挂账，live 死路径错误被吸收不出门）。
- **报告 PDF 预览链 T6（2026-12-11，SDD 批次）**：
  - `ui/PdfPages.kt`（新文件）：`renderPdfPages(context, bytes)`——bytes 写 cacheDir
    临时文件 → `ParcelFileDescriptor.open` → `PdfRenderer` 逐页 `openPage` 渲
    ARGB_8888 bitmap（页宽×2 倍密度，设计 D5 首版无缩放手势钉 2 倍）→ 页图列表，
    finally 关闭 renderer/fd 并删临时文件。PdfRenderer 仅运行时可用（JVM 单测不可跑），
    纯 display 面按会话先例豁免红。
  - `ReportPdfPreviewScreen.kt`（新文件）：全屏 overlay（ReceiptDetailScreen
    showPreview 先例形状）——顶行「关闭」Button +「报告预览」标题；VM state 分支
    Loading→「生成预览中…」、Error→红字「预览失败：message」（message 原样上浮）、
    Ready→页图 LazyColumn 纵向滚动（IO 线程渲染，失败红字呈错不崩）。ext 补录门照
    ReportPreviewScreen 家族形状：装载后按首样品判 needsForm，缺则先补录后渲染
    （SampleExtFormScreen 复用），onSaved 重跑 load（补录值进合成样品名）。
    VM 八缝装配处（T5 缝组+T4 printApi+GridManifestStore.loadAll assets 开流）。
  - `ReportScreens.kt`：ReportPhaseQueueScreen 增 `previewTarget` 态 + `isProdBuild`
    形参——非空即渲染 ReportPdfPreviewScreen 并 `return`（早退路由）；ReportPhaseRow
    增首位「预览」TextButton（设计 D1：审核/批准两队列同屏同形）。
  - `ReadyNav.kt`/`MainActivity.kt`：ReadyNav 增 `isProdBuild` 臂（AppRoot 以
    `selector.isProd` 即 `BuildConfig.BUILD_TYPE == "release"` 灌入，MainActivity 先例），
    ReadyRouter 传入队列屏。
  - UI 面 per brief Step 4 豁免红（无新纯逻辑）；全量回归 110 tests 0 failures；
    ktfmt/detekt/assembleDebug 全绿；detekt 豁免随批落 yml（预览屏六参 brief 钉签名
    + ReadyNav 载体对象八字段 LongParameterList、队列屏 overlay 早退路由段
    LongMethod，均 dated 2026-12-11）。
- **报告 PDF 预览链 T5（2026-12-11，SDD 批次）**：
  - `ui/ReportPdfPreviewViewModel.kt`：报告 PDF 预览编排 VM（三态
    `PdfState.Loading/Error/Ready` + `state` StateFlow + `samples` StateFlow 供 T6 ext
    补录门）。load 编排顺序钉死：并发四缝（receipt/reportNames/links/seed）→
    `ReportTemplateSeed.init`+`ReportTemplate.init` → samplesLoad → 逐样品
    recordsLoad → `templatePathFor` 门（**isNullOrBlank**，含 T3 deferred minor 空串行
    →「当前报告类别（code）暂无报告模板」）→ grid manifest 登记门（miss→「模板未登记」）
    → `assembleReport` → `flattenForDocx` → print 三步链 → `Ready(bytes, templateCode)`；
    任何缝抛错 → `Error(e.message ?: "加载预览失败")` fail-fast 不渲染（D6.1），
    PrintError/PrintServiceUnreachable message 原样上浮，CancellationException 透传。
  - `applyComposedSampleName` 移植（react ReportPreviewModal 同名位级同构）：首样品
    sampleName 合成 `${model} ${grade} ${brand}`（ext 补录值 sampleModel/sampleGrade/
    sampleBrand 优先，空段滤除 " " 连接，三段全空原样返回）——ypmc 与 web 同源。
  - `ReportTemplate.kt` 补装：`ReportNameRow` 增 `extFields` 臂（契约 ExtFieldDef 直引），
    `ReportTemplate.extFieldsFor(categoryCode)` 同批补装（react 同名同构，REPORT_NAMES_RAW
    缓存随 init 装载；type 兜底「text」不设——生成契约 type 非空）。
  - `PrintApi.kt`：`renderReportPdfWithCode`（同 renderReportPdf 另返反查所得
    templateCode，Ready(templateCode) 消费位；`renderReportPdf` 签名与行为不变，
    薄委托）。
  - `app/ReportPdfPreviewWire.kt`（新文件，brief Files 未列的偏差——Produces 注释钉的
    「生成缝」落 app 层家族 seam 形状）：`reportPdfReceiptSeam`/`reportPdfReportNamesSeam`
    （ReportNameRow 投影含 extFields）/`reportPdfLinksSeam`/`reportPdfSeedSeam`
    （InspectionDictionaryApi+TechnicalRequirementsApi → TemplateParameter/TechReq，
    限值 Int→Double、枚举取 .value）；samples/records 复用既有
    reportPreviewSamplesSeam/reportPreviewRecordsSeam；print 缝=T4 `printApi(...)`。
  - 测试 10 条全绿（`ReportPdfPreviewViewModelTest`，@Fn M03.F09.I03，fake 缝+fake
    PrintApi，Seed/Template 单例缓存 @BeforeEach 复位）：happy path 钉 templateCode
    "RNTEST"+三步链顺序+schema 键全集覆盖+flat 缺键空串、fetch failure fail-fast（print
    零调用）、暂无报告模板（null 与空串两形）、manifest miss、print 不可达/语义错误
    message 上浮、composed name ext 优先/全空原样、extFieldsFor 门。TDD 编译红→绿在案。
  - 全量回归 110 tests 0 failures；ktfmt/detekt/assembleDebug 全绿；detekt 豁免随批落
    yml（VM 八参钉签名 LongParameterList + applyComposedSampleName 早退 ReturnCount +
    Wire/VM 泛捕 seam 同位 + 测试 fail-fast 用例 RuntimeException，均 dated 2026-12-11）。
- **报告 PDF 预览链 T4（2026-12-11，SDD 批次）**：
  - `PrintApi.kt`（core，纯逻辑可 JVM 测）：print 三步链编排 `renderReportPdf`
    （react canonical `ReportPreviewModal.renderPdfViaPrintService` 位级同构）——
    ① manifest 反查 templateCode（`$basename.docx` 全 stem，miss → `PrintError("模板未登记")`，
    ADR-0019 禁前缀推导）；② schema fieldKeys；③ fields=schema 键全集覆盖（flat 缺键落空串）
    → render 成品 PDF 字节；错误面 `PrintError`（4xx message 原样上浮）/
    `PrintServiceUnreachable`（文案「打印服务不可达」逐字）；`printBaseUrl(isProdBuild)`
    固定映射（dev `http://10.0.2.2:5215` / prod `https://lab-print.xiangru.uk`，设计 D6.2，
    print 不入 KnownBackends 独立解析）。
  - `PrintWire.kt`（app，ktor 直连不进 JVM 单测）：`printApi(store, tokens, isProdBuild)`
    三端点 GET templates / GET schema / POST render（复用 `ApiGlue.httpClientEngine` +
    `bearerClientConfig`；错误映射照 react assertPrintOk：5xx 或体不可解析→不可达，
    4xx {message} 原样上浮；传输层异常归一 PrintServiceUnreachable，seam 边界同位）。
  - 测试 4 条全绿（`PrintRenderChainTest`，@Fn M03.F09.I03：链编排顺序+键覆盖投影、
    未登记 basename、语义错误 message 上浮、不可达同型穿透）；TDD 红→绿在案；
    detekt 豁免随批落位 yml（PrintWire 泛捕 seam 同位 + UnusedParameter brief 钉签名）。
- **报告 PDF 预览链 T3（2026-12-11，SDD 批次）**：
  - `ReportTemplate.kt`：reportTemplateData 移植（react canonical `reportTemplateData.ts`
    位级同构）——`assembleConcreteReport`（试件轴 15 行钉死 + padLine 表头对齐
    LINE 98/LABEL 10/FIRST 38/SECOND 40/SINGLE 88，CJK 宽字符按码点计宽）、
    `assembleReport` 参数轴（RN→param items + mockResult 回退 + strengths 解析）、
    `resolveTemplateCode` basename 全等反查（禁前缀推导，ADR-0019）、
    `flattenForDocx` grid 投影（source 十前缀解析 common./param:/sample./sample:/ext:/row:/
    record:/srecord:/static:/mock: + walkJsonPath `([^.[\]]+)|\[(\d+)\]` + 空值「—」兜底 +
    common 尾部 padLine strip）；mockValue=stableHash `%490`/10+1 toFixed(1)（"k1"→"43.6" 钉数）。
  - `ReportTemplateSeed.kt` 补装：`parameterName(code)` IP→name 反查（T2 review 挂账）+
    `jsNum`/`toFixed` 收 internal 供 T3 数值插值共用（JS number→string 单源不设第二份）。
  - 钉数测试 5 条全绿（`ReportTemplateTest`，2026-12-11 正典 dump 同数据：wtdw padLine
    29 显示宽=14 全角+1 半角、kyqd0/1/2+合并 kyqd+dbz、非 JSON 回退原样、resolveTemplateCode
    命中/落空、mock:43.6+ext:—+sample:1:sampleCode、101 真 manifest wtdw strip/ypbh/ypmc、
    参数轴 mean 42.5/dw MPa/mc 细度）。
  - 门禁收尾（本批附带，前置 T1/T2 遗留红清偿）：L1 ktfmt 对 T1/T2 已提交件
    （GridManifests/StableHash/ReportTemplateSeed/ReportTemplateSeedTest）补格式
    （注释重排级，零语义）；L2 detekt 对三份位级移植件（ReportTemplate/ReportTemplateSeed/
    StableHash）落 detekt.yml 规则级 excludes 定向豁免并逐条写理由——L1/L2/L3/L4 全绿，
    95 tests 0 failures。
- **报告 PDF 预览链 T3 修复一轮（2026-12-11，review Finding×2）**：
  - **豁免落位回归仓规约**：detekt 豁免从三份移植件头 `@file:Suppress` 改回 detekt.yml
    规则级 excludes（dated per-file + 逐规则理由注释，与既有条目同形）；每条被覆盖的
    excludes 列表随行补回 detekt 默认 test 六 glob（部分覆盖会 clobber 默认排除——初版
    误判「yml 规则级 excludes 在 Windows 不生效」实为覆盖列表缺默认 glob 所致，已纠正）。
  - **jsString 数组 JS 同形**：`record:`/`srecord:` 路径取数遇数组改按 JS
    `Array.prototype.toString` 渲染（元素 "," 连接递归、JSON null→空段，`[1,[2,null,3]]`→
    `"1,2,,3"`），对象仍 `"[object Object]"`；钉数测试 1 条补挂（M03.F09.I03）。
- **报告 PDF 预览链 T1+T2（2026-12-11，SDD 批次；T1 条目补记）**：
  - T1（2f1e8bd）：29 份 grid manifest（`*.inject.json`）自 react 仓 `src/data/templates`
    原样拷贝进 `app/src/main/assets/templates`（byte-exact），`GridManifests.kt` 解析/装载
    （`GridManifestStore.parse/loadAll`，basename 注册表镜像 canonical manifests.ts 键集）。
  - T2：`reportTemplateSeed` 移植（react canonical `reportTemplateSeed.ts` 位级同构）——
    `StableHash.kt`（`(h*31+code)>>>0` UInt 环绕，charCodeAt=UTF-16 码元同域）+
    `ReportTemplateSeed.kt`（UNIT_RULES/RANGE_RULES 正则表逐字、mockResult 三分支、
    requirementFor/requirementsByGrade/requirementByZoneAndSieve/inferUnit）；JS number→string
    插值同形助手（Kotlin toString 整数带 `.0`、科学计数域不同，按 JS 规则重排）；
    `toFixed` = BigDecimal(精确 double).setScale HALF_UP。钉数测试 3 条全绿
    （2026-12-11 正典 dump：39.8/40.1/7.85/0~10，node 复刻核验）。
- **界面精简三轮（2026-12-11 用户令）**：
  - **租户切换改弹窗**：租户条平时只显「租户 x · 成员 n」，点整条弹「切换租户」对话框选目标
    （切换项不再常驻首页；无可切换租户时整条不可点；可点区铺满整条，修首版只裹文字宽度点不中）。
  - **流程阶段中文化**：接样单列表行与详情「当前环节」显中文（接样中/分配中/录入中/审核中/
    批准中/发放中/归档中/已归档）——`flowStageLabel` 镜像 react `src/lib/flow-labels.ts` 正典字面。
  - **勾选按环节收口**：接样单列表 checkbox 仅 receiving（接样中）行可选，其余环节置灰
    禁选（enabled=false 自带 disabled 灰态；用户令二轮裁：灰 checkbox 优于灰字占位）；
    提交流转语义仍在后端裁决不变。
  - **任务分配/报告审核/报告批准一并处理（2026-12-11 用户令）**：分配队列行状态显中文
    「分配中」且 checkbox 仅 task_assignment 行可选（灰禁选同款）；审核/批准队列行状态
    显中文「审核中/批准中」（本就无 checkbox，行动作钮不动）；实机三屏截图在案
    （dbg-assign/dbg-review2/dbg-approve）。
  - UI-only：树/trace/fn 锚不动；门禁全绿。
- **界面精简二轮（2026-12-11 用户令）**：
  - 首页工作台四入口卡保留，卡内描述副行退役（样品接收登记与查询/检测任务派发与
    跟踪/审核队列处理/批准队列处理——用户令：这些文字不要）；HomeEntry 摘 subtitle 字段。
  - 接样单列表头「新建」按钮退役（列表只读面；表单屏与详情编辑入口不动，路由零变化）。
  - UI-only：树/trace/fn 锚不动；门禁全绿。
- **本机启动三连修（2026-12-11 用户本机实测反馈）**：
  - **传输黑洞（宿主级，非 app 缺陷）**：新 slirp 对 guest→`10.0.2.2` 在宿主侧字面拨号，
    宿主路由被 xray TUN 劫走（netstat 实证：xray 进程持 `SYN_SENT → 10.0.2.2:5201`，
    宿主 curl 同址 6s 黑超时）→「登录能通、后续请求全 10s 超时且服务端零到达」。
    修复：宿主回环口加别名 `netsh interface ipv4 add address "Loopback Pseudo-Interface 1"
    10.0.2.2 255.255.255.255`（持久），`10.0.2.2` 成宿主本机地址直达 dev server，
    绕开劫持；此修复惠及全部走 `10.0.2.2` 的本机联调（5201-5217 各栈）。
  - **keepAlive 4s 补丁（`89d77b5`，保留）**：node 系后端 5s 关空闲连接 vs CIO 默认 5000ms
    同界竞速，池死连接复用导致读超时；keepAlive 钉 4s 是独立正确的 infra 修复，
    ApiGlueKeepAliveTest 守。经宿主黑洞修复后 app 每请求新建 engine（无池可复用），
    两机制并存不冲突。
  - **生成 client 反序列化容差（ApiClient.kt + gen-shared.sh 后处理同批）**：后端在
    receipts 列表条目多返 `"ext":{}` 未知键，生成 ApiClient 严格 Json（`json()` 默认
    ignoreUnknownKeys=false）解码即炸（"Encountered an unknown key 'ext'"，live 截图
    在案）；swift Codable / RN TS / flutter 天然忽略未知键，android 对齐家族
    「前端不可区分」容差。修复：ApiClient 装 `json(Json { ignoreUnknownKeys = true })`，
    gen-shared.sh python 后处理同步产出同一行（未来 regen 幂等复现，不破生成物纪律）；
    ApiGlue 组合根层双装 ContentNegotiation 已验证无效（ktor 同插件先装者胜），未采用。
    `ApiGlueLenientJsonTest` 走 ApiClient 子类打真请求管道守此面。
  - **租户条角色 UUID 出用户面（用户令：id00000 这些肯定不要）**：LoginWire 不再把
    roleIds 拼进 TenantItem.detail（源上退役），TenantBar 切换行只显「切换到 <名>」。
  - 生成区手改合规注记：ApiClient.kt 一行与 gen-shared.sh 后处理同批落地，二者产物
    一致；整树 regen 因 shared 契约漂移（Calc/Print 等新增 API + ExtFieldDef 族删除，
    触碰 SampleExt 活功能面）另批处理，本批未拖入。
- **首页仪表盘化 UI 批（2026-12-11 用户令：「首页界面太简单单调，请设计一般应用的界面」）**：
  - 首页（HomeScreen=AccountScreen）重设计：顶栏（「实验室管理」标题、当前前后端只读
    徽标（KnownBackends 标签表）、右上「退出登录」TextButton）；用户资料卡（圆形头像
    （昵称/用户名首字符）、用户名/昵称、租户 chip、租户成员弱化区——切换功能原样保留）；
    工作台 2×2 入口卡网格（接样列表/任务分配/报告审核/报告批准，路由键与 onOpen
    目标不变——IA 零变化）。
  - 零新依赖：Compose BOM 2026.09 下 material-icons-core 非 material3 传递依赖，
    入口图标改字符图标（接/派/审/批 tonal 圆角方块），退出改文本钮。
  - 结构：仪表盘组件拆新文件 `HomeDashboard.kt`（AccountScreen 改收 ReadyNav 包，
    internal 化）；ReadyRouter 增 backendLabel 参数（AppRoot 从 selector.selectedKey
    解析标签）；MainActivity.kt 回归装配层。整屏 verticalScroll 防小屏溢出。
  - UI-only：不碰树/trace/fn 锚/路由语义/SessionStore/ApiGlue；POC 遗留
    （Manifest/debug/handoff.json/maestro）未动。
  - 验收反馈小改（`dc07c1c`）：资料卡主名一行化——主名=昵称优先退回用户名，
    username 小字副行仅在昵称与用户名不同时才显示（防重复行）。
  - 验收二轮收紧（`5c4022d`）：资料卡只留头像（首字符）+主名一行（acme chip、username
    小字、租户成员(0) 行全部出卡）；租户信息/切换功能不删，降级为卡下 TenantBar
    低调行（「租户 x · 成员 n」，多租户时「切换到 x」点选切换）。
- **T7 登录态后端选择器（终审 With fixes 收尾）**：
  - `9a8d7cd` feat(login)：登录态后端选择器——七栈注册表对齐 web 切换器正典 1.C-1/1.B㉒
    （配置页裸 URL 文本框退役，保存即选定，真切换清会话）。
  - `15d39eb` fix(login)：登录页切换后端后刷新会话流，使选择器展示态即时前进
    （终审复核 Important-1）。
  - 本条 commit fix(login)：Busy 期禁用后端切换器（终审 Minor-3 并发切换保护——
    AuthPhase.Busy 传 enabled 到 BackendSwitcherSection/BackendPickerSection，
    防 in-flight 登录被打断后旧 token 落新 baseUrl；select/saveConfig 语义不动）。
- **lab 首页 IA 批（ADR-0059，人裁 2026-12-10）**：
  - `adc93bc` chore(tree)：M03.F03/F07/F08 本地废弃落盘（shared 树人批镜像，规则六挑选）。
  - `a112e22` feat(home)：首页四钮收口——接样列表 / 任务分配 / 报告审核 / 报告批准
    （「报告」二级菜单退役，审核/批准直上首页；「接样单列表」更名「接样列表」）。
  - `1bebeaf` refactor(report)：F03/F07/F08 面摘除——DataEntry 四文件删除
    （DataEntryScreens/DataEntryWire/DataEntryViewModel + ViewModelTest），
    ReportPhaseTest 收窄至 F05/F06。
  - 本条 commit 随批 gate 收口：ktfmt（ReportPhaseTest 格式）+ detekt LongMethod
    （AppRoot 拆 rememberAuthViewModel 五 seam 注入组合函数，零行为变化）。
  - 同步清单（后续镜像批，台账见 suite 仓 `_work/2026-12-10-lab-home-ia-mirror-wave.md`）：
    swift（树废弃 `ec53c69`，代码摘除待批，门须 Mac）/ flutter（树废弃 `361a03b`，
    代码摘除待批，门可本机跑）/ react-native（树废弃 `680c909`，代码摘除待批，门可本机跑）/
    harmonyos（树无 M03 行、代码孤儿清理待批）/ react/vue/nextjs（首页 IA 对齐属另一批，
    基准=nextjs）/ miniprogram（零命中零挂账）。
