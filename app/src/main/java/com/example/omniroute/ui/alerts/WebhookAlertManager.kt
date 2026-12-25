package com.example.omniroute.ui.alerts

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class WebhookPlatform(val label: String, val placeholder: String) {
    DISCORD("Discord", "https://discord.com/api/webhooks/ID/TOKEN"),
    SLACK("Slack", "https://hooks.slack.com/services/T.../B.../...")
}

data class WebhookConfigState(
    val enabled: Boolean = false,
    val platform: WebhookPlatform = WebhookPlatform.DISCORD,
    val hasConfiguredUrl: Boolean = false,
    val maskedUrlHint: String = "",
    val lastStatusMessage: String? = null,
    val lastStatusIsError: Boolean = false
)

sealed class WebhookDeliveryResult {
    data class Success(val message: String) : WebhookDeliveryResult()
    data class Failure(val message: String) : WebhookDeliveryResult()
}

/**
 * Manages Discord/Slack circuit-breaker webhook alerts with:
 * - Zero hardcoded webhook URLs
 * - Strict HTTPS + official host/path allowlist validation
 * - Local encryption at rest using Android Keystore AES-256-GCM (never synced to Firestore)
 */
class WebhookAlertManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lastSentByProvider = mutableMapOf<String, Long>()

    fun loadState(): WebhookConfigState {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val platform = runCatching {
            WebhookPlatform.valueOf(prefs.getString(KEY_PLATFORM, WebhookPlatform.DISCORD.name) ?: WebhookPlatform.DISCORD.name)
        }.getOrDefault(WebhookPlatform.DISCORD)
        val decrypted = readDecryptedUrl()
        val hasUrl = !decrypted.isNullOrBlank()
        return WebhookConfigState(
            enabled = enabled && hasUrl,
            platform = platform,
            hasConfiguredUrl = hasUrl,
            maskedUrlHint = if (hasUrl) maskWebhookUrl(decrypted!!) else ""
        )
    }

    fun validateWebhookUrl(rawUrl: String, platform: WebhookPlatform): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "Enter a valid ${platform.label} HTTPS webhook URL."
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return "Invalid URL format."
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return "Only HTTPS webhook URLs are permitted."
        }
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return "Webhook URLs must not contain embedded credentials."
        }
        val host = uri.host?.lowercase(Locale.US) ?: return "Missing webhook hostname."
        val path = uri.rawPath.orEmpty()
        return when (platform) {
            WebhookPlatform.DISCORD -> {
                val allowedHost = host in DISCORD_ALLOWED_HOSTS
                if (!allowedHost || !path.startsWith("/api/webhooks/")) {
                    "Use an official Discord webhook URL (https://discord.com/api/webhooks/...)."
                } else {
                    null
                }
            }
            WebhookPlatform.SLACK -> {
                if (host != SLACK_ALLOWED_HOST || !path.startsWith("/services/")) {
                    "Use an official Slack webhook URL (https://hooks.slack.com/services/...)."
                } else {
                    null
                }
            }
        }
    }

    fun saveConfig(rawUrl: String?, platform: WebhookPlatform, enabled: Boolean): Result<WebhookConfigState> {
        val currentDecrypted = readDecryptedUrl()
        val effectiveUrl = when {
            !rawUrl.isNullOrBlank() -> {
                val error = validateWebhookUrl(rawUrl, platform)
                if (error != null) return Result.failure(IllegalArgumentException(error))
                rawUrl.trim()
            }
            !currentDecrypted.isNullOrBlank() -> {
                val error = validateWebhookUrl(currentDecrypted, platform)
                if (error != null) return Result.failure(IllegalArgumentException(error))
                currentDecrypted
            }
            else -> return Result.failure(IllegalArgumentException("Enter a valid ${platform.label} webhook URL first."))
        }

        val encrypted = encryptString(effectiveUrl)
            ?: return Result.failure(IllegalStateException("Unable to encrypt webhook URL using Android Keystore."))

        prefs.edit()
            .putString(KEY_PLATFORM, platform.name)
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_ENC_URL, encrypted.first)
            .putString(KEY_ENC_IV, encrypted.second)
            .apply()

        return Result.success(
            WebhookConfigState(
                enabled = enabled,
                platform = platform,
                hasConfiguredUrl = true,
                maskedUrlHint = maskWebhookUrl(effectiveUrl),
                lastStatusMessage = "Webhook saved securely (encrypted on device).",
                lastStatusIsError = false
            )
        )
    }

    fun setEnabled(enabled: Boolean): WebhookConfigState {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        return loadState()
    }

    fun clearConfig(): WebhookConfigState {
        prefs.edit()
            .remove(KEY_ENC_URL)
            .remove(KEY_ENC_IV)
            .putBoolean(KEY_ENABLED, false)
            .apply()
        return WebhookConfigState(
            enabled = false,
            platform = runCatching {
                WebhookPlatform.valueOf(prefs.getString(KEY_PLATFORM, WebhookPlatform.DISCORD.name) ?: WebhookPlatform.DISCORD.name)
            }.getOrDefault(WebhookPlatform.DISCORD),
            hasConfiguredUrl = false,
            maskedUrlHint = "",
            lastStatusMessage = "Webhook removed from device keystore.",
            lastStatusIsError = false
        )
    }

    suspend fun sendTestAlert(draftUrl: String? = null, draftPlatform: WebhookPlatform? = null): WebhookDeliveryResult {
        val state = loadState()
        val platform = draftPlatform ?: state.platform
        val targetUrl = if (!draftUrl.isNullOrBlank()) draftUrl.trim() else readDecryptedUrl().orEmpty()
        val validationError = validateWebhookUrl(targetUrl, platform)
        if (validationError != null) return WebhookDeliveryResult.Failure(validationError)

        val payload = buildPayload(
            platform = platform,
            title = "OmniRoute Test Alert",
            message = "Test notification verified from OmniRoute Android. You will be notified here whenever a circuit breaker trips to OPEN.",
            providerName = "Connectivity Check",
            latencyMs = 0,
            isTest = true
        )
        return postJson(targetUrl, platform, payload)
    }

    suspend fun notifyCircuitOpened(providerId: String, providerName: String, latencyMs: Int): WebhookDeliveryResult? {
        val state = loadState()
        if (!state.enabled || !state.hasConfiguredUrl) return null
        val now = System.currentTimeMillis()
        val last = lastSentByProvider[providerId] ?: 0L
        if (now - last < DISPATCH_COOLDOWN_MS) return null
        lastSentByProvider[providerId] = now

        val targetUrl = readDecryptedUrl() ?: return null
        if (validateWebhookUrl(targetUrl, state.platform) != null) return null

        val payload = buildPayload(
            platform = state.platform,
            title = "Circuit Breaker Tripped: OPEN",
            message = "Upstream HTTP 429 triggered failover protection on $providerName. Traffic is routing to the next healthy target.",
            providerName = providerName,
            latencyMs = latencyMs,
            isTest = false
        )
        return postJson(targetUrl, state.platform, payload)
    }

    private suspend fun postJson(
        urlString: String,
        platform: WebhookPlatform,
        jsonBody: String
    ): WebhookDeliveryResult = withContext(Dispatchers.IO) {
        val validationError = validateWebhookUrl(urlString, platform)
        if (validationError != null) return@withContext WebhookDeliveryResult.Failure(validationError)

        var connection: HttpURLConnection? = null
        try {
            val url = URI(urlString).toURL()
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = false
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", "OmniRoute-Android/1.0")
            }
            connection.outputStream.use { out ->
                out.write(jsonBody.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = connection.responseCode
            if (code in 200..299) {
                WebhookDeliveryResult.Success("${platform.label} alert delivered (HTTP $code).")
            } else {
                WebhookDeliveryResult.Failure("${platform.label} rejected alert (HTTP $code). Verify webhook URL.")
            }
        } catch (_: Throwable) {
            WebhookDeliveryResult.Failure("Could not reach ${platform.label} webhook. Check network and URL.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildPayload(
        platform: WebhookPlatform,
        title: String,
        message: String,
        providerName: String,
        latencyMs: Int,
        isTest: Boolean
    ): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val timestamp = isoFmt.format(Date())
        return when (platform) {
            WebhookPlatform.DISCORD -> {
                val embed = JSONObject().apply {
                    put("title", title)
                    put("description", message)
                    put("color", if (isTest) 0x00F0FF else 0xEF4444)
                    put("timestamp", timestamp)
                    put(
                        "fields",
                        JSONArray().apply {
                            put(JSONObject().put("name", "Provider").put("value", providerName).put("inline", true))
                            put(
                                JSONObject().put("name", "Status")
                                    .put("value", if (isTest) "TEST" else "OPEN (429)")
                                    .put("inline", true)
                            )
                            if (latencyMs > 0) {
                                put(JSONObject().put("name", "Latency").put("value", "${latencyMs} ms").put("inline", true))
                            }
                        }
                    )
                    put("footer", JSONObject().put("text", "OmniRoute Gateway Alerts"))
                }
                JSONObject()
                    .put("username", "OmniRoute Alerts")
                    .put("embeds", JSONArray().put(embed))
                    .toString()
            }
            WebhookPlatform.SLACK -> {
                val statusLabel = if (isTest) "TEST" else "OPEN (429)"
                val latencyLine = if (latencyMs > 0) " · Latency: ${latencyMs}ms" else ""
                val text = "*$title*\n$message\nProvider: `$providerName` · Status: `$statusLabel`$latencyLine · `$timestamp`"
                JSONObject().put("text", text).toString()
            }
        }
    }

    private fun maskWebhookUrl(url: String): String {
        val suffix = url.takeLast(6)
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host ?: "webhook"
        val prefix = uri?.rawPath?.split("/")?.filter { it.isNotEmpty() }?.take(2)?.joinToString("/") ?: ""
        return "https://$host/$prefix/••••$suffix"
    }

    private fun readDecryptedUrl(): String? {
        val cipherB64 = prefs.getString(KEY_ENC_URL, null) ?: return null
        val ivB64 = prefs.getString(KEY_ENC_IV, null) ?: return null
        return runCatching {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(Base64.decode(cipherB64, Base64.NO_WRAP))
            String(plainBytes, Charsets.UTF_8)
        }.getOrNull()
    }

    private fun encryptString(plainText: String): Pair<String, String>? {
        return runCatching {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.NO_WRAP) to
                Base64.encodeToString(iv, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "omniroute_webhook_vault"
        const val KEY_ENABLED = "webhook_enabled"
        const val KEY_PLATFORM = "webhook_platform"
        const val KEY_ENC_URL = "webhook_url_ciphertext"
        const val KEY_ENC_IV = "webhook_url_iv"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "omniroute_webhook_aes_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val DISPATCH_COOLDOWN_MS = 10_000L
        val DISCORD_ALLOWED_HOSTS = setOf(
            "discord.com",
            "discordapp.com",
            "ptb.discord.com",
            "canary.discord.com"
        )
        const val SLACK_ALLOWED_HOST = "hooks.slack.com"
    }
}
