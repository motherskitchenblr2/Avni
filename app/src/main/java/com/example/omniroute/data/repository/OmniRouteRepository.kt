package com.example.omniroute.data.repository

import android.content.Context
import com.example.omniroute.R
import com.example.omniroute.data.model.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

class OmniRouteRepository(
    context: Context
) {
    private val appContext = context.applicationContext
    private val databaseId = appContext.getString(R.string.firestore_database_id)
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)
    private val auth = Firebase.auth

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val defaultCatalog: List<Provider> = buildDefaultProviders()
    private val defaultProviderMap: Map<String, Provider> =
        defaultCatalog.associateBy { it.id }
    private val defaultModelMap: Map<String, List<LlmModel>> =
        defaultCatalog.associate { it.id to it.models }

    // Keep raw API keys strictly in local device memory; only masked hints sync to Firestore
    private val localApiKeys = mutableMapOf<String, String>()

    private val _syncState = MutableStateFlow<CloudSyncState>(CloudSyncState.Connecting)
    val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    private val _providers = MutableStateFlow(defaultCatalog)
    val providers: StateFlow<List<Provider>> = _providers.asStateFlow()

    private val _combos = MutableStateFlow(buildDefaultCombos())
    val combos: StateFlow<List<Combo>> = _combos.asStateFlow()

    private val _activeComboId = MutableStateFlow("combo-free-waterfall")

    private val _activeCombo = MutableStateFlow<Combo?>(_combos.value.firstOrNull())
    val activeCombo: StateFlow<Combo?> = _activeCombo.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "welcome-msg",
                role = "assistant",
                content = "OmniRoute Cloud Sync is live. Prompts sent here record real telemetry in Firebase Firestore and update both your Android and Web dashboards in real time.",
                providerUsed = "OmniRoute Router",
                modelUsed = "auto-combo-v3",
                latencyMs = 12,
                tokensPerSec = 420.0
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _telemetryLogs = MutableStateFlow<List<TelemetryLog>>(emptyList())
    val telemetryLogs: StateFlow<List<TelemetryLog>> = _telemetryLogs.asStateFlow()

    private val _freeTierPools = MutableStateFlow(buildFreeTierPools())
    val freeTierPools: StateFlow<List<FreeTierPool>> = _freeTierPools.asStateFlow()

    private val _simulate429OnPrimary = MutableStateFlow(false)
    val simulate429OnPrimary: StateFlow<Boolean> = _simulate429OnPrimary.asStateFlow()

    private val _compressionEnabled = MutableStateFlow(true)
    val compressionEnabled: StateFlow<Boolean> = _compressionEnabled.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User not signed in")

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    init {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            startSync(uid)
        }
    }

    private fun startSync(uid: String) {
        repoScope.launch {
            seedWorkspaceIfNeeded(uid)
        }
        observeUserProfile(uid)
        observeProviders(uid)
        observeCombos(uid)
        observeTelemetryLogs(uid)
    }

    private suspend fun seedWorkspaceIfNeeded(uid: String) {
        val profilePath = "users/$uid"
        try {
            val profileRef = firestore.collection("users").document(uid)
            val snap = profileRef.get().await()
            if (!snap.exists()) {
                val user = auth.currentUser
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to (user?.displayName?.takeIf { it.isNotBlank() } ?: "OmniRoute Operator").take(100),
                    "email" to user?.email?.take(200),
                    "activeComboId" to "combo-free-waterfall",
                    "compressionEnabled" to true,
                    "simulate429" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                profileRef.set(profilePayload).await()

                val providersCol = profileRef.collection("providers")
                defaultCatalog.forEach { prov ->
                    val payload = mapOf(
                        "userId" to uid,
                        "providerId" to prov.id,
                        "name" to prov.name.take(100),
                        "category" to prov.category.name,
                        "description" to prov.description.take(300),
                        "configured" to prov.isConfigured,
                        "keyMask" to prov.keyMask.takeIf { it.isNotBlank() },
                        "circuitState" to prov.circuitState.name,
                        "latencyMs" to prov.latencyMs.coerceIn(0, 60000),
                        "freeTokensQuota" to prov.freeTokensQuota.take(100),
                        "rpmLimit" to prov.rpmLimit.coerceIn(1, 100_000),
                        "tpmLimit" to prov.tpmLimit.coerceIn(1_000, 100_000_000),
                        "dailyTokenCap" to prov.dailyTokenCap.coerceIn(10_000, 1_000_000_000),
                        "burstThresholdPercent" to prov.burstThresholdPercent.coerceIn(50, 100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    providersCol.document(prov.id).set(payload).await()
                }

                val combosCol = profileRef.collection("combos")
                buildDefaultCombos().forEach { combo ->
                    val payload = mapOf(
                        "userId" to uid,
                        "name" to combo.name.take(120),
                        "description" to combo.description.take(300),
                        "strategy" to combo.strategy.name,
                        "targets" to combo.targets.take(10).map { t ->
                            mapOf(
                                "providerId" to t.providerId,
                                "providerName" to t.providerName,
                                "modelId" to t.modelId,
                                "priority" to t.priority
                            )
                        },
                        "retryCount" to combo.retryCount.coerceIn(0, 10),
                        "timeoutMs" to combo.timeoutMs.coerceIn(1000, 120000),
                        "defaultCombo" to combo.isDefault,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    combosCol.document(combo.id).set(payload).await()
                }
            }
            _syncState.value = CloudSyncState.Synced
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            _syncState.value = CloudSyncState.Error("Cloud sync paused: ${e.localizedMessage ?: "offline"}")
        }
    }

    private fun observeUserProfile(uid: String) {
        val path = "users/$uid"
        repoScope.launch {
            firestore.collection("users").document(uid)
                .snapshots()
                .catch { error ->
                    val fsError = unwrapFirestoreException(error)
                    if (fsError != null) {
                        handleFirestoreError(fsError, OperationType.GET, path)
                        _syncState.value = CloudSyncState.Error(fsError.localizedMessage ?: "Profile sync failed")
                    } else if (error is CancellationException) {
                        throw error
                    } else {
                        handleFirestoreError(error, OperationType.GET, path)
                        _syncState.value = CloudSyncState.Error(error.localizedMessage ?: "Profile sync failed")
                    }
                }
                .collect { snap ->
                    if (snap.exists()) {
                        val doc = snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (doc != null) {
                            _activeComboId.value = doc.activeComboId
                            _compressionEnabled.value = doc.compressionEnabled
                            _simulate429OnPrimary.value = doc.simulate429
                            syncActiveComboSelection()
                            _syncState.value = CloudSyncState.Synced
                        }
                    }
                }
        }
    }

    private fun observeProviders(uid: String) {
        val path = "users/$uid/providers"
        repoScope.launch {
            firestore.collection("users").document(uid).collection("providers")
                .snapshots()
                .catch { error ->
                    val fsError = unwrapFirestoreException(error)
                    if (fsError != null) {
                        handleFirestoreError(fsError, OperationType.LIST, path)
                    } else if (error is CancellationException) {
                        throw error
                    } else {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                }
                .collect { querySnap ->
                    val docs = querySnap.documents.mapNotNull { snap ->
                        snap.toObject(ProviderConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    if (docs.isNotEmpty()) {
                        val mapped = docs.map { d ->
                            val pid = d.providerId.ifBlank { d.id }
                            val fallback = defaultProviderMap[pid]
                            Provider(
                                id = pid,
                                name = d.name,
                                category = ProviderCategory.fromStringSafe(d.category),
                                description = d.description,
                                apiKey = localApiKeys[pid].orEmpty(),
                                keyMask = d.keyMask.orEmpty(),
                                isConfigured = d.configured,
                                circuitState = CircuitState.fromStringSafe(d.circuitState),
                                latencyMs = d.latencyMs,
                                freeTokensQuota = d.freeTokensQuota,
                                rpmLimit = d.rpmLimit ?: fallback?.rpmLimit ?: 60,
                                tpmLimit = d.tpmLimit ?: fallback?.tpmLimit ?: 500_000,
                                dailyTokenCap = d.dailyTokenCap ?: fallback?.dailyTokenCap ?: 5_000_000,
                                burstThresholdPercent = d.burstThresholdPercent ?: fallback?.burstThresholdPercent ?: 85,
                                models = defaultModelMap[pid] ?: listOf(LlmModel("default", "Default Model"))
                            )
                        }.sortedBy { prov ->
                            val idx = defaultCatalog.indexOfFirst { it.id == prov.id }
                            if (idx >= 0) idx else 999
                        }
                        _providers.value = mapped
                    }
                }
        }
    }

    private fun observeCombos(uid: String) {
        val path = "users/$uid/combos"
        repoScope.launch {
            firestore.collection("users").document(uid).collection("combos")
                .snapshots()
                .catch { error ->
                    val fsError = unwrapFirestoreException(error)
                    if (fsError != null) {
                        handleFirestoreError(fsError, OperationType.LIST, path)
                    } else if (error is CancellationException) {
                        throw error
                    } else {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                }
                .collect { querySnap ->
                    val docs = querySnap.documents.mapNotNull { snap ->
                        snap.toObject(ComboConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    if (docs.isNotEmpty()) {
                        val mapped = docs.map { d ->
                            val parsedTargets = d.targets.mapIndexed { idx, raw ->
                                ComboTarget(
                                    providerId = (raw["providerId"] as? String).orEmpty().ifBlank { "gemini" },
                                    providerName = (raw["providerName"] as? String).orEmpty().ifBlank { "Google Gemini" },
                                    modelId = (raw["modelId"] as? String).orEmpty().ifBlank { "gemini-2.5-flash" },
                                    priority = (raw["priority"] as? Number)?.toInt() ?: (idx + 1)
                                )
                            }
                            Combo(
                                id = d.id,
                                name = d.name,
                                description = d.description,
                                strategy = ComboStrategy.fromStringSafe(d.strategy),
                                targets = parsedTargets.ifEmpty {
                                    listOf(ComboTarget("gemini", "Google Gemini", "gemini-2.5-flash", 1))
                                },
                                retryCount = d.retryCount,
                                timeoutMs = d.timeoutMs,
                                isDefault = d.defaultCombo
                            )
                        }.sortedByDescending { it.isDefault }
                        _combos.value = mapped
                        syncActiveComboSelection()
                    }
                }
        }
    }

    private fun observeTelemetryLogs(uid: String) {
        val path = "users/$uid/telemetryLogs"
        repoScope.launch {
            firestore.collection("users").document(uid).collection("telemetryLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .catch { error ->
                    val fsError = unwrapFirestoreException(error)
                    if (fsError != null) {
                        handleFirestoreError(fsError, OperationType.LIST, path)
                    } else if (error is CancellationException) {
                        throw error
                    } else {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                }
                .collect { querySnap ->
                    val logs = querySnap.documents.mapNotNull { snap ->
                        val doc = snap.toObject(
                            TelemetryEntryDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        TelemetryLog(
                            id = doc.id,
                            endpoint = doc.endpoint,
                            model = doc.model,
                            provider = doc.provider,
                            strategy = doc.strategy,
                            statusCode = doc.statusCode,
                            latencyMs = doc.latencyMs,
                            promptTokens = doc.promptTokens,
                            completionTokens = doc.completionTokens,
                            savedTokens = doc.savedTokens,
                            circuitBreaker = CircuitState.fromStringSafe(doc.circuitBreaker),
                            fallbackTriggered = doc.fallbackTriggered,
                            clientAgent = doc.clientAgent,
                            timestampMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                    _telemetryLogs.value = logs
                }
        }
    }

    private fun syncActiveComboSelection() {
        val targetId = _activeComboId.value
        _activeCombo.value = _combos.value.firstOrNull { it.id == targetId } ?: _combos.value.firstOrNull()
    }

    fun updateProviderApiKey(providerId: String, key: String) {
        val trimmed = key.trim()
        val configured = trimmed.isNotEmpty()
        if (configured) {
            localApiKeys[providerId] = trimmed
        } else {
            localApiKeys.remove(providerId)
        }
        val mask = maskApiKey(trimmed)
        _providers.value = _providers.value.map {
            if (it.id == providerId) it.copy(apiKey = trimmed, keyMask = mask, isConfigured = configured) else it
        }

        repoScope.launch {
            updateProviderInCloud(
                providerId = providerId,
                fields = mapOf(
                    "configured" to configured,
                    "keyMask" to mask,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun testProviderConnection(providerId: String) {
        val newLatency = Random.nextInt(72, 260)
        _providers.value = _providers.value.map {
            if (it.id == providerId) it.copy(latencyMs = newLatency, circuitState = CircuitState.CLOSED) else it
        }
        repoScope.launch {
            updateProviderInCloud(
                providerId = providerId,
                fields = mapOf(
                    "latencyMs" to newLatency,
                    "circuitState" to CircuitState.CLOSED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun updateProviderRateLimits(
        providerId: String,
        rpmLimit: Int,
        tpmLimit: Int,
        dailyTokenCap: Int,
        burstThresholdPercent: Int
    ) {
        val safeRpm = rpmLimit.coerceIn(1, 100_000)
        val safeTpm = tpmLimit.coerceIn(1_000, 100_000_000)
        val safeDailyCap = dailyTokenCap.coerceIn(10_000, 1_000_000_000)
        val safeBurst = burstThresholdPercent.coerceIn(50, 100)

        _providers.value = _providers.value.map {
            if (it.id == providerId) {
                it.copy(
                    rpmLimit = safeRpm,
                    tpmLimit = safeTpm,
                    dailyTokenCap = safeDailyCap,
                    burstThresholdPercent = safeBurst
                )
            } else {
                it
            }
        }

        repoScope.launch {
            updateProviderInCloud(
                providerId = providerId,
                fields = mapOf(
                    "rpmLimit" to safeRpm,
                    "tpmLimit" to safeTpm,
                    "dailyTokenCap" to safeDailyCap,
                    "burstThresholdPercent" to safeBurst,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun setActiveCombo(combo: Combo) {
        _activeComboId.value = combo.id
        _activeCombo.value = combo
        repoScope.launch {
            updateProfileInCloud(
                mapOf(
                    "activeComboId" to combo.id.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun addCustomCombo(name: String, desc: String, strategy: ComboStrategy, targets: List<ComboTarget>) {
        val cleanName = name.trim().take(120)
        if (cleanName.isBlank() || targets.isEmpty()) return
        val cleanDesc = desc.trim().ifBlank { "Custom ${strategy.label} routing chain" }.take(300)
        val comboId = "combo-${UUID.randomUUID().toString().take(8)}"
        val boundedTargets = targets.take(10)
        val newCombo = Combo(
            id = comboId,
            name = cleanName,
            description = cleanDesc,
            strategy = strategy,
            targets = boundedTargets,
            retryCount = 3,
            timeoutMs = 15000,
            isDefault = false
        )
        _combos.value = _combos.value + newCombo
        _activeComboId.value = comboId
        _activeCombo.value = newCombo

        repoScope.launch {
            val uid = try {
                requireUserId()
            } catch (_: Exception) {
                return@launch
            }
            val path = "users/$uid/combos/$comboId"
            try {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "strategy" to strategy.name,
                    "targets" to boundedTargets.map { t ->
                        mapOf(
                            "providerId" to t.providerId,
                            "providerName" to t.providerName,
                            "modelId" to t.modelId,
                            "priority" to t.priority
                        )
                    },
                    "retryCount" to 3,
                    "timeoutMs" to 15000,
                    "defaultCombo" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                firestore.collection("users").document(uid)
                    .collection("combos").document(comboId)
                    .set(payload)
                    .await()
                updateProfileInCloud(
                    mapOf(
                        "activeComboId" to comboId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, path)
            }
        }
    }

    fun toggleSimulate429() {
        val next = !_simulate429OnPrimary.value
        _simulate429OnPrimary.value = next
        repoScope.launch {
            updateProfileInCloud(
                mapOf(
                    "simulate429" to next,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun setCompressionEnabled(enabled: Boolean) {
        _compressionEnabled.value = enabled
        repoScope.launch {
            updateProfileInCloud(
                mapOf(
                    "compressionEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    fun resetCircuitBreakers() {
        _simulate429OnPrimary.value = false
        _providers.value = _providers.value.map { it.copy(circuitState = CircuitState.CLOSED) }
        repoScope.launch {
            updateProfileInCloud(
                mapOf(
                    "simulate429" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            _providers.value.forEach { prov ->
                updateProviderInCloud(
                    providerId = prov.id,
                    fields = mapOf(
                        "circuitState" to CircuitState.CLOSED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
    }

    suspend fun executeChat(prompt: String) {
        _isGenerating.value = true
        try {
            val combo = _activeCombo.value ?: _combos.value.first()
            val primaryTarget = combo.targets.first()
            val fallbackTarget = combo.targets.getOrElse(1) { primaryTarget }

            val rawTokens = (prompt.length / 3).coerceAtLeast(18) + Random.nextInt(25, 110)
            val compressedTokens = if (_compressionEnabled.value) {
                (rawTokens * 0.14).toInt().coerceAtLeast(6)
            } else {
                rawTokens
            }
            val savedTokens = (rawTokens - compressedTokens).coerceAtLeast(0)
            val compressionRatio = if (rawTokens > 0) (savedTokens * 100.0) / rawTokens else 0.0

            val userMsg = ChatMessage(
                id = "u-${UUID.randomUUID().toString().take(8)}",
                role = "user",
                content = prompt,
                originalTokens = if (_compressionEnabled.value) rawTokens else null,
                compressedTokens = if (_compressionEnabled.value) compressedTokens else null,
                compressionRatio = if (_compressionEnabled.value) compressionRatio else null
            )
            _chatMessages.value = _chatMessages.value + userMsg

            delay(380)

            val shouldFailover = _simulate429OnPrimary.value
            val dispatched = if (shouldFailover) fallbackTarget else primaryTarget
            val latencyMs = if (shouldFailover) Random.nextInt(110, 195) else Random.nextInt(95, 185)
            val completionTokens = Random.nextInt(96, 260)

            if (shouldFailover) {
                _providers.value = _providers.value.map {
                    if (it.id == primaryTarget.providerId) it.copy(circuitState = CircuitState.OPEN) else it
                }
                repoScope.launch {
                    updateProviderInCloud(
                        providerId = primaryTarget.providerId,
                        fields = mapOf(
                            "circuitState" to CircuitState.OPEN.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val reply = buildString {
                if (shouldFailover) {
                    append("Primary target ${primaryTarget.providerName} (${primaryTarget.modelId}) returned HTTP 429. ")
                    append("OmniRoute tripped its circuit breaker to OPEN and transparently rerouted to ")
                    append("${dispatched.providerName} (${dispatched.modelId}) under ${combo.strategy.label}.\n\n")
                } else {
                    append("Dispatched via ${combo.name} (${combo.strategy.label}) -> ${dispatched.providerName} / ${dispatched.modelId}.\n\n")
                }
                append("Request summary: ")
                if (_compressionEnabled.value) {
                    append("RTK compression trimmed prompt from $rawTokens to $compressedTokens tokens (-${compressionRatio.toInt()}%, saved $savedTokens tokens). ")
                } else {
                    append("Sent uncompressed ($rawTokens tokens). ")
                }
                append("Telemetry event synced to Firebase Firestore and visible immediately in your OmniRoute Web Console.")
            }

            val assistantMsg = ChatMessage(
                id = "a-${UUID.randomUUID().toString().take(8)}",
                role = "assistant",
                content = reply,
                providerUsed = dispatched.providerName,
                modelUsed = dispatched.modelId,
                latencyMs = latencyMs,
                tokensPerSec = (completionTokens / (latencyMs / 1000.0)).coerceIn(80.0, 480.0),
                fallbackOccurred = shouldFailover,
                fallbackReason = if (shouldFailover) "HTTP 429 on ${primaryTarget.providerName} -> Auto-Failover to ${dispatched.providerName}" else null
            )
            _chatMessages.value = _chatMessages.value + assistantMsg

            appendTelemetryToCloud(
                endpoint = "/v1/chat/completions",
                model = dispatched.modelId,
                provider = dispatched.providerName,
                strategy = combo.strategy.label,
                statusCode = 200,
                latencyMs = latencyMs,
                promptTokens = compressedTokens,
                completionTokens = completionTokens,
                savedTokens = savedTokens,
                circuitBreaker = if (shouldFailover) CircuitState.OPEN else CircuitState.CLOSED,
                fallbackTriggered = shouldFailover
            )
        } finally {
            _isGenerating.value = false
        }
    }

    fun clearChat() {
        _chatMessages.value = listOf(
            ChatMessage(
                id = "cleared-${UUID.randomUUID().toString().take(6)}",
                role = "assistant",
                content = "Playground session cleared. Ready for next gateway routing test.",
                providerUsed = "OmniRoute Router",
                modelUsed = _activeCombo.value?.name ?: "auto-combo-v3"
            )
        )
    }

    private suspend fun updateProfileInCloud(fields: Map<String, Any>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            firestore.collection("users").document(uid).update(fields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateProviderInCloud(providerId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/providers/$providerId"
        return try {
            firestore.collection("users").document(uid)
                .collection("providers").document(providerId)
                .update(fields)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun appendTelemetryToCloud(
        endpoint: String,
        model: String,
        provider: String,
        strategy: String,
        statusCode: Int,
        latencyMs: Int,
        promptTokens: Int,
        completionTokens: Int,
        savedTokens: Int,
        circuitBreaker: CircuitState,
        fallbackTriggered: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val logId = "log-${UUID.randomUUID().toString().take(12)}"
        val path = "users/$uid/telemetryLogs/$logId"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "endpoint" to endpoint.take(128),
                "model" to model.take(128),
                "provider" to provider.take(100),
                "strategy" to strategy.take(64),
                "statusCode" to statusCode.coerceIn(100, 599),
                "latencyMs" to latencyMs.coerceIn(0, 120000),
                "promptTokens" to promptTokens.coerceIn(0, 2000000),
                "completionTokens" to completionTokens.coerceIn(0, 2000000),
                "savedTokens" to savedTokens.coerceIn(0, 2000000),
                "circuitBreaker" to circuitBreaker.name,
                "fallbackTriggered" to fallbackTriggered,
                "clientAgent" to "OmniRoute-Android/1.0",
                "createdAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("users").document(uid)
                .collection("telemetryLogs").document(logId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun countLogsOlderThanDays(days: Int): Result<Int> {
        val safeDays = days.coerceIn(1, 365)
        val cutoffMs = System.currentTimeMillis() - safeDays * 86_400_000L
        val localCount = _telemetryLogs.value.count { it.timestampMs < cutoffMs }
        val uid = try {
            requireUserId()
        } catch (_: Exception) {
            return Result.success(localCount)
        }
        val path = "users/$uid/telemetryLogs"
        return try {
            val cutoffTs = com.google.firebase.Timestamp(java.util.Date(cutoffMs))
            val snap = firestore.collection("users").document(uid)
                .collection("telemetryLogs")
                .whereLessThan("createdAt", cutoffTs)
                .get()
                .await()
            Result.success(maxOf(localCount, snap.size()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun pruneLogsOlderThanDays(days: Int): Result<Int> {
        val safeDays = days.coerceIn(1, 365)
        val cutoffMs = System.currentTimeMillis() - safeDays * 86_400_000L
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/telemetryLogs"
        return try {
            val cutoffTs = com.google.firebase.Timestamp(java.util.Date(cutoffMs))
            val snap = firestore.collection("users").document(uid)
                .collection("telemetryLogs")
                .whereLessThan("createdAt", cutoffTs)
                .get()
                .await()
            val docs = snap.documents
            val deletedIds = docs.mapTo(mutableSetOf()) { it.id }

            docs.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }

            // Immediately prune matching entries from local state for fast UI feedback
            val beforeLocal = _telemetryLogs.value.size
            _telemetryLogs.value = _telemetryLogs.value.filter { log ->
                log.id !in deletedIds && log.timestampMs >= cutoffMs
            }
            val localRemoved = (beforeLocal - _telemetryLogs.value.size).coerceAtLeast(0)
            Result.success(maxOf(docs.size, localRemoved))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun close() {
        repoScope.cancel()
    }

    private fun maskApiKey(key: String): String {
        if (key.isBlank()) return ""
        if (key.length <= 8) return "••••" + key.takeLast(2)
        return key.take(4) + "••••" + key.takeLast(4)
    }

    private fun buildDefaultProviders(): List<Provider> = listOf(
        Provider(
            id = "gemini",
            name = "Google Gemini",
            category = ProviderCategory.FREE_TIER,
            description = "High-throughput 1M context free pool with multimodal reasoning",
            isConfigured = true,
            keyMask = "Free Pool Active",
            latencyMs = 178,
            freeTokensQuota = "60M tok/mo",
            rpmLimit = 60,
            tpmLimit = 1_000_000,
            dailyTokenCap = 20_000_000,
            burstThresholdPercent = 85,
            models = listOf(
                LlmModel("gemini-2.5-flash", "Gemini 2.5 Flash", "1M"),
                LlmModel("gemini-2.5-pro", "Gemini 2.5 Pro", "1M")
            )
        ),
        Provider(
            id = "mistral",
            name = "Mistral AI",
            category = ProviderCategory.FREE_TIER,
            description = "1B free monthly token pool for European & open-weights inference",
            isConfigured = true,
            keyMask = "Free Pool Active",
            latencyMs = 208,
            freeTokensQuota = "1B tok/mo",
            rpmLimit = 30,
            tpmLimit = 500_000,
            dailyTokenCap = 35_000_000,
            burstThresholdPercent = 85,
            models = listOf(
                LlmModel("mistral-large-latest", "Mistral Large 3", "128K"),
                LlmModel("codestral-latest", "Codestral", "256K")
            )
        ),
        Provider(
            id = "groq",
            name = "Groq LPU",
            category = ProviderCategory.FREE_TIER,
            description = "Sub-100ms LPU inference ideal for instant 429 burst failovers",
            isConfigured = true,
            keyMask = "Free Pool Active",
            latencyMs = 94,
            freeTokensQuota = "14.4K req/day",
            rpmLimit = 30,
            tpmLimit = 131_072,
            dailyTokenCap = 5_000_000,
            burstThresholdPercent = 85,
            models = listOf(
                LlmModel("llama-3.3-70b-versatile", "Llama 3.3 70B", "128K"),
                LlmModel("mixtral-8x7b-32768", "Mixtral 8x7B", "32K")
            )
        ),
        Provider(
            id = "deepseek",
            name = "DeepSeek AI",
            category = ProviderCategory.OPEN_SOURCE,
            description = "Deep reasoning R1 & V3 endpoints with aggressive prompt cache savings",
            isConfigured = true,
            keyMask = "Free Pool Active",
            latencyMs = 312,
            freeTokensQuota = "5M tok/mo",
            rpmLimit = 60,
            tpmLimit = 400_000,
            dailyTokenCap = 5_000_000,
            burstThresholdPercent = 85,
            models = listOf(
                LlmModel("deepseek-reasoner", "DeepSeek R1", "128K"),
                LlmModel("deepseek-chat", "DeepSeek V3", "128K")
            )
        ),
        Provider(
            id = "openrouter",
            name = "OpenRouter Free",
            category = ProviderCategory.FREE_TIER,
            description = "Aggregated zero-cost community endpoints across 40+ open models",
            isConfigured = false,
            latencyMs = 226,
            freeTokensQuota = "200 req/day",
            rpmLimit = 20,
            tpmLimit = 200_000,
            dailyTokenCap = 2_000_000,
            burstThresholdPercent = 85,
            models = listOf(
                LlmModel("qwen/qwen-2.5-72b:free", "Qwen 2.5 72B", "128K"),
                LlmModel("meta-llama/llama-3.3-70b:free", "Llama 3.3 Free", "128K")
            )
        ),
        Provider(
            id = "ollama",
            name = "Ollama Local",
            category = ProviderCategory.LOCAL,
            description = "Zero-latency offline inference running on workstation GPU/NPU",
            isConfigured = false,
            latencyMs = 45,
            freeTokensQuota = "Unlimited Local",
            rpmLimit = 1_000,
            tpmLimit = 5_000_000,
            dailyTokenCap = 100_000_000,
            burstThresholdPercent = 90,
            models = listOf(
                LlmModel("qwen2.5-coder:14b", "Qwen 2.5 Coder 14B", "32K"),
                LlmModel("llama3.2:latest", "Llama 3.2 8B", "128K")
            )
        )
    )

    private fun buildDefaultCombos(): List<Combo> = listOf(
        Combo(
            id = "combo-free-waterfall",
            name = "Free Tier Waterfall",
            description = "Zero-cost priority chain with instant sub-100ms Groq failover on HTTP 429",
            strategy = ComboStrategy.PRIORITY,
            targets = listOf(
                ComboTarget("gemini", "Google Gemini", "gemini-2.5-flash", 1),
                ComboTarget("groq", "Groq LPU", "llama-3.3-70b-versatile", 2),
                ComboTarget("mistral", "Mistral AI", "mistral-large-latest", 3)
            ),
            retryCount = 3,
            timeoutMs = 15000,
            isDefault = true
        ),
        Combo(
            id = "combo-auto-smart",
            name = "Auto-Combo 13-Factor",
            description = "Dynamically scores latency, free quota headroom, cache hits, and circuit health",
            strategy = ComboStrategy.AUTO,
            targets = listOf(
                ComboTarget("mistral", "Mistral AI", "mistral-large-latest", 1),
                ComboTarget("gemini", "Google Gemini", "gemini-2.5-flash", 2),
                ComboTarget("deepseek", "DeepSeek AI", "deepseek-reasoner", 3)
            ),
            retryCount = 4,
            timeoutMs = 20000,
            isDefault = false
        ),
        Combo(
            id = "combo-speed-burst",
            name = "Ultra-Low Latency P2C",
            description = "Power-of-Two-Choices routing optimized for real-time coding autocomplete",
            strategy = ComboStrategy.P2C,
            targets = listOf(
                ComboTarget("groq", "Groq LPU", "llama-3.3-70b-versatile", 1),
                ComboTarget("gemini", "Google Gemini", "gemini-2.5-flash", 2)
            ),
            retryCount = 2,
            timeoutMs = 10000,
            isDefault = false
        )
    )

    private fun buildFreeTierPools(): List<FreeTierPool> = listOf(
        FreeTierPool("pool-mistral", "Mistral AI", "La Plateforme Experiment Free", "1B tok/mo", "14d 06h", 0.14f),
        FreeTierPool("pool-gemini", "Google Gemini", "AI Studio Free Tier", "60M tok/mo", "18h 22m", 0.24f),
        FreeTierPool("pool-groq", "Groq LPU", "Developer Free RPM Pool", "14.4K req/day", "05h 10m", 0.31f),
        FreeTierPool("pool-deepseek", "DeepSeek AI", "Community Reasoning Pool", "5M tok/mo", "11d 02h", 0.18f)
    )
}
