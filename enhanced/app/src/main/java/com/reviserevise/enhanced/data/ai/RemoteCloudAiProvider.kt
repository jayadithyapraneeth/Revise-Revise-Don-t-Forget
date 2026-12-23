package com.reviserevise.enhanced.data.ai

import com.reviserevise.enhanced.domain.ai.AiInferenceOutcome
import com.reviserevise.enhanced.domain.ai.AiInferenceProvider
import com.reviserevise.enhanced.domain.ai.CloudAiContract
import com.reviserevise.enhanced.domain.ai.ParseCloudResponseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed class CloudConnectionResult {
    data class Reachable(val statusCode: Int, val message: String) : CloudConnectionResult()
    data class InvalidUrl(val reason: String) : CloudConnectionResult()
    data class Unreachable(val reason: String) : CloudConnectionResult()
}

/**
 * Optional HTTPS client for offloading AI summarization to a higher-compute remote server
 * when the user has internet access and explicitly configures a server URL in Settings.
 *
 * Security & reliability guarantees:
 * - Disabled by default (no hardcoded URL, no API keys, no user accounts or Firebase auth)
 * - HTTPS-only with redirects disabled (prevents downgrade to HTTP or unexpected redirect hosts)
 * - Strict connect/read/write/call timeouts and 256 KB max response cap
 * - Always fails gracefully so [com.reviserevise.enhanced.domain.ai.AiInferenceCoordinator]
 *   can fall back to offline mode automatically
 */
class RemoteCloudAiProvider(
    private val serverEndpointProvider: () -> String?
) : AiInferenceProvider {

    override val name: String = "Optional Cloud AI Server"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val summarizeClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val healthClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun isAvailable(): Boolean {
        val raw = serverEndpointProvider().orEmpty()
        return CloudAiContract.normalizeBaseUrl(raw) != null
    }

    override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome =
        withContext(Dispatchers.IO) {
            val rawEndpoint = serverEndpointProvider().orEmpty()
            val summarizeUrl = CloudAiContract.buildSummarizeUrl(rawEndpoint)
                ?: return@withContext AiInferenceOutcome.Unavailable(
                    "No valid HTTPS Cloud AI server URL is configured."
                )

            val payload = CloudAiContract.buildRequestJson(title, bulletPoints)
            val request = Request.Builder()
                .url(summarizeUrl)
                .header("Accept", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            try {
                summarizeClient.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        return@withContext AiInferenceOutcome.Error(
                            "Cloud server returned an unexpected redirect (HTTP ${response.code})."
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext AiInferenceOutcome.Error(
                            "Cloud server returned HTTP ${response.code}."
                        )
                    }
                    val contentType = response.header("Content-Type").orEmpty()
                    if (contentType.isNotEmpty() && !contentType.contains("json", ignoreCase = true)) {
                        return@withContext AiInferenceOutcome.Error(
                            "Cloud server did not return JSON."
                        )
                    }
                    val body = response.body
                        ?: return@withContext AiInferenceOutcome.Error("Cloud server returned an empty body.")
                    val rawJson = readBoundedUtf8(body, CloudAiContract.MAX_RESPONSE_BYTES)
                        ?: return@withContext AiInferenceOutcome.Error("Cloud response exceeded 256 KB limit.")

                    when (val parsed = CloudAiContract.parseResponseJson(rawJson, sourceLabel = name)) {
                        is ParseCloudResponseResult.Success -> AiInferenceOutcome.Success(parsed.result)
                        is ParseCloudResponseResult.Error -> AiInferenceOutcome.Error(parsed.reason)
                    }
                }
            } catch (_: SocketTimeoutException) {
                AiInferenceOutcome.Error("Cloud server timed out.")
            } catch (_: UnknownHostException) {
                AiInferenceOutcome.Error("Could not reach cloud server (offline or unknown host).")
            } catch (_: ConnectException) {
                AiInferenceOutcome.Error("Could not connect to cloud server.")
            } catch (_: SSLException) {
                AiInferenceOutcome.Error("Secure HTTPS connection failed.")
            } catch (e: Exception) {
                AiInferenceOutcome.Error("Cloud request failed (${e.javaClass.simpleName}).")
            }
        }

    suspend fun testConnection(rawOverrideUrl: String? = null): CloudConnectionResult =
        withContext(Dispatchers.IO) {
            val rawUrl = rawOverrideUrl ?: serverEndpointProvider().orEmpty()
            val healthUrl = CloudAiContract.buildHealthUrl(rawUrl)
                ?: return@withContext CloudConnectionResult.InvalidUrl(
                    "Enter a valid https:// server URL (no http:// or spaces)."
                )

            val request = Request.Builder()
                .url(healthUrl)
                .header("Accept", "application/json")
                .get()
                .build()

            try {
                healthClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> CloudConnectionResult.Reachable(
                            statusCode = response.code,
                            message = "Server reachable (HTTP ${response.code})."
                        )
                        response.isRedirect -> CloudConnectionResult.Unreachable(
                            "Server returned a redirect (HTTP ${response.code}) — direct HTTPS endpoint required."
                        )
                        else -> CloudConnectionResult.Unreachable(
                            "Server responded with HTTP ${response.code}."
                        )
                    }
                }
            } catch (_: SocketTimeoutException) {
                CloudConnectionResult.Unreachable("Connection timed out.")
            } catch (_: UnknownHostException) {
                CloudConnectionResult.Unreachable("Host not found (offline or server not deployed).")
            } catch (_: ConnectException) {
                CloudConnectionResult.Unreachable("Connection refused — server appears offline.")
            } catch (_: SSLException) {
                CloudConnectionResult.Unreachable("TLS/HTTPS certificate check failed.")
            } catch (e: Exception) {
                CloudConnectionResult.Unreachable("Could not reach server (${e.javaClass.simpleName}).")
            }
        }

    private fun readBoundedUtf8(body: okhttp3.ResponseBody, maxBytes: Long): String? {
        val declared = body.contentLength()
        if (declared > maxBytes) return null
        val out = ByteArrayOutputStream()
        body.byteStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
