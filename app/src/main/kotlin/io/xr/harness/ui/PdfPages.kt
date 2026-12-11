package io.xr.harness.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * PDF 页图渲染（报告 PDF 预览 T6，设计 D4/D5）：bytes 写 cacheDir 临时文件 → ParcelFileDescriptor.open → PdfRenderer
 * 逐页 openPage 渲到 ARGB_8888 bitmap（宽=页宽×2 倍密度，首版无缩放手势钉 2 倍）→ 页图列表； finally 关闭 renderer/fd 并删临时文件。
 * PdfRenderer 仅运行时可用（JVM 单测不可跑），纯 display 面按会话 先例豁免红（T7 门禁静态面 detekt/ktfmt 随行）。
 */
fun renderPdfPages(context: Context, bytes: ByteArray): List<ImageBitmap> {
  val temp = File.createTempFile("preview", ".pdf", context.cacheDir)
  try {
    temp.writeBytes(bytes)
    ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
      PdfRenderer(fd).use { renderer ->
        return (0 until renderer.pageCount).map { index ->
          renderer.openPage(index).use { page ->
            val bitmap =
                Bitmap.createBitmap(
                    page.width * RENDER_SCALE,
                    page.height * RENDER_SCALE,
                    Bitmap.Config.ARGB_8888,
                )
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap.asImageBitmap()
          }
        }
      }
    }
  } finally {
    temp.delete()
  }
}

/** 页图放大倍数（设计 D5 首版固定 2 倍密度，无缩放手势）。 */
private const val RENDER_SCALE = 2
