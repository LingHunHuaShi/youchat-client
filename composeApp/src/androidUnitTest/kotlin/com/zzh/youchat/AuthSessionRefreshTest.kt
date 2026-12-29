package com.zzh.youchat

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.zzh.youchat.data.model.AuthSessionDto
import com.zzh.youchat.network.ApiResult
import com.zzh.youchat.network.YouChatApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AuthSessionRefreshTest {

    private fun startServer(handler: (HttpExchange) -> Unit): Pair<HttpServer, String> {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { ex ->
            try {
                handler(ex)
            } catch (t: Throwable) {
                sendJson(ex, 500, """{"code":500,"msg":"${t.message}","data":null}""")
            }
        }
        server.start()
        return server to "http://127.0.0.1:${server.address.port}"
    }

    private fun sendJson(ex: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json")
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun sendBytes(ex: HttpExchange, status: Int, bytes: ByteArray) {
        ex.responseHeaders.add("Content-Type", "application/octet-stream")
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun unusedPort(): Int {
        ServerSocket(0).use { return it.localPort }
    }

    @Test
    fun concurrent401StormRefreshesExactlyOnce() = runBlocking {
        val refreshCount = AtomicInteger(0)
        val expiredCount = AtomicInteger(0)
        val (server, baseUrl) = startServer { ex ->
            when (ex.requestURI.path) {
                "/api/auth/refresh" -> {
                    val body = ex.requestBody.readBytes().decodeToString()
                    assertTrue(body.contains("\"deviceId\":\"dev-1\""), "Expected deviceId in refresh body: $body")
                    val count = refreshCount.incrementAndGet()
                    Thread.sleep(100)
                    sendJson(
                        ex,
                        200,
                        """{"code":200,"msg":"ok","data":{"uid":"u1","token":"fresh-$count","refreshToken":"rt-new-$count","expiresIn":86400,"email":"u1@test.com","nickname":"Alice"}}"""
                    )
                }
                "/api/auth/me" -> {
                    val auth = ex.requestHeaders.getFirst("Authorization")
                    if (auth == "Bearer fresh-1") {
                        sendJson(ex, 200, """{"code":200,"msg":"ok","data":{"uid":"u1","nickName":"Alice","email":"u1@test.com"}}""")
                    } else {
                        sendJson(ex, 401, """{"code":401,"msg":"expired","data":null}""")
                    }
                }
                else -> sendJson(ex, 404, """{"code":404,"msg":"not found","data":null}""")
            }
        }
        try {
            val now = 1_700_000_000_000L
            val sessionRef = AtomicReference<AuthSessionDto?>(
                AuthSessionDto(uid = "u1", token = "stale-token", refreshToken = "rt-old", expiresIn = 86_400L)
                    .withComputedExpiry(now)
            )
            val client = YouChatApiClient(
                baseUrlProvider = { baseUrl },
                sessionProvider = { sessionRef.get() },
                onSessionUpdated = { sessionRef.set(it) },
                onSessionExpired = { expiredCount.incrementAndGet() },
                deviceIdProvider = { "dev-1" },
                clock = { now }
            )
            try {
                val results = (1..10).map { async { client.getMe() } }.awaitAll()
                results.forEach { res ->
                    assertIs<ApiResult.Success<*>>(res)
                }
                assertEquals(1, refreshCount.get())
                assertEquals(0, expiredCount.get())
                assertEquals("fresh-1", sessionRef.get()?.token)
                assertEquals("rt-new-1", sessionRef.get()?.refreshToken)
            } finally {
                client.close()
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun transientRefreshFailurePreservesSessionAndRecovers() = runBlocking {
        val expiredCount = AtomicInteger(0)
        val failMode = AtomicInteger(1) // 1 = 503, 0 = succeed
        val (server, baseUrl) = startServer { ex ->
            when (ex.requestURI.path) {
                "/api/auth/refresh" -> {
                    if (failMode.get() == 1) {
                        sendJson(ex, 503, """{"code":503,"msg":"cold start","data":null}""")
                    } else {
                        sendJson(
                            ex,
                            200,
                            """{"code":200,"msg":"ok","data":{"uid":"u1","token":"recovered","refreshToken":"rt-2","expiresIn":86400}}"""
                        )
                    }
                }
                "/api/auth/me" -> {
                    if (ex.requestHeaders.getFirst("Authorization") == "Bearer recovered") {
                        sendJson(ex, 200, """{"code":200,"msg":"ok","data":{"uid":"u1","nickName":"Alice"}}""")
                    } else {
                        sendJson(ex, 401, """{"code":401,"msg":"expired","data":null}""")
                    }
                }
                else -> sendJson(ex, 404, """{"code":404,"msg":"not found","data":null}""")
            }
        }
        try {
            val now = 1_700_000_000_000L
            val sessionRef = AtomicReference<AuthSessionDto?>(
                AuthSessionDto(uid = "u1", token = "stale", refreshToken = "rt-1", expiresIn = 86_400L)
                    .withComputedExpiry(now)
            )
            val baseRef = AtomicReference(baseUrl)
            val client = YouChatApiClient(
                baseUrlProvider = { baseRef.get() },
                sessionProvider = { sessionRef.get() },
                onSessionUpdated = { sessionRef.set(it) },
                onSessionExpired = { expiredCount.incrementAndGet() },
                clock = { now }
            )
            try {
                // HTTP 503 during refresh must NOT expire session
                val res503 = client.getMe()
                assertIs<ApiResult.Failure>(res503)
                assertEquals(503, res503.code)
                assertEquals(0, expiredCount.get())
                assertNotNull(sessionRef.get())

                // Network error (unreachable port) during refresh must NOT expire session
                baseRef.set("http://127.0.0.1:${unusedPort()}")
                val resNet = client.getMe()
                assertIs<ApiResult.Failure>(resNet)
                assertEquals(0, expiredCount.get())
                assertNotNull(sessionRef.get())

                // Once server recovers, refresh succeeds transparently
                baseRef.set(baseUrl)
                failMode.set(0)
                val recovered = client.getMe()
                assertIs<ApiResult.Success<*>>(recovered)
                assertEquals(0, expiredCount.get())
                assertEquals("recovered", sessionRef.get()?.token)
            } finally {
                client.close()
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun definitive401And403FromRefreshTriggerSessionExpiredOnce() = runBlocking {
        for (statusCode in listOf(401, 403)) {
            val expiredCount = AtomicInteger(0)
            val (server, baseUrl) = startServer { ex ->
                when (ex.requestURI.path) {
                    "/api/auth/refresh" -> sendJson(ex, statusCode, """{"code":$statusCode,"msg":"revoked","data":null}""")
                    "/api/auth/me" -> sendJson(ex, 401, """{"code":401,"msg":"expired","data":null}""")
                    else -> sendJson(ex, 404, """{"code":404,"msg":"not found","data":null}""")
                }
            }
            try {
                val now = 1_700_000_000_000L
                val sessionRef = AtomicReference<AuthSessionDto?>(
                    AuthSessionDto(uid = "u1", token = "stale", refreshToken = "rt-revoked", expiresIn = 86_400L)
                        .withComputedExpiry(now)
                )
                val client = YouChatApiClient(
                    baseUrlProvider = { baseUrl },
                    sessionProvider = { sessionRef.get() },
                    onSessionUpdated = { sessionRef.set(it) },
                    onSessionExpired = {
                        expiredCount.incrementAndGet()
                        sessionRef.set(null)
                    },
                    clock = { now }
                )
                try {
                    val res = client.getMe()
                    assertIs<ApiResult.Failure>(res)
                    assertEquals(statusCode, res.code)
                    assertEquals(1, expiredCount.get())
                } finally {
                    client.close()
                }
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun proactiveRefreshRunsBeforeExpiryWithoutCausing401() = runBlocking {
        val meAuthHeaders = mutableListOf<String?>()
        val refreshCount = AtomicInteger(0)
        val (server, baseUrl) = startServer { ex ->
            when (ex.requestURI.path) {
                "/api/auth/refresh" -> {
                    refreshCount.incrementAndGet()
                    sendJson(
                        ex,
                        200,
                        """{"code":200,"msg":"ok","data":{"uid":"u1","token":"proactive-fresh","refreshToken":"rt-2","expiresIn":86400}}"""
                    )
                }
                "/api/auth/me" -> {
                    val auth = ex.requestHeaders.getFirst("Authorization")
                    meAuthHeaders.add(auth)
                    sendJson(ex, 200, """{"code":200,"msg":"ok","data":{"uid":"u1","nickName":"Alice"}}""")
                }
                else -> sendJson(ex, 404, """{"code":404,"msg":"not found","data":null}""")
            }
        }
        try {
            val issuedAt = 1_700_000_000_000L
            // 19 hours after issue on a 24h token (inside 6h lead window)
            val now = issuedAt + 19 * 3_600_000L
            val sessionRef = AtomicReference<AuthSessionDto?>(
                AuthSessionDto(uid = "u1", token = "old-valid", refreshToken = "rt-1", expiresIn = 86_400L)
                    .withComputedExpiry(issuedAt)
            )
            val client = YouChatApiClient(
                baseUrlProvider = { baseUrl },
                sessionProvider = { sessionRef.get() },
                onSessionUpdated = { sessionRef.set(it) },
                onSessionExpired = {},
                clock = { now }
            )
            try {
                val res = client.getMe()
                assertIs<ApiResult.Success<*>>(res)
                assertEquals(1, refreshCount.get())
                assertEquals(listOf<String?>("Bearer proactive-fresh"), meAuthHeaders)
            } finally {
                client.close()
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadBytesRetriesOnceAfterRefreshingOn401() = runBlocking {
        val refreshCount = AtomicInteger(0)
        val expectedBytes = byteArrayOf(1, 2, 3, 4, 5, 6)
        val (server, baseUrl) = startServer { ex ->
            when (ex.requestURI.path) {
                "/api/auth/refresh" -> {
                    refreshCount.incrementAndGet()
                    sendJson(
                        ex,
                        200,
                        """{"code":200,"msg":"ok","data":{"uid":"u1","token":"media-fresh","refreshToken":"rt-2","expiresIn":86400}}"""
                    )
                }
                "/api/media/m1" -> {
                    if (ex.requestHeaders.getFirst("Authorization") == "Bearer media-fresh") {
                        sendBytes(ex, 200, expectedBytes)
                    } else {
                        sendJson(ex, 401, """{"code":401,"msg":"expired","data":null}""")
                    }
                }
                else -> sendJson(ex, 404, """{"code":404,"msg":"not found","data":null}""")
            }
        }
        try {
            val now = 1_700_000_000_000L
            val sessionRef = AtomicReference<AuthSessionDto?>(
                AuthSessionDto(uid = "u1", token = "stale", refreshToken = "rt-1", expiresIn = 86_400L)
                    .withComputedExpiry(now)
            )
            val client = YouChatApiClient(
                baseUrlProvider = { baseUrl },
                sessionProvider = { sessionRef.get() },
                onSessionUpdated = { sessionRef.set(it) },
                onSessionExpired = {},
                clock = { now }
            )
            try {
                val res = client.downloadBytes("/api/media/m1")
                assertIs<ApiResult.Success<ByteArray>>(res)
                assertContentEquals(expectedBytes, res.data)
                assertEquals(1, refreshCount.get())
            } finally {
                client.close()
            }
        } finally {
            server.stop(0)
        }
    }
}
