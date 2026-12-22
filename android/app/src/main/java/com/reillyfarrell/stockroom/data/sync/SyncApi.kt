package com.reillyfarrell.stockroom.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.coroutines.executeAsync
import java.io.IOException

/** The API takes at most this many of each kind of row at once. */
const val MAX_ROWS_PER_SYNC = 500

@Serializable
data class SyncRequest(
    val cursor: Long,
    val locations: List<PushedLocation>,
    val items: List<PushedItem>,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PushedLocation(
    val id: String,
    val baseVersion: Long,
    @EncodeDefault val deleted: Boolean = false,
    val name: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PushedItem(
    val id: String,
    val baseVersion: Long,
    @EncodeDefault val deleted: Boolean = false,
    val locationId: String,
    val name: String,
    val barcode: String?,
    val quantity: Int,
    val lowStockThreshold: Int?,
    val expiresOn: String?,
)

@Serializable
data class SyncResponse(
    val cursor: Long,
    val locations: List<ServerLocation>,
    val items: List<ServerItem>,
    val conflicts: List<Conflict>,
)

@Serializable
data class ServerLocation(val id: String, val version: Long, val deleted: Boolean, val name: String)

@Serializable
data class ServerItem(
    val id: String,
    val version: Long,
    val deleted: Boolean,
    val locationId: String,
    val name: String,
    val barcode: String?,
    val quantity: Int,
    val lowStockThreshold: Int?,
    val expiresOn: String?,
)

@Serializable
data class Conflict(val type: String, val id: String, val reason: String)

/** The API didn't accept the access token. */
class SignedOutException : Exception("The API rejected the access token")

class SyncApi(private val client: OkHttpClient, private val baseUrl: HttpUrl) {
    /** Throws [IOException] when trying again later could help. */
    suspend fun sync(accessToken: String, request: SyncRequest): SyncResponse {
        val call = client.newCall(
            Request.Builder()
                .url(baseUrl.newBuilder().addPathSegments("v1/sync").build())
                .header("Authorization", "Bearer $accessToken")
                .post(json.encodeToString(request).toRequestBody("application/json".toMediaType()))
                .build(),
        )
        return call.executeAsync().use { response ->
            when {
                response.code == 401 -> throw SignedOutException()
                response.code in 400..499 && response.code != 429 ->
                    error("The API refused the sync with status ${response.code}")
                !response.isSuccessful -> throw IOException("The API answered with status ${response.code}")
                else -> try {
                    json.decodeFromString(withContext(Dispatchers.IO) { response.body.string() })
                } catch (e: SerializationException) {
                    throw IOException("The API's answer could not be read", e)
                }
            }
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
