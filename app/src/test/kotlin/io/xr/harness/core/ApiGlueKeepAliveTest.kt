package io.xr.harness.core

import io.ktor.client.engine.cio.CIOEngineConfig
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * HTTP 连接池 keepAlive infra 面单测（无 @fn 锚——infra 不挂功能 ID）。 根因：node 系后端（nextjs/fastapi）默认 5s 关空闲连接，CIO
 * 引擎 EndpointConfig.keepAliveTime 默认恰也是 5000ms（反编译 3.6.0 实证），同界竞速 + 模拟器 NAT 吞服务器半关信号 → 池中死连接被复用 →
 * 10s 读超时（「登录成功、后续全超时」）。 钉 4s：< 5s，池先于服务器淘汰。
 */
class ApiGlueKeepAliveTest {

  @Test
  fun `引擎 keepAlive 至多 4s 低于 node 系后端 5s 断连线`() {
    // GREEN 版：走 ApiGlue 引擎配置单源（各 Wire 的 engine 位均经此产出）
    val cfg = CIOEngineConfig().also(ApiGlue::applyCioEngineConfig)
    // EndpointConfig.keepAliveTime 在 ktor 3.6.0 是 Long 毫秒（javap 实证），非 Duration
    assertTrue(
        cfg.endpoint.keepAliveTime <= 4_000L,
        "keepAlive=${cfg.endpoint.keepAliveTime}ms，>4s 会复用 node 系后端已关的空闲连接（死连接黑超时根因）",
    )
    assertTrue(
        cfg.endpoint.keepAliveTime > 0L,
        "keepAlive=${cfg.endpoint.keepAliveTime}ms，非正值退化为不复用连接",
    )
  }
}
