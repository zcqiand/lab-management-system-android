# REQ-2026-107 报告审核/批准队列报告 PDF 预览（android）

| 项 | 值 |
|---|---|
| 提出人 | 用户（会话指令，2026-12-11） |
| 提出日期 | 2026-12-11 |
| 优先级 | P1 |
| 状态 | 已验收 |
| 关联 ADR | — |

## 1. 需求描述

用户要求：报告审核 / 报告批准队列支持查看报告 PDF 预览（android 侧起步）。现状为 android/swift/flutter 只有纯数据摘要预览（旧裁定 Q1「PDF 为 Web 专属」）；web 正典 = reportTemplateData 装配 + grid manifest 投影 + print 服务（:5215）三步链出 PDF。

实施：SDD 批 `2026-12-11-android-report-pdf-preview`（规格 docs/superpowers/specs/2026-12-11-android-report-pdf-preview-design.md D1-D8，suite root），T1-T7 十四 commits（5531b2b..07ac89c 含终审修复波），将 web 正典链逐位移植 android（GridManifestStore / ReportTemplateSeed / assembleReport / renderReportPdf / PdfState 渲染 overlay）。中途人批甲案（2026-12-11）：shared technical-requirement.tsp int32→decimal + 五消费仓 regen 同批（shared cd8938c/cace96d）。

### 澄清记录

| 疑问 | 澄清结论 | 澄清人 | 日期 |
|---|---|---|---|
| techreq 数值列 live 小数 vs int32 契约 | 甲案：改 shared 契约 decimal + 消费仓 regen 同批 | 用户（人批） | 2026-12-11 |

## 2. 验收标准

| 编号 | 场景（给定） | 操作（当） | 预期（则） |
|---|---|---|---|
| AC-1 | 报告审核队列有已审核行 | 点预览入口 | PDF 页图渲染显示（print 服务 :5215 三步链） |
| AC-2 | 报告批准队列同上 | 点预览入口 | 同 AC-1 |
| AC-3 | 技术要求含小数限值（如 386.5） | 渲染页图 | 小数正确显示（decimal 契约甲案后） |
| AC-4 | print 服务不可达 | 点预览 | 错误提示，不崩溃不假白屏 |

## 3. 任务拆解

| 任务 ID | 任务描述 | 类型 | 负责人 | 预估 | 状态 |
|---|---|---|---|---|---|
| T1 | GridManifestStore | 开发 | 子代理（SDD） | — | 完成（2f1e8bd） |
| T2 | ReportTemplateSeed | 开发 | 子代理（SDD） | — | 完成（f9a39c6） |
| T3 | assembleReport 装配 | 开发 | 子代理（SDD） | — | 完成（decfb61） |
| T4 | PrintApi + renderReportPdf | 开发 | 子代理（SDD） | — | 完成（8372c35） |
| T5 | PdfState + samples | 开发 | 子代理（SDD） | — | 完成（e30c029） |
| T6 | 渲染 overlay UI | 开发 | 子代理（SDD） | — | 完成（8444a0c） |
| T7 | trace/gate/live + 甲案契约批 | 收官 | 子代理（SDD） | — | 完成（2f0ee7c） |
| 终审修复 | debug manifest 入库等四件 | 修复 | 会话 | — | 完成（07ac89c） |

## 4. 功能影响（需求与功能对齐的唯一位置）

| 功能 ID | 功能名称 | 影响类型 | 说明 | 关联任务 |
|---|---|---|---|---|
| M03.F05/F06 报告预览相关既有项 | — | 变更 | 摘要预览升级为 PDF 页图（复用既有 GA 功能点，无新登记） | T6/T7 |

## 5. 流程影响

无（审核/批准流程不变，预览为旁路只读）。

## 6. 风险与回滚

| 风险 | 影响面 | 缓解 | 回滚方式 |
|---|---|---|---|
| PdfPages 全量内存位图 OOM（20 页≈160MB） | 预览大报告 | 终审 deferred-minor 在案（挂缩放/打印后续批） | 关 overlay 释放 |
| shared 契约 decimal 变更外溢 | 全家族消费仓 | contract-test 核验零差异；regen 同批回放 | git revert shared 两 commit + 各仓 regen |

## 验收记录

- 2026-12-12：Maestro live 五截图全通过（登录→审核队列→PDF 页图→批准队列→PDF 页图，03 红证在案）；gate exit 0；trace 28 锚。
- 2026-12-12：**人工验收（模拟器实机复核，用户亲测 PDF 预览）通过**——期间暴露隔夜会话过期 401 误报「用户名或密码无效」（根因修复=杀进程重登；401 语义区分挂账待人裁），用户确认「android 已经好了」。
