// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.Executors

/**
 * 汽水加密流解密后需要落盘给 ExoPlayer 播放；Media3 的取源链路使用 OkHttpDataSource，
 * 不支持 file://，因此起一个仅监听 127.0.0.1 的极简 HTTP 文件服务（支持 Range/206），
 * 通过进程内随机 token 校验访问，只提供 soda_decrypted 目录下的音频文件。
 */
internal object SodaLocalAudioServer {
    private const val TAG = "AuraSodaLocal"
    private val NAME_REGEX = Regex("soda_[0-9]{8,24}_[a-z0-9]+\\.(m4a|flac)")

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var rootDirectory: File? = null
    private val token: String = UUID.randomUUID().toString().replace("-", "")
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "soda-local-audio").apply { isDaemon = true }
    }

    @Synchronized
    fun urlFor(rootDir: File, file: File): String? {
        return runCatching {
            val canonicalRoot = rootDir.canonicalFile
            val canonicalFile = file.canonicalFile
            if (rootDirectory == null) rootDirectory = canonicalRoot
            val root = rootDirectory ?: return null
            if (!canonicalFile.exists() || canonicalFile.length() <= 0L) return null
            if (!canonicalFile.path.startsWith(root.path + File.separator)) return null
            if (!NAME_REGEX.matches(canonicalFile.name)) return null
            val port = ensureStarted() ?: return null
            val encoded = URLEncoder.encode(canonicalFile.name, "UTF-8").replace("+", "%20")
            "http://127.0.0.1:$port/soda/$encoded?k=$token"
        }.getOrNull()
    }

    @Synchronized
    private fun ensureStarted(): Int? {
        serverSocket?.takeIf { !it.isClosed }?.let { return it.localPort }
        return runCatching {
            val socket = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            val acceptThread = Thread({ acceptLoop(socket) }, "soda-local-accept").apply { isDaemon = true }
            acceptThread.start()
            socket.localPort
        }.onFailure { Log.w(TAG, "start local audio server failed", it) }.getOrNull()
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (e: Exception) {
                break
            }
            executor.execute { serve(client) }
        }
    }

    private fun serve(client: Socket) {
        try {
            client.soTimeout = 5_000
            val input = BufferedInputStream(client.getInputStream())
            val reader = BufferedReader(InputStreamReader(input, StandardCharsets.US_ASCII))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                writeSimple(client, 400, "Bad Request")
                return
            }
            val method = parts[0]
            val target = parts[1]
            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) rangeHeader = line.substringAfter(":").trim()
            }
            if (method != "GET" && method != "HEAD") {
                writeSimple(client, 405, "Method Not Allowed")
                return
            }
            val rawPath = target.substringBefore('?')
            val rawQuery = target.substringAfter('?', "")
            val queryToken = rawQuery.split("&").mapNotNull {
                val idx = it.indexOf('=')
                if (idx > 0 && it.substring(0, idx) == "k") URLDecoder.decode(it.substring(idx + 1), "UTF-8") else null
            }.firstOrNull()
            if (queryToken != token) {
                writeSimple(client, 403, "Forbidden")
                return
            }
            val encodedName = rawPath.removePrefix("/soda/")
            if (rawPath == encodedName) {
                writeSimple(client, 404, "Not Found")
                return
            }
            val name = URLDecoder.decode(encodedName, "UTF-8")
            val root = rootDirectory ?: return
            if (!NAME_REGEX.matches(name)) {
                writeSimple(client, 404, "Not Found")
                return
            }
            val file = File(root, name)
            if (!file.exists() || !file.isFile || !file.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
                writeSimple(client, 404, "Not Found")
                return
            }
            val total = file.length()
            if (total <= 0L) {
                writeSimple(client, 404, "Not Found")
                return
            }
            var start = 0L
            var end = total - 1L
            var partial = false
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val spec = rangeHeader.removePrefix("bytes=").substringBefore(',')
                val dash = spec.indexOf('-')
                if (dash < 0) {
                    writeRangeNotSatisfiable(client, total)
                    return
                }
                val startPart = spec.substring(0, dash).trim()
                val endPart = spec.substring(dash + 1).trim()
                if (startPart.isEmpty()) {
                    // suffix range: bytes=-N
                    val suffix = endPart.toLongOrNull() ?: 0L
                    if (suffix <= 0L) {
                        writeRangeNotSatisfiable(client, total)
                        return
                    }
                    start = (total - suffix).coerceAtLeast(0L)
                } else {
                    start = startPart.toLongOrNull() ?: -1L
                }
                if (endPart.isNotEmpty()) {
                    end = endPart.toLongOrNull() ?: -1L
                }
                if (start < 0L || start >= total) {
                    writeRangeNotSatisfiable(client, total)
                    return
                }
                if (end < start) end = total - 1L
                end = end.coerceAtMost(total - 1L)
                partial = true
            }
            val length = end - start + 1L
            val mime = if (name.endsWith(".flac", ignoreCase = true)) "audio/flac" else "audio/mp4"
            val output = client.getOutputStream()
            val status = if (partial) "206 Partial Content" else "200 OK"
            val headers = buildString {
                append("HTTP/1.1 $status\r\n")
                append("Content-Type: $mime\r\n")
                append("Content-Length: $length\r\n")
                append("Accept-Ranges: bytes\r\n")
                if (partial) append("Content-Range: bytes $start-$end/$total\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }
            output.write(headers.toByteArray(StandardCharsets.US_ASCII))
            output.flush()
            if (method == "HEAD") return
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(64 * 1024)
                var remaining = length
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read
                }
                output.flush()
            }
        } catch (e: Exception) {
            // ExoPlayer 切歌/跳转时会主动断开旧连接，属于正常现象。
            Log.d(TAG, "serve ended: ${e.message}")
        } finally {
            runCatching { client.close() }
        }
    }

    private fun writeRangeNotSatisfiable(client: Socket, total: Long) {
        val output = client.getOutputStream()
        val text = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(text.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
    }

    private fun writeSimple(client: Socket, code: Int, reason: String) {
        val output = client.getOutputStream()
        val text = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(text.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
    }
}
