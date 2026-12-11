package io.xr.harness.core

/** 家族后端注册表条目（正典 react backend-config.ts BackendEntry 同构）。 */
data class KnownBackend(
    val key: String,
    val label: String,
    val devBaseUrl: String,
    val prodBaseUrl: String,
) {
  /** prod 构建走域名表，dev 走 10.0.2.2 表（正典 knownBackendsFor 纯函数同构）。 */
  fun baseUrl(isProd: Boolean): String = if (isProd) prodBaseUrl else devBaseUrl
}

/**
 * 家族全契约管理面七栈注册表（Task 7 登录态后端选择器，逐字对齐正典 react backend-config.ts KNOWN_BACKENDS，2026-12-04 人裁扩容表 +
 * 1.C-4 真默认）。 入列判据同正典：CT TARGETS 注册的全契约管理后端 + prod 域名探活通过； 不入列（挂账）：ktor（契约端点 404）、django（骨架未进
 * deploy 链）、 rules（非整站后端）、print（独立渲染器）。
 *
 * 与正典唯一差异：dev baseUrl 的 host 用 `10.0.2.2`（Android 模拟器宿主回环， react 正典为 localhost）——端口与 prod 域名逐字照抄。
 */
object KnownBackends {

  /** 真默认后端（正典 DEFAULT_BACKEND_KEY = nextjs，1.C-4）：无效/遗留 key 一律归一到它。 */
  const val DEFAULT_KEY: String = "nextjs"

  // dev 端口 SSOT = multi-repo-family.md §6 5200 段（detekt MagicNumber：端口命名常量）
  private const val PORT_NEXTJS = 5201

  private const val PORT_ASPNETCORE = 5204
  private const val PORT_SPRINGBOOT = 5205
  private const val PORT_RAILS = 5206
  private const val PORT_FASTAPI = 5207
  private const val PORT_LARAVEL = 5210
  private const val PORT_GO = 5211

  // (key, label, devPort)——key/label 正典 BACKEND_LABELS 逐字
  private val PORTS: List<Triple<String, String, Int>> =
      listOf(
          Triple("nextjs", "Next.js API", PORT_NEXTJS),
          Triple("aspnetcore", "ASP.NET Core", PORT_ASPNETCORE),
          Triple("springboot", "Spring Boot", PORT_SPRINGBOOT),
          Triple("rails", "Rails API", PORT_RAILS),
          Triple("fastapi", "FastAPI", PORT_FASTAPI),
          Triple("laravel", "Laravel", PORT_LARAVEL),
          Triple("go", "Go API", PORT_GO),
      )

  val ALL: List<KnownBackend> = PORTS.map { (key, label, port) -> backend(key, label, port) }

  /** 注册表外 key 返回 null（调用方 fail-fast，防脏值静默失效）。 */
  fun entryFor(key: String): KnownBackend? = ALL.firstOrNull { it.key == key }

  /** 选中 key 归一（正典 readOverride 过滤语义同构）：无覆盖/非法/遗留 key 一律归一真默认 nextjs。 */
  fun resolveKey(raw: String?): String = raw?.let { k -> entryFor(k)?.key } ?: DEFAULT_KEY

  fun baseUrlFor(key: String, isProd: Boolean): String = entryFor(resolveKey(key))!!.baseUrl(isProd)

  /** dev 端口 SSOT = multi-repo-family.md §6 5200 段；host = 10.0.2.2 模拟器宿主回环。 */
  private fun backend(key: String, label: String, port: Int): KnownBackend =
      KnownBackend(
          key = key,
          label = label,
          devBaseUrl = "http://10.0.2.2:$port",
          prodBaseUrl = "https://lab-$key.xiangru.uk",
      )
}

/** rules 域 5214 端口（multi-repo-family.md §6 X18 扩展槽；detekt MagicNumber 命名常量）。 */
private const val PORT_RULES = 5214

/**
 * rules 域基址（报告 PDF 预览 T7 live 首航实修）：rules 域直连改造（nextjs rules-dispatch.ts Task 3）后， report-names /
 * technical-requirements / inspection parameters 三面不在整站后端（无同名 Next.js route， 整站基址打过去=HTML catch-all
 * 200 假绿），android 照 print 基址设计 D6.2 同姿势固定映射，无 prefs 面。
 */
fun rulesBaseUrl(isProdBuild: Boolean): String =
    if (isProdBuild) "https://lab-rules.xiangru.uk" else "http://10.0.2.2:$PORT_RULES"
