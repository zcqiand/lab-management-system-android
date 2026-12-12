package io.xr.harness.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 样品表单 schema 解析器测试（spec 2026-12-12「扩展属性由报告名称界面 schema 承载」）。 镜像 web parseFormSchema 字段子集（samples
 * SampleManagerModal extDefs 消费面）：root.fields 数组； field/label 非空串才收；type ∈ 8
 * FIELD_TYPES；options=字符串数组；defaultValue 仅 typeof string 收。
 */
class SampleFormSchemaTest {

  /** 入口统一走 JsonElement？（生成 ReportNameInterface.config 是 Map→JsonObject 转换后传入同形）。 */
  private fun parse(config: String?): List<SampleSchemaField> =
      parseSampleFormSchema(config?.let { Json.parseToJsonElement(it) })

  @Test
  fun `select 字段收 options 与字符串 defaultValue——number 照收且数值 defaultValue 丢弃`() {
    val fields =
        parse(
            """{"title":"t","fields":[""" +
                """{"field":"cure","label":"养护条件","type":"select",""" +
                """"options":["自然养护",5,"标准养护"],"defaultValue":"自然养护"},""" +
                """{"field":"slump","label":"坍落度","type":"number","defaultValue":180}]}""",
        )
    assertEquals(2, fields.size, "number 与 select 同为合法 type，照收")
    val select = fields[0]
    assertEquals("cure", select.field)
    assertEquals("养护条件", select.label)
    assertEquals("select", select.type)
    assertEquals(listOf("自然养护", "标准养护"), select.options, "options 只收字符串数组，保序滤非串")
    assertEquals("自然养护", select.defaultValue, "字符串 defaultValue 收（openCreate 预填真源）")
    assertEquals("number", fields[1].type)
    assertTrue(fields[1].options.isEmpty(), "非 select 字段 options 缺省空列表")
    assertNull(fields[1].defaultValue, "数值 defaultValue 丢弃（仅 typeof string 收）")
  }

  @Test
  fun `table 与 textarea 照收为字段——未知 type 滤掉`() {
    val fields =
        parse(
            """{"fields":[""" +
                """{"field":"gradation","label":"颗粒级配","type":"table","columns":2},""" +
                """{"field":"note","label":"备注","type":"textarea"},""" +
                """{"field":"row","label":"行","type":"input_series","count":3},""" +
                """{"field":"bad","label":"坏","type":"slider"}]}""",
        )
    assertEquals(
        listOf("gradation", "note", "row"),
        fields.map { it.field },
        "table/textarea/input_series 照收；未知 type slider 滤掉（web FIELD_TYPES 白名单同构）",
    )
  }

  @Test
  fun `defaultValue 布尔与对象丢弃`() {
    val fields =
        parse(
            """{"fields":[""" +
                """{"field":"a","label":"甲","type":"input","defaultValue":true},""" +
                """{"field":"b","label":"乙","type":"input","defaultValue":{"k":1}}]}""",
        )
    assertEquals(2, fields.size)
    assertNull(fields[0].defaultValue, "布尔 defaultValue 丢弃")
    assertNull(fields[1].defaultValue, "对象 defaultValue 丢弃")
  }

  @Test
  fun `field 或 label 空串与非对象元素滤掉`() {
    val fields =
        parse(
            """{"fields":[""" +
                """{"field":"","label":"空 field","type":"input"},""" +
                """{"field":"no-label","label":"","type":"input"},""" +
                """"junk",""" +
                """{"field":"ok","label":"备注","type":"input"}]}""",
        )
    assertEquals(listOf("ok"), fields.map { it.field }, "field/label 空串与非对象元素全滤")
  }

  @Test
  fun `root 非 fields 数组或 fields 空——空列表`() {
    assertTrue(parse(null).isEmpty(), "config 缺失→空列表")
    assertTrue(parse("{}").isEmpty(), "无 fields 键→空列表")
    assertTrue(parse("""{"fields":{"k":1}}""").isEmpty(), "fields 非数组→空列表")
    assertTrue(parse("""{"fields":[]}""").isEmpty(), "fields 空数组→空列表")
    assertTrue(
        parse("""{"fields":[{"field":"a","label":"甲","type":"nope"}]}""").isEmpty(),
        "字段全坏→空列表（web parseFormSchema null→extDefs [] 同构）",
    )
  }
}
