@file:Suppress("MagicNumber") // JS 数值字面量（31 乘子）=canonical hash 位级移植本体——T2 2026-12-11

package io.xr.harness.core

/**
 * 稳定哈希（非随机），保证同 code 同输出（react canonical reportTemplateSeed.ts 的 hash 位级一致移植）：JS
 * `(h*31+charCodeAt)>>>0` 每步截断 uint32——Kotlin UInt 乘加天然按 2^32 环绕，Char.code 即 UTF-16 码元（与 charCodeAt
 * 同域，含代理对逐码元遍历）。
 */
internal fun stableHash(s: String): UInt {
  var h = 0u
  for (ch in s) h = h * 31u + ch.code.toUInt()
  return h
}
