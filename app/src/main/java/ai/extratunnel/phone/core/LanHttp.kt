// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/**
 * Plain-http requests to a computer on this network, and only there.
 *
 * The app's network security config turns cleartext off (res/xml/network_security.xml). A paired computer on the
 * Wi-Fi answers over http on its private address, and Android's config can't list address ranges, so those calls
 * come here instead: the host is resolved once, the address must be private (10/8, 172.16/12, 192.168/16,
 * 169.254/16, 100.64/10, loopback, or IPv6 unique-local / link-local), and the socket connects to that address.
 * Anything else is refused before a byte is sent. A computer outside this network needs an https:// address.
 */
object LanHttp {
    class Response(val status: Int, val body: String)

    class NotLocal(host: String) : IOException("$host isn't on this network. Use an https:// address for a computer that isn't on this Wi-Fi.")

    /** True for the private, link-local, carrier-grade NAT (Tailscale and the like) and loopback ranges. */
    fun isPrivate(a: InetAddress): Boolean {
        if (a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress) return true
        val b = a.address
        return when (a) {
            is Inet4Address -> (b[0].toInt() and 0xFF) == 100 && (b[1].toInt() and 0xC0) == 64
            is Inet6Address -> (b[0].toInt() and 0xFE) == 0xFC
            else -> false
        }
    }

    fun request(url: String, method: String, headers: Map<String, String>, body: ByteArray?, connectTimeoutMs: Int, readTimeoutMs: Int): Response {
        val uri = URI(url)
        require(uri.scheme.equals("http", true)) { "LanHttp is for http only" }
        val host = uri.host ?: throw IOException("No host in $url")
        val addr = InetAddress.getByName(host.trim('[', ']'))
        if (!isPrivate(addr)) throw NotLocal(host)
        val port = if (uri.port == -1) 80 else uri.port
        val path = (uri.rawPath?.ifEmpty { "/" } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
        Socket().use { sock ->
            sock.connect(InetSocketAddress(addr, port), connectTimeoutMs)
            sock.soTimeout = readTimeoutMs
            val out = sock.getOutputStream()
            out.write(requestHead(method, path, hostHeader(host, uri.port), headers, body?.size).toByteArray(Charsets.ISO_8859_1))
            if (body != null) out.write(body)
            out.flush()
            return parse(BufferedInputStream(sock.getInputStream()))
        }
    }

    private fun hostHeader(host: String, port: Int): String {
        val h = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        return if (port == -1) h else "$h:$port"
    }

    fun requestHead(method: String, path: String, host: String, headers: Map<String, String>, length: Int?): String = buildString {
        append("$method $path HTTP/1.1\r\n")
        append("Host: $host\r\n")
        append("Connection: close\r\n")
        headers.forEach { (k, v) -> append("$k: $v\r\n") }
        if (length != null) append("Content-Length: $length\r\n")
        append("\r\n")
    }

    /** Reads one response: the status line, the headers, then a Content-Length, chunked or read-to-end body. */
    fun parse(input: InputStream): Response {
        val statusLine = readLine(input) ?: throw IOException("The computer closed the connection")
        val parts = statusLine.split(' ', limit = 3)
        val status = parts.getOrNull(1)?.toIntOrNull() ?: throw IOException("Not an HTTP answer: $statusLine")
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        val bytes = when {
            headers["transfer-encoding"]?.contains("chunked", true) == true -> readChunked(input)
            headers["content-length"] != null -> readExactly(input, headers["content-length"]!!.toInt())
            else -> input.readBytes()
        }
        return Response(status, bytes.toString(Charsets.UTF_8))
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (buf.size() == 0) null else buf.toString("ISO-8859-1")
            if (b == '\n'.code) return buf.toString("ISO-8859-1").trimEnd('\r')
            buf.write(b)
            if (buf.size() > 16_384) throw IOException("Header line too long")
        }
    }

    private fun readExactly(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(out, off, n - off)
            if (r == -1) throw IOException("The answer was cut short")
            off += r
        }
        return out
    }

    private fun readChunked(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val size = (readLine(input) ?: break).substringBefore(';').trim().toIntOrNull(16) ?: throw IOException("Bad chunk size")
            if (size == 0) { while ((readLine(input) ?: "").isNotEmpty()) { /* trailers */ }; break }
            out.write(readExactly(input, size))
            readLine(input)
        }
        return out.toByteArray()
    }
}
