package com.reillyfarrell.stockroom.data

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ProductLookupTest {
    private val server = MockWebServer().apply { start() }
    private val lookup = ProductLookup(OkHttpClient(), server.url("/"))

    @After
    fun stop() = server.close()

    private fun find(code: Int, body: String): LookupResult = runBlocking {
        server.enqueue(MockResponse(code = code, body = body))
        lookup.find("3017620422003")
    }

    @Test
    fun `puts the first brand in front of the name`() {
        val result = find(200, """{"status":1,"product":{"product_name":"Oat Drink","brands":"Oatly, Other"}}""")
        assertEquals(LookupResult.Found("Oatly Oat Drink"), result)
        assertEquals("/api/v2/product/3017620422003", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `keeps the categories`() {
        val result = find(200, """{"product":{"product_name":"Nutella","categories_tags":["en:spreads"]}}""")
        assertEquals(LookupResult.Found("Nutella", listOf("en:spreads")), result)
    }

    @Test
    fun `does not repeat a brand that is already in the name`() {
        val result = find(200, """{"product":{"product_name":"Nutella","brands":"Nutella"}}""")
        assertEquals(LookupResult.Found("Nutella"), result)
    }

    @Test
    fun `an unknown or nameless product is not found`() {
        assertEquals(LookupResult.NotFound, find(404, """{"status":0}"""))
        assertEquals(LookupResult.NotFound, find(200, """{"status":0,"code":"1"}"""))
        assertEquals(LookupResult.NotFound, find(200, """{"product":{"product_name":" ","brands":"X"}}"""))
    }

    @Test
    fun `an outage is not mistaken for an unknown product`() {
        assertEquals(LookupResult.Unavailable, find(503, ""))
        assertEquals(LookupResult.Unavailable, find(200, "<html>Maintenance</html>"))
        server.close()
        assertEquals(LookupResult.Unavailable, runBlocking { lookup.find("3017620422003") })
    }
}
