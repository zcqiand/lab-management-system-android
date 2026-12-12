package io.xr.harness.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * mapHttpError 401 分流语义测试（无 @fn 锚——infra 纯映射面不挂功能 ID，ApiGlueLenientJsonTest 先例）。 401
 * 语义区分（2026-12-12 批 T1）：登录端点自身 401 → InvalidCredentials（凭据错）； 其余 401 →
 * SessionExpired（会话过期，死代码接通）。文案真值=服务器 message 优先， 空则类 fallback 常量（禁硬编码覆盖服务器可读文案）。非 401 分支行为零变化。
 */
class ApiGlueMapHttpErrorTest {

  @Test
  fun `401 登录端点 body 带 message——InvalidCredentials 且文案取服务器真值`() {
    val err =
        ApiGlue.mapHttpError(
            status = 401,
            // 真实 401 信封带 code（ErrorResponse 解码 code 必填，nextjs INVALID_CREDENTIALS 同形）
            bodyText = """{"code":"INVALID_CREDENTIALS","message":"用户名或密码错误"}""",
            isAuthEndpoint = true,
        )
    assertTrue(
        err is AuthError.InvalidCredentials,
        "登录 401 应为 InvalidCredentials，实得 ${err::class.simpleName}",
    )
    assertEquals("用户名或密码错误", err.message)
  }

  @Test
  fun `401 登录端点 body 空或无 message——InvalidCredentials fallback 常量`() {
    val emptyBody = ApiGlue.mapHttpError(401, "", isAuthEndpoint = true)
    assertTrue(
        emptyBody is AuthError.InvalidCredentials && emptyBody.message == "用户名或密码无效",
        "body 空 → fallback「用户名或密码无效」，实得 ${emptyBody.message}",
    )

    val blankMessage =
        ApiGlue.mapHttpError(
            401,
            """{"code":"UNAUTHORIZED","message":"  "}""",
            isAuthEndpoint = true,
        )
    assertTrue(
        blankMessage is AuthError.InvalidCredentials && blankMessage.message == "用户名或密码无效",
        "message 空白 → fallback，实得 ${blankMessage.message}",
    )
  }

  @Test
  fun `401 默认参（非登录端点）——SessionExpired 且 message 真值优先`() {
    val withMessage = ApiGlue.mapHttpError(401, """{"code":"UNAUTHORIZED","message":"token 已失效"}""")
    assertTrue(
        withMessage is AuthError.SessionExpired,
        "非登录 401 应为 SessionExpired，实得 ${withMessage::class.simpleName}",
    )
    assertEquals("token 已失效", withMessage.message)

    val noMessage = ApiGlue.mapHttpError(401, null)
    assertTrue(
        noMessage is AuthError.SessionExpired && noMessage.message == "登录已过期，请重新登录",
        "无 body → SessionExpired fallback，实得 ${noMessage.message}",
    )
  }

  @Test
  fun `429 仍为 Locked——非 401 分支零变化`() {
    val err = ApiGlue.mapHttpError(429, """{"message":"太快了"}""", isAuthEndpoint = true)
    assertTrue(err is AuthError.Locked, "429 应为 Locked，实得 ${err::class.simpleName}")
  }

  @Test
  fun `500 仍为 Server 且解 message——非 401 分支零变化`() {
    val withMessage = ApiGlue.mapHttpError(500, """{"code":"INTERNAL","message":"数据库炸了"}""")
    assertTrue(withMessage is AuthError.Server && withMessage.message == "数据库炸了")

    val fallback = ApiGlue.mapHttpError(500, null)
    assertTrue(
        fallback is AuthError.Server && fallback.message == "服务器错误（HTTP 500）",
        "解不动报状态码，实得 ${fallback.message}",
    )
  }
}
