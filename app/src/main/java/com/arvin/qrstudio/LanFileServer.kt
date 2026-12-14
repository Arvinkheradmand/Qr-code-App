package com.arvin.qrstudio

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLConnection
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Temporary, LAN-only file server. It never uploads the selected file to an external service.
 * Supports byte ranges so video players can seek while the QR Studio process is alive.
 */
class LanFileServer(private val file: File, private val displayName: String) {
    @Volatile private var running = false
    private var server: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val token = UUID.randomUUID().toString().replace("-", "")

    fun start(): String {
        require(file.isFile && file.canRead()) { "The selected file is not readable." }
        val address = findLanAddress()
        val socket = ServerSocket(0, 16, InetAddress.getByName("0.0.0.0"))
        server = socket
        running = true
        acceptThread = thread(name = "qr-lan-file-server", isDaemon = true) {
            while (running) {
                try {
                    val client = socket.accept()
                    thread(name = "qr-lan-client", isDaemon = true) { serve(client) }
                } catch (_: Exception) {
                    if (running) stop()
                }
            }
        }
        val safeName = URLEncoder.encode(displayName, "UTF-8").replace("+", "%20")
        return "http://$address:${socket.localPort}/$token/$safeName"
    }

    fun stop() {
        running = false
        try { server?.close() } catch (_: Exception) { }
        server = null
        try { file.delete() } catch (_: Exception) { }
    }

    private fun findLanAddress(): String {
        val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
        for (network in interfaces) {
            if (!network.isUp || network.isLoopback) continue
            for (address in Collections.list(network.inetAddresses)) {
                if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                    return address.hostAddress ?: continue
                }
            }
        }
        throw IllegalStateException("Connect this device to a Wi-Fi network before creating a local sharing link.")
    }

    private fun serve(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 10_000
                val input = BufferedInputStream(socket.getInputStream())
                val reader = input.bufferedReader(Charsets.ISO_8859_1)
                val request = reader.readLine() ?: return
                val parts = request.split(' ')
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1].substringBefore('?')
                val expectedPrefix = "/$token/"
                if ((method != "GET" && method != "HEAD") || !path.startsWith(expectedPrefix)) {
                    writeError(socket, 404, "Not Found")
                    return
                }
                val headers = linkedMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
                val length = file.length()
                val rangeHeader = headers["range"]
                val range = parseRange(rangeHeader, length)
                if (rangeHeader != null && range == null) {
                    val output = BufferedOutputStream(socket.getOutputStream())
                    output.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$length\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                    output.flush()
                    return
                }
                val start = range?.first ?: 0L
                val end = range?.last ?: (length - 1L)
                val count = if (length == 0L) 0L else end - start + 1L
                val status = if (range == null) "200 OK" else "206 Partial Content"
                val mime = URLConnection.guessContentTypeFromName(displayName) ?: "application/octet-stream"
                val output = BufferedOutputStream(socket.getOutputStream())
                val headersOut = buildString {
                    append("HTTP/1.1 $status\r\n")
                    append("Content-Type: $mime\r\n")
                    append("Content-Length: $count\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n")
                    if (range != null) append("Content-Range: bytes $start-$end/$length\r\n")
                    append("\r\n")
                }
                output.write(headersOut.toByteArray(Charsets.ISO_8859_1))
                if (method == "GET" && count > 0) {
                    FileInputStream(file).use { stream ->
                        var skipped = 0L
                        while (skipped < start) {
                            val amount = stream.skip(start - skipped)
                            if (amount <= 0) break
                            skipped += amount
                        }
                        var remaining = count
                        val buffer = ByteArray(64 * 1024)
                        while (remaining > 0) {
                            val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
                output.flush()
            } catch (_: Exception) { }
        }
    }

    private fun writeError(socket: Socket, status: Int, reason: String) {
        val bytes = "HTTP/1.1 $status $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
        socket.getOutputStream().write(bytes)
        socket.getOutputStream().flush()
    }

    companion object {
        fun parseRange(header: String?, fileLength: Long): LongRange? {
            if (header == null) return null
            if (fileLength <= 0 || !header.startsWith("bytes=")) return null
            val value = header.removePrefix("bytes=").trim()
            if (value.contains(',')) return null
            val pieces = value.split('-', limit = 2)
            if (pieces.size != 2) return null
            val start: Long
            val end: Long
            if (pieces[0].isBlank()) {
                val suffix = pieces[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
                start = (fileLength - suffix).coerceAtLeast(0)
                end = fileLength - 1
            } else {
                start = pieces[0].toLongOrNull()?.takeIf { it >= 0 } ?: return null
                end = if (pieces[1].isBlank()) fileLength - 1 else pieces[1].toLongOrNull() ?: return null
            }
            if (start >= fileLength || end < start) return null
            return start..minOf(end, fileLength - 1)
        }
    }
}
