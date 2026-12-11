package io.xr.harness.core

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** grid manifest 资源+解析器测试：29 份 react 仓拷贝全量可解析，101 号表头格钉死值守真源。 */
class GridManifestsTest {
  // 测试 JVM 工作目录钉 rootDir（trace.json 契约，build.gradle.kts workingDir=rootDir），路径带 app/ 前缀
  private val dir = File("app/src/main/assets/templates")

  @Test
  fun `all manifests parse`() {
    val files = dir.listFiles { f -> f.name.endsWith(".inject.json") }!!.sortedBy { it.name }
    assertTrue(files.size >= 29, "manifest 拷贝数=${files.size}，源=react src/data/templates 29 份")
    val all = GridManifestStore.loadAll { name -> File(dir, name).inputStream() }
    assertEquals(files.size, all.size)
  }

  @Test
  fun `101 manifest pins header cell`() {
    val m = GridManifestStore.parse(File(dir, "101_水泥检测报告.inject.json").readText())
    val cell = m.cells.first { it.tag == "c_ypbh" }
    assertEquals(GridManifestCell(0, 0, 4, "c_ypbh", "sample.sampleCode"), cell)
  }
}
