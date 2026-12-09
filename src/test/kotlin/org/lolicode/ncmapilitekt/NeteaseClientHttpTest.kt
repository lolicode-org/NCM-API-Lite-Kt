package org.lolicode.ncmapilitekt

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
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
}
