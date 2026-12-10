# 更新日志

格式照 `v<MAJOR>.<MINOR>.<PATCH>-<YYYYMMDD>`（tag 即放行：全量回归绿后打 tag）。

尚无 tag。

## [Unreleased]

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
