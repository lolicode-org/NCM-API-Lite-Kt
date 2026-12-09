package org.lolicode.ncmapilitekt

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.lolicode.ncmapilitekt.api.expandShortUrl
import org.lolicode.ncmapilitekt.model.ApiResult
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

internal class NeteaseClientHttpTest {

    @Test
    fun `maps non-JSON HTTP 429 response to Business 429 error`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = "<html>Too Many Requests</html>".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "text/html")
            exchange.sendResponseHeaders(429, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val client = NeteaseClient()

            val eapiResult = client.eApiRequest(
                url = "$baseUrl/api/v3/song/detail",
                apiPath = "/api/v3/song/detail",
                params = mapOf("id" to "123")
            )
            val eapiErr = assertIs<ApiResult.Error.Business>(eapiResult)
            assertEquals(429, eapiErr.code)

            val execAsString = client.javaClass.getDeclaredMethod(
                "executeAndSaveCookiesAsString",
                HttpRequest::class.java
            ).apply { isAccessible = true }
            val request = HttpRequest.newBuilder().uri(URI.create("$baseUrl/test")).GET().build()
            val strResult = execAsString.invoke(client, request)
            val strErr = assertIs<ApiResult.Error.Business>(strResult)
            assertEquals(429, strErr.code)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `maps HTTP 503 to Business 503 and short url expansion surfaces 429 and blocks external redirects`(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/503") { exchange ->
            val body = "<html>Service Unavailable</html>".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(503, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/short-429") { exchange ->
            exchange.sendResponseHeaders(429, -1)
            exchange.close()
        }
        server.createContext("/short-evil") { exchange ->
            exchange.responseHeaders.add("Location", "https://evil.example.com/steal")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/short-song") { exchange ->
            val ua = exchange.requestHeaders.getFirst("User-Agent")
            if (ua.isNullOrBlank()) {
                exchange.sendResponseHeaders(400, -1)
            } else {
                exchange.responseHeaders.add("Location", "https://y.music.163.com/m/song?id=12345")
                exchange.sendResponseHeaders(302, -1)
            }
            exchange.close()
        }
        server.createContext("/short-port") { exchange ->
            exchange.responseHeaders.add("Location", "https://music.163.com:8443/song?id=12345")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val client = NeteaseClient()

            val err503 = assertIs<ApiResult.Error.Business>(
                client.eApiRequest(url = "$baseUrl/503", apiPath = "/api/v3/song/detail", params = emptyMap())
            )
            assertEquals(503, err503.code)

            val short429 = assertIs<ApiResult.Error.Business>(client.expandShortUrl("$baseUrl/short-429"))
            assertEquals(429, short429.code)

            assertIs<ApiResult.Error.Transport>(client.expandShortUrl("$baseUrl/short-evil"))
            assertIs<ApiResult.Error.Transport>(client.expandShortUrl("$baseUrl/short-port"))

            val expanded = assertIs<ApiResult.Success<String>>(client.expandShortUrl("$baseUrl/short-song"))
            assertEquals("https://y.music.163.com/m/song?id=12345", expanded.data)
        } finally {
            server.stop(0)
        }
    }
}
