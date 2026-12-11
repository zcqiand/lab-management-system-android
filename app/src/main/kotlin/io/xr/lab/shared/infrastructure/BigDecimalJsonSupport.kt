@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package io.xr.lab.shared.infrastructure

import java.math.BigDecimal
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual

/**
 * wire decimal ⇄ java.math.BigDecimal（生成区支撑件，由 scripts/gen-shared.sh 后处理复制落位，
 * 禁手改——2026-12-11 techreq decimal 契约批，shared cd8938c 人批甲案）。
 *
 * 起因：shared tsp decimal 生成面（kotlin 默认 type mapping）给
 * `@Contextual val minValue: java.math.BigDecimal?`——@Contextual 要求调用方 Json 注册
 * contextual serializer，缺注册即 live 解码炸「Serializer for class 'BigDecimal' is not
 * found」（2026-12-11 模拟器实锤，截图在 _work/pdf-preview-live/）。本件 + ApiClient.kt
 * ContentNegotiation Json 的 serializersModule 注线（同脚本后处理）共同闭合。
 *
 * wire 形状：number 字面量（0.4 / 1.2 / 1e-11），序列化走 JsonUnquotedLiteral 保数字
 * 语义（不落字符串——rules 后端 ajv number 校验拒字符串）；反序列化吃 primitive 原文，
 * BigDecimal 全量精度无 float 损（int32 时代 386/1581 行小数限值解码炸的根治位）。
 */
object BigDecimalSerializer : KSerializer<BigDecimal> {
  override val descriptor: SerialDescriptor =
      PrimitiveSerialDescriptor("java.math.BigDecimal", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: BigDecimal) {
    when (encoder) {
      is JsonEncoder -> encoder.encodeJsonElement(JsonUnquotedLiteral(value.toPlainString()))
      else -> encoder.encodeString(value.toPlainString())
    }
  }

  override fun deserialize(decoder: Decoder): BigDecimal {
    val primitive = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive
    if (primitive is kotlinx.serialization.json.JsonNull) {
      throw SerializationException("BigDecimal wire 值不接受 null（空值走生成面可空位）")
    }
    return BigDecimal(primitive.content)
  }
}

/** 生成区 Json 注线单源：ApiClient.kt ContentNegotiation 的 serializersModule 引本 holder。 */
object BigDecimalJsonSupport {
  val module: SerializersModule = SerializersModule {
    contextual(BigDecimal::class, BigDecimalSerializer)
  }
}
