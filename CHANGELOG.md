# 更新日志

格式照 `v<MAJOR>.<MINOR>.<PATCH>-<YYYYMMDD>`（tag 即放行：全量回归绿后打 tag）。

尚无 tag。

## [Unreleased]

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
