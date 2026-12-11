package io.xr.harness.core

import io.xr.harness.Fn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** dateOnly 纯函数测试（队列批量动作批 T1，M03.F01.I01）：ISO/空格两种时间戳取日期段，异常输入安全回退。 */
class DateFormatTest {

  @Test
  @Fn(["M03.F01.I01"])
  fun `space separated timestamp keeps date part`() {
    assertEquals("2026-01-01", dateOnly("2026-01-01 08:00:00+08"))
  }

  @Test
  @Fn(["M03.F01.I01"])
  fun `bare date passes through`() {
    assertEquals("2026-01-01", dateOnly("2026-01-01"))
  }

  @Test
  @Fn(["M03.F01.I01"])
  fun `empty string maps to empty`() {
    assertEquals("", dateOnly(""))
  }

  @Test
  @Fn(["M03.F01.I01"])
  fun `null maps to empty`() {
    assertEquals("", dateOnly(null))
  }

  @Test
  @Fn(["M03.F01.I01"])
  fun `iso T separated timestamp keeps date part`() {
    assertEquals("2026-01-01", dateOnly("2026-01-01T08:00:00Z"))
  }
}
