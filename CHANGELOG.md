# 更新日志

格式照 `v<MAJOR>.<MINOR>.<PATCH>-<YYYYMMDD>`（tag 即放行：全量回归绿后打 tag）。

尚无 tag。

## [Unreleased]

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
