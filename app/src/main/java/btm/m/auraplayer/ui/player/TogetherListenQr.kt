// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** 跨网一起听的邀请/应答二维码：只做本地编码与本地解码，不经过网络。 */
internal object TogetherListenQr {
    private const val MAX_DECODE_DIM = 1600
    private const val MAX_INPUT_BYTES = 24L * 1024L * 1024L

    fun create(text: String, sizePx: Int = 640, margin: Int = 1): Bitmap? {
        if (text.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
                EncodeHintType.MARGIN to margin.coerceIn(0, 8),
            )
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            val dark = 0xFF17161C.toInt()
            val light = 0xFFFFFFFF.toInt()
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) dark else light
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    /**
     * 生成用于系统分享的二维码 PNG：带标准白色留白，避免聊天软件压缩或裁边后难以识别。
     * 只写入 App 缓存目录，由 FileProvider 临时授权给接收方分享目标。
     */
    fun createShareFile(context: Context, text: String): File? {
        if (text.isBlank()) return null
        val bitmap = create(text, 1024, margin = 4) ?: return null
        val dir = File(context.cacheDir, "together-share").apply { mkdirs() }
        dir.listFiles()
            ?.filter { it.name.startsWith("share_") && it.name.endsWith(".png") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(3)
            ?.forEach { runCatching { it.delete() } }
        val file = File(dir, "share_${System.currentTimeMillis()}.png")
        return try {
            val ok = FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (ok) file else {
                runCatching { file.delete() }
                null
            }
        } catch (_: Throwable) {
            runCatching { file.delete() }
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** 将二维码 PNG 保存到系统相册，方便朋友从 App 的「相册」入口识别。 */
    fun saveShareToGallery(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        val bitmap = create(text, 1080, margin = 4) ?: return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "AliveSmusic_together_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AliveSmusic")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        var uri: Uri? = null
        try {
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            val ok = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!ok) {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return true
        } catch (_: Throwable) {
            if (uri != null) runCatching { resolver.delete(uri, null, null) }
            return false
        } finally {
            bitmap.recycle()
        }
    }

    fun decodeFile(path: String): String? {
        val file = File(path)
        if (!file.exists() || file.length() <= 0L || file.length() > MAX_INPUT_BYTES) return null
        return decodeAtSize(file, MAX_DECODE_DIM)
            ?: decodeAtSize(file, 2600)
            ?: decodeAtSize(file, 3600)
    }

    /**
     * 从系统相册返回的 Uri 识别二维码：只在本地读取图片并写到临时缓存后复用同一套降采样解码，
     * 不做上传、不申请存储权限；读取完成后立即删除临时文件。
     */
    fun decodeUri(context: Context, uri: Uri): String? {
        val bytes: ByteArray? = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                var tooLarge = false
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_INPUT_BYTES) {
                        tooLarge = true
                        break
                    }
                    out.write(buffer, 0, read)
                }
                if (tooLarge) null else out.toByteArray()
            }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) return null
        val dir = File(context.cacheDir, "together-share").apply { mkdirs() }
        val file = File(dir, "pick_${System.currentTimeMillis()}_${bytes.size}.jpg")
        return try {
            file.writeBytes(bytes)
            decodeFile(file.absolutePath)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { file.delete() }
        }
    }

    private fun decodeAtSize(file: File, maxDim: Int): String? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            try {
                val width = bitmap.width
                val height = bitmap.height
                if (width <= 0 || height <= 0) return null
                val pixels = IntArray(width * height)
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                val source = RGBLuminanceSource(width, height, pixels)
                val image = BinaryBitmap(HybridBinarizer(source))
                val reader = MultiFormatReader()
                reader.setHints(
                    mapOf(
                        DecodeHintType.TRY_HARDER to true,
                        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    ),
                )
                try {
                    reader.decodeWithState(image)?.text
                } finally {
                    reader.reset()
                }
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }
}