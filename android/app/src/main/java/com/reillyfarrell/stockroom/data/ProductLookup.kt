package com.reillyfarrell.stockroom.data

import com.reillyfarrell.stockroom.BuildConfig
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.coroutines.executeAsync

sealed interface LookupResult {
    data class Found(
        val name: String,
        /** Tags such as "en:chocolate-spreads", from broad to exact. */
        val categories: List<String> = emptyList(),
    ) : LookupResult

    data object NotFound : LookupResult

    /** No connection, or the service is down. The product may still exist. */
    data object Unavailable : LookupResult
}

/** Finds products in Open Food Facts, a free and open database. */
class ProductLookup(private val client: OkHttpClient, private val baseUrl: HttpUrl) {
    @Inject
    constructor(client: OkHttpClient) : this(client, "https://world.openfoodfacts.org/".toHttpUrl())

    suspend fun find(barcode: String): LookupResult {
        val url = baseUrl.newBuilder()
            .addPathSegments("api/v2/product")
            .addPathSegment(barcode)
            .addQueryParameter("fields", "product_name,brands,categories_tags")
            .build()
        val request = Request.Builder()
            .url(url)
            // Open Food Facts asks every app to say what it is.
            .header("User-Agent", "Stockroom-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return try {
            client.newCall(request).executeAsync().use { response ->
                when {
                    response.code == 404 -> LookupResult.NotFound
                    !response.isSuccessful -> LookupResult.Unavailable
                    else -> parse(withContext(Dispatchers.IO) { response.body.string() })
                }
            }
        } catch (_: IOException) {
            LookupResult.Unavailable
        }
    }

    private fun parse(body: String): LookupResult {
        val product = try {
            json.decodeFromString<ProductResponse>(body).product
        } catch (_: SerializationException) {
            return LookupResult.Unavailable
        }
        val name = product?.name?.trim().orEmpty()
        if (name.isEmpty()) return LookupResult.NotFound

        val brand = product?.brands?.substringBefore(',')?.trim().orEmpty()
        return LookupResult.Found(
            if (brand.isEmpty() || name.contains(brand, ignoreCase = true)) name else "$brand $name",
            product?.categories.orEmpty(),
        )
    }

    @Serializable
    private data class ProductResponse(val product: Product? = null)

    @Serializable
    private data class Product(
        @SerialName("product_name") val name: String? = null,
        val brands: String? = null,
        @SerialName("categories_tags") val categories: List<String>? = null,
    )

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
