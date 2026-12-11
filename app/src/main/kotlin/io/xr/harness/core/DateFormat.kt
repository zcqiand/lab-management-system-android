package io.xr.harness.core

/** 队列行日期渲染共用纯函数（队列批量动作批 T1）：取 `T` 或首个空格前段为日期；无分隔段原样返回；null/空 → ""。 */
fun dateOnly(iso: String?): String {
  if (iso.isNullOrEmpty()) {
    return ""
  }
  val tCut = iso.indexOf('T')
  val sCut = iso.indexOf(' ')
  val cut =
      when {
        tCut >= 0 && (sCut < 0 || tCut < sCut) -> tCut
        sCut >= 0 -> sCut
        else -> -1
      }
  return if (cut >= 0) iso.substring(0, cut) else iso
}
