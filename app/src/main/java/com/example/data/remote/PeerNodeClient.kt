package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class RemoteNodeSnapshot(
    val height: Int,
    val mempoolCount: Int,
    val summaryText: String,
    val rawChainJson: String?,
)

class PeerNodeClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun inspectNode(baseUrl: String): Result<RemoteNodeSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("http://") || cleanBase.startsWith("https://")) {
                "URL must start with http:// or https://"
            }

            val statusReq = Request.Builder()
                .url("$cleanBase/status")
                .get()
                .build()

            val statusBody = httpClient.newCall(statusReq).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} from $cleanBase/status")
                }
                response.body?.string().orEmpty()
            }

            val obj = json.parseToJsonElement(statusBody).jsonObject
            val nodeName = obj["name"]?.jsonPrimitive?.content ?: "Copper Node"
            val height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            val mempool = obj["mempool"]?.jsonPrimitive?.intOrNull ?: 0

            val chainReq = Request.Builder()
                .url("$cleanBase/chain")
                .get()
                .build()
            val chainBody = runCatching {
                httpClient.newCall(chainReq).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull()

            RemoteNodeSnapshot(
                height = height,
                mempoolCount = mempool,
                summaryText = "$nodeName · height $height · queue $mempool",
                rawChainJson = chainBody,
            )
        }
    }
}
