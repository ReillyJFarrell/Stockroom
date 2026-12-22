package com.reillyfarrell.stockroom.data.sync

import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SyncApiTest {
    private val server = MockWebServer().apply { start() }
    private val api = SyncApi(OkHttpClient(), server.url("/"))
    private val request = SyncRequest(
        cursor = 5,
        locations = listOf(PushedLocation("l", 0, name = "Pantry")),
        items = listOf(PushedItem("i", 2, true, "l", "Rice", null, 1, null, "2027-01-05")),
    )

    @After
    fun stop() = server.close()

    private fun sync(code: Int, body: String = ""): SyncResponse = runBlocking {
        server.enqueue(MockResponse(code = code, body = body))
        api.sync("token", request)
    }

    @Test
    fun `sends the changes and reads the answer`() {
        val answer = sync(
            200,
            """{"cursor":9,"locations":[{"id":"l","version":9,"deleted":false,"name":"Pantry"}],"items":[],
                "conflicts":[{"type":"item","id":"i","reason":"stale"}],"new":"ignored"}""",
        )
        assertEquals(
            SyncResponse(9, listOf(ServerLocation("l", 9, false, "Pantry")), emptyList(), listOf(Conflict("item", "i", "stale"))),
            answer,
        )

        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/v1/sync", sent.url.encodedPath)
        assertEquals("Bearer token", sent.headers["Authorization"])
        assertEquals(
            """{"cursor":5,"locations":[{"id":"l","baseVersion":0,"deleted":false,"name":"Pantry"}],""" +
                """"items":[{"id":"i","baseVersion":2,"deleted":true,"locationId":"l","name":"Rice","barcode":null,""" +
                """"quantity":1,"lowStockThreshold":null,"expiresOn":"2027-01-05"}]}""",
            sent.body?.utf8(),
        )
    }

    @Test
    fun `tells apart problems worth retrying from ones that aren't`() {
        assertThrows(SignedOutException::class.java) { sync(401) }
        assertThrows(IllegalStateException::class.java) { sync(400) }
        assertThrows(IOException::class.java) { sync(429) }
        assertThrows(IOException::class.java) { sync(503) }
        assertThrows(IOException::class.java) { sync(200, "<html>Maintenance</html>") }
    }
}
