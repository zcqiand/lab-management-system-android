package io.xr.harness.core

import io.xr.harness.Fn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * rules 域基址固定映射测试（报告 PDF 预览 T7 live 首航实修）：rules 域直连改造后 report-names /
 * technical-requirements / inspection parameters 三面不在整站后端，android 照 print 基址 D6.2 同姿势固定映射。
 */
class RulesBaseUrlTest {

    @Test
    @Fn(["M03.F09.I03"])
    fun `rules dev base is emulator host loopback on 5214`() {
        assertEquals("http://10.0.2.2:5214", rulesBaseUrl(isProdBuild = false))
    }

    @Test
    @Fn(["M03.F09.I03"])
    fun `rules prod base is family domain`() {
        assertEquals("https://lab-rules.xiangru.uk", rulesBaseUrl(isProdBuild = true))
    }
}
