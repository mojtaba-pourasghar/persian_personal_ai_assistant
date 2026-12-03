package ir.alita.engines.brain

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.assistant.brain.BrainProtocol
import ir.alita.assistant.brain.BrainRequest
import ir.alita.assistant.brain.BrainResult
import ir.alita.assistant.brain.CloudBrain
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Talks to the owner's own LLM server (llama.cpp `llama-server` running Qwen, see
 * tools/llm-server). Only the sentence the phone could not understand and the last few turns are
 * sent; contacts, apps and audio never leave the phone.
 */
@Singleton
class LlamaCloudBrain @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : CloudBrain {

    private val baseUrl = BuildConfig.LLM_SERVER_URL.trimEnd('/')

    override suspend fun ask(request: BrainRequest): BrainResult = withContext(Dispatchers.IO) {
        if (baseUrl.isEmpty() || !settings.settings.first().cloudBrain) return@withContext BrainResult.Unavailable
        if (!online()) return@withContext BrainResult.Offline
        val conn = (URL("$baseUrl/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 45_000 // a 4B model on 4 CPU cores needs a few seconds per answer
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (BuildConfig.LLM_TOKEN.isNotEmpty()) setRequestProperty("Authorization", "Bearer ${BuildConfig.LLM_TOKEN}")
        }
        try {
            conn.outputStream.use { it.write(BrainProtocol.requestBody(request).toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return@withContext BrainResult.Unavailable
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val answer = BrainProtocol.contentOf(body)?.let(BrainProtocol::parseAnswer)
            if (answer != null) BrainResult.Answer(answer) else BrainResult.Unavailable
        } catch (e: IOException) {
            BrainResult.Offline // DNS failure, refused, timeout: the server is out of reach right now
        } finally {
            conn.disconnect()
        }
    }

    private fun online(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
