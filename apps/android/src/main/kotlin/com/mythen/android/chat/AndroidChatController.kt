package com.mythen.android.chat

import android.os.Handler
import android.os.Looper
import com.mythen.core.ProtectedStorage
import com.mythen.core.chat.ChatConversation
import com.mythen.core.chat.ChatCoordinator
import com.mythen.core.chat.ChatMessage
import com.mythen.core.chat.ChatPromptMessage
import com.mythen.core.chat.ChatRole
import com.mythen.core.chat.ChatScope
import com.mythen.core.chat.ChatStoragePreference
import com.mythen.core.chat.ChatStore
import com.mythen.core.chat.ChatStoreKind
import com.mythen.core.chat.ChatTurnOutcome
import com.mythen.core.chat.DestinationUpdateResult
import com.mythen.core.chat.DeviceEncryptedChatStore
import com.mythen.core.chat.DownloadRecoveryInspection
import com.mythen.core.chat.InertChatOutput
import com.mythen.core.chat.InferenceOutcome
import com.mythen.core.chat.InferencePreview
import com.mythen.core.chat.InferenceResult
import com.mythen.core.chat.MessageLookup
import com.mythen.core.chat.ModelRouteProfile
import com.mythen.core.chat.OriginCheckResult
import com.mythen.core.chat.OriginRejectionReason
import com.mythen.core.chat.OriginValidator
import com.mythen.core.chat.ProviderHttpTransport
import com.mythen.core.chat.ProviderPreset
import com.mythen.core.chat.ProviderRequestBuilder
import com.mythen.core.chat.ProviderResponseParser
import com.mythen.core.chat.ProviderTestCoordinator
import com.mythen.core.chat.RawProviderResponse
import com.mythen.core.chat.RemoteCommandExecutor
import com.mythen.core.chat.RequestBuildResult
import com.mythen.core.chat.RetrySaveOutcome
import com.mythen.core.chat.SaveState
import com.mythen.core.chat.StepDisposition
import com.mythen.core.chat.StoreResult
import com.mythen.core.chat.TestExecutionOutcome
import com.mythen.core.chat.UnresolvedSaveRecord
import com.mythen.core.chat.VolatileMemoryChatStore
import com.mythen.core.chat.VpsAccessState
import com.mythen.core.chat.VpsHostInspection
import com.mythen.core.chat.VpsModelPlanOutcome
import com.mythen.core.chat.VpsModelPlanner
import com.mythen.core.chat.VpsModelStep
import com.mythen.core.chat.VpsSqliteChatStore
import com.mythen.core.chat.VpsStepKind
import com.mythen.core.chat.VpsWriterMode
import com.mythen.core.chat.renderInertChatText
import com.mythen.core.ssh.SshProfile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

data class ChatConversationSummary(
    val scope: ChatScope,
    val title: String,
    val revision: Long,
    val updatedAtMs: Long,
    val messageCount: Int,
    val hasUnresolvedSave: Boolean,
    val active: Boolean,
)

data class ChatDisplayMessage(
    val message: ChatMessage,
    val unresolvedRecord: UnresolvedSaveRecord? = null,
    val inertOutput: InertChatOutput = renderInertChatText(message.text),
)

enum class ChatNoticeTone {
    INFO,
    WARNING,
    DANGER,
    SUCCESS,
}

data class ChatNotice(
    val messageKey: String,
    val detail: String? = null,
    val tone: ChatNoticeTone = ChatNoticeTone.INFO,
)

data class ChatUiState(
    val locked: Boolean = false,
    val profileId: String? = null,
    val hostLabel: String? = null,
    val account: String? = null,
    val workspace: String = "personal",
    val vpsConnected: Boolean = false,
    val historyRequest: Long? = null,
    val historyDestination: String? = null,
    val vpsWriterMode: VpsWriterMode = VpsWriterMode.UNKNOWN,
    val defaultStoreKind: ChatStoreKind = ChatStoreKind.VPS_SQLITE,
    val conversations: List<ChatConversationSummary> = emptyList(),
    val selectedConversationScope: ChatScope? = null,
    val selectedConversationTitle: String? = null,
    val selectedConversationRevision: Long = 0L,
    val selectedMessages: List<ChatDisplayMessage> = emptyList(),
    val draftByConversation: Map<String, String> = emptyMap(),
    val loadingConversations: Boolean = false,
    val sendingMessage: Boolean = false,
    val retryingSaveMessageId: String? = null,
    val routes: List<ModelRouteProfile> = emptyList(),
    val selectedRouteId: String? = null,
    val routeValidationError: OriginRejectionReason? = null,
    val routeValidationDetail: String? = null,
    val activeTestPreview: InferencePreview? = null,
    val testingRoute: Boolean = false,
    val lastTestResult: InferenceResult? = null,
    val ollamaInspecting: Boolean = false,
    val ollamaTargetModel: String = "qwen3:0.6b",
    val ollamaInspection: VpsHostInspection? = null,
    val ollamaPlan: VpsModelPlanOutcome? = null,
    val ollamaRunningStepId: String? = null,
    val ollamaInterruptionRecovery: DownloadRecoveryInspection? = null,
    val lastNotice: ChatNotice? = null,
    val totalInferenceCalls: Int = 0,
)

/**
 * Android controller for Phases 07 and 08 (FR-018, FR-020..FR-022, FR-026, FR-035..FR-037,
 * SEC-003, SEC-005, SEC-010, SEC-011, SEC-016).
 *
 * Bridges [ChatCoordinator], [DeviceEncryptedChatStore], [VolatileMemoryChatStore], per-profile
 * [VpsSqliteChatStore], [ProviderTestCoordinator], and [VpsModelPlanner] to Compose UI.
 * All live inference and VPS operations run over the caller-supplied [RemoteCommandExecutor]
 * with zero simulated replies, zero credential logging, and zero fallback copies across stores.
 */
class AndroidChatController(
    private val isLocked: () -> Boolean,
    private val connectionExecutorProvider: (String) -> RemoteCommandExecutor?,
    storage: ProtectedStorage,
    private val onStateChanged: (ChatUiState) -> Unit,
    sharedDeviceStore: DeviceEncryptedChatStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val threadSeq = AtomicInteger(1)
    private val workerExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "mythen-chat-${threadSeq.getAndIncrement()}").apply {
            isDaemon = true
        }
    }
    private val stateLock = Any()

    private val deviceStore = sharedDeviceStore ?: DeviceEncryptedChatStore(storage)
    private val volatileStore = VolatileMemoryChatStore()
    private val vpsStoresByProfile = ConcurrentHashMap<String, VpsSqliteChatStore>()
    private val profileBindings = mutableMapOf<String, SshProfile>()
    private var historyReadGeneration: Long? = null
    private val hostVerifiedByProfile = ConcurrentHashMap<String, Boolean>()
    private val principalByProfile = ConcurrentHashMap<String, String>()
    private val workspaceByProfile = ConcurrentHashMap<String, String>()

    private val routingVpsStore = object : ChatStore {
        override val kind: ChatStoreKind = ChatStoreKind.VPS_SQLITE

        override fun listConversations(
            principal: String,
            profileId: String,
            workspace: String,
        ): StoreResult<List<ChatConversation>> =
            vpsStoreFor(profileId)?.listConversations(principal, profileId, workspace)
                ?: StoreResult.Unavailable("vps_offline")

        override fun loadConversation(scope: ChatScope): StoreResult<ChatConversation?> =
            vpsStoreFor(scope.profileId)?.loadConversation(scope)
                ?: StoreResult.Unavailable("vps_offline")

        override fun appendMessage(
            scope: ChatScope,
            expectedRevision: Long,
            message: ChatMessage,
            title: String?,
            modelRouteId: String?,
            nowMs: Long,
        ): StoreResult<ChatConversation> =
            vpsStoreFor(scope.profileId)?.appendMessage(
                scope = scope,
                expectedRevision = expectedRevision,
                message = message,
                title = title,
                modelRouteId = modelRouteId,
                nowMs = nowMs,
            ) ?: StoreResult.Unavailable("vps_offline")

        override fun queryMessage(scope: ChatScope, messageId: String): StoreResult<MessageLookup> =
            vpsStoreFor(scope.profileId)?.queryMessage(scope, messageId)
                ?: StoreResult.Unavailable("vps_offline")

        override fun deleteConversation(
            scope: ChatScope,
            expectedRevision: Long?,
            authorized: Boolean,
        ): StoreResult<Boolean> =
            vpsStoreFor(scope.profileId)?.deleteConversation(scope, expectedRevision, authorized)
                ?: StoreResult.Unavailable("vps_offline")

        override fun closeConversation(
            scope: ChatScope,
            expectedRevision: Long,
            nowMs: Long,
        ): StoreResult<ChatConversation> =
            vpsStoreFor(scope.profileId)?.closeConversation(scope, expectedRevision, nowMs)
                ?: StoreResult.Unavailable("vps_offline")
    }

    private val coordinator = ChatCoordinator(
        stores = listOf(routingVpsStore, deviceStore, volatileStore),
        initialPreference = ChatStoragePreference(ChatStoreKind.VPS_SQLITE),
        clockMs = clockMs,
    )
    private val testGate = ProviderTestCoordinator(clockMs = clockMs)
    private val vpsModelPlanner = VpsModelPlanner(clockMs = clockMs)

    private var currentProfile: SshProfile? = null
    @Volatile private var generation = 0L
    private var refreshId = 0L
    private fun ChatScope.isCurrent() = profileId == currentProfileId &&
        principal == currentAccount && workspace == currentWorkspace

    private fun ChatScope.isRestored() = storeKind == ChatStoreKind.DEVICE_ENCRYPTED &&
        principal == "local-owner" && profileId == "local-device" && workspace == "personal"

    fun matchesProfile(profile: SshProfile): Boolean = synchronized(stateLock) {
        currentProfile == profile
    }

    private var currentProfileId: String? = null
    private var currentHostLabel: String? = null
    private var currentAccount: String? = null
    private var currentWorkspace: String = "personal"

    private val cachedConversations = linkedMapOf<ChatScope, ChatConversation>()
    private val pendingEmptyConversations = linkedMapOf<ChatScope, String>()
    private var selectedConversationScope: ChatScope? = null
    private val drafts = mutableMapOf<ChatScope, String>()

    private val routesByProfile = mutableMapOf<String, MutableList<ModelRouteProfile>>()
    private val selectedRouteIdByProfile = mutableMapOf<String, String>()

    private var loadingConversations: Boolean = false
    private var sendingMessage: Boolean = false
    private var retryingSaveMessageId: String? = null
    private var routeValidationError: OriginRejectionReason? = null
    private var routeValidationDetail: String? = null
    private var activeTestPreview: InferencePreview? = null
    private var testingRoute: Boolean = false
    private var lastTestResult: InferenceResult? = null
    private var ollamaInspecting: Boolean = false
    private var ollamaTargetModel: String = "qwen3:0.6b"
    private var ollamaInspection: VpsHostInspection? = null
    private var ollamaPlan: VpsModelPlanOutcome? = null
    private var ollamaRunningStepId: String? = null
    private var ollamaInterruptionRecovery: DownloadRecoveryInspection? = null
    private var lastNotice: ChatNotice? = null

    @Volatile
    private var destroyed: Boolean = false

    @Volatile
    private var latestState: ChatUiState = ChatUiState()

    val state: ChatUiState
        get() = latestState

    // Keep each chain of writes and inference on the exact SSH handle selected at dispatch.
    private val workerConnection = ThreadLocal<Pair<String, RemoteCommandExecutor>?>()

    private fun execute(work: () -> Unit) {
        val ticket = generation
        val profile = currentProfileId
        val connection = profile?.let { boundExecutor(it) }
        workerExecutor.execute worker@{
            if (ticket != generation || destroyed || isLocked()) return@worker
            if (profile != null && connection != null) workerConnection.set(profile to connection)
            try {
                work()
            } finally {
                workerConnection.remove()
            }
        }
    }

    private fun boundExecutor(profileId: String): RemoteCommandExecutor? {
        if (hostVerifiedByProfile[profileId] != true || profileId != currentProfileId) return null
        val ticket = generation
        val link = connectionExecutorProvider(profileId) ?: return null
        return RemoteCommandExecutor { command, stdin, timeout, limit ->
            check(!destroyed && ticket == generation && !isLocked()) { "stale_connection" }
            link.run(command, stdin, timeout, limit)
        }
    }

    private fun invalidateTasks() {
        generation++
        historyReadGeneration = null
        refreshId++
        loadingConversations = false
        sendingMessage = false
        retryingSaveMessageId = null
        testingRoute = false
        ollamaInspecting = false
        ollamaRunningStepId = null
        ollamaPlan = null
        ollamaInspection = null
        activeTestPreview = null
    }

    fun selectProfile(
        profile: SshProfile,
        hostVerified: Boolean = profile.pin != null,
        workspace: String = "personal",
    ) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val snapshot = synchronized(stateLock) {
            invalidateTasks()
            val previous = profileBindings.put(profile.id, profile.copy(savedKeyName = null, savedKeyUri = null))
            if (previous != null && (previous.target != profile.target || previous.pin != profile.pin)) {
                routesByProfile.remove(profile.id)
                selectedRouteIdByProfile.remove(profile.id)
                drafts.keys.removeAll { it.profileId == profile.id }
                pendingEmptyConversations.keys.removeAll { it.profileId == profile.id }
                selectedConversationScope = null
            }
            vpsStoresByProfile.remove(profile.id)
            clearRemoteView()
            currentProfile = profile
            currentProfileId = profile.id
            currentHostLabel = profile.label
            currentAccount = profile.target.account
            currentWorkspace = workspace
            hostVerifiedByProfile[profile.id] = hostVerified && profile.pin != null
            principalByProfile[profile.id] = profile.target.account
            workspaceByProfile[profile.id] = workspace
            ensureDefaultRoutesLocked(profile.id)

            // Clear stale cross-profile test previews or Ollama inspections when switching hosts.
            lastNotice = null
            activeTestPreview = null
            lastTestResult = null
            routeValidationError = null
            routeValidationDetail = null
            ollamaInspection = null
            ollamaPlan = null
            ollamaInterruptionRecovery = null

            val matchingCurrent = selectedConversationScope?.isCurrent() == true
            if (!matchingCurrent) {
                selectedConversationScope = null
            }
            loadingConversations = true
            buildStateLocked()
        }
        emitOnMain(snapshot)
        refreshConversations()
    }

    private fun clearRemoteView() {
        cachedConversations.keys.removeAll { it.storeKind == ChatStoreKind.VPS_SQLITE }
        if (selectedConversationScope?.storeKind == ChatStoreKind.VPS_SQLITE &&
            selectedConversationScope !in pendingEmptyConversations
        ) selectedConversationScope = null
    }

    /** Always obtain an explicit choice on this connection, including after a profile restore. */
    fun loadVpsHistory(request: Long?) {
        synchronized(stateLock) {
            if (request == null || request != generation || destroyed || isLocked()) return
            val profile = currentProfile ?: return
            if (profile.pin == null || boundExecutor(profile.id) == null) return
            historyReadGeneration = request
        }
        refreshConversations()
    }

    fun refreshConversations() {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val profileId: String
        val principal: String
        val workspace: String
        val ticket: Long
        val readRemote: Boolean
        synchronized(stateLock) {
            ticket = ++refreshId
            readRemote = historyReadGeneration == generation
            profileId = currentProfileId ?: "local-device"
            principal = currentAccount ?: "local-owner"
            workspace = currentWorkspace
            loadingConversations = true
            emitOnMain(buildStateLocked())
        }

        val operation = generation
        execute {
            val devRes = deviceStore.listConversations(principal, profileId, workspace)
            val restored = deviceStore.listConversations("local-owner", "local-device", "personal")
            val volRes = volatileStore.listConversations(principal, profileId, workspace)
            val executorAvailable = connectionExecutorProvider(profileId) != null
            val vpsRes = if (readRemote && executorAvailable) {
                vpsStoreFor(profileId)?.listConversations(principal, profileId, workspace)
            } else {
                null
            }

            val snapshot = synchronized(stateLock) {
                if (operation != generation || ticket != refreshId || destroyed || isLocked()) {
                    return@execute
                } else {
                    cachedConversations.keys.removeAll {
                        it.isRestored() || (it.profileId == profileId &&
                            (it.storeKind != ChatStoreKind.VPS_SQLITE || vpsRes is StoreResult.Ok || !executorAvailable))
                    }
                    if (!executorAvailable) {
                        historyReadGeneration = null
                        clearRemoteView()
                    }
                    if (restored is StoreResult.Ok) restored.value.forEach { cachedConversations[it.scope] = it }
                    if (devRes is StoreResult.Ok) {
                        devRes.value.forEach { cachedConversations[it.scope] = it }
                    }
                    if (volRes is StoreResult.Ok) {
                        volRes.value.forEach { cachedConversations[it.scope] = it }
                    }
                    if (vpsRes is StoreResult.Ok) {
                        vpsRes.value.forEach { cachedConversations[it.scope] = it }
                    }
                    loadingConversations = false
                    if (selectedConversationScope == null) {
                        selectedConversationScope = cachedConversations.keys
                            .firstOrNull { it.isCurrent() }
                            ?: pendingEmptyConversations.keys.firstOrNull { it.isCurrent() }
                    }
                    if (vpsRes != null && vpsRes !is StoreResult.Ok) {
                        lastNotice = ChatNotice(
                            messageKey = "vps_load_issue",
                            detail = describeStoreResult(vpsRes),
                            tone = ChatNoticeTone.WARNING,
                        )
                    }
                    buildStateLocked()
                }
            }
            emitOnMain(snapshot)
        }
    }

    /**
     * Updates default store preference for FUTURE conversations only (FR-035).
     * Never relocates or modifies any existing conversations or unresolved saves.
     */
    fun setDefaultStorePreference(nextKind: ChatStoreKind) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val snapshot = synchronized(stateLock) {
            coordinator.setDefaultStorePreference(nextKind)
            lastNotice = ChatNotice("pref_updated", tone = ChatNoticeTone.INFO)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun createConversation(
        title: String? = null,
        storeKind: ChatStoreKind? = null,
    ): ChatScope? {
        if (isLocked()) {
            emitLockedNotice()
            return null
        }
        val snapshot: ChatUiState
        val createdScope: ChatScope
        synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            val principal = currentAccount ?: return null
            val convId = "chat-${UUID.randomUUID()}"
            createdScope = coordinator.newConversationScope(
                principal = principal,
                profileId = profileId,
                workspace = currentWorkspace,
                conversationId = convId,
                explicitStoreKind = storeKind,
            )
            pendingEmptyConversations[createdScope] = title?.trim().orEmpty().ifEmpty { "Chat" }
            selectedConversationScope = createdScope
            lastNotice = null
            snapshot = buildStateLocked()
        }
        emitOnMain(snapshot)
        return createdScope
    }

    fun selectConversation(scope: ChatScope) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val snapshot = synchronized(stateLock) {
            if (!scope.isCurrent() && !scope.isRestored()) return
            if (scope !in cachedConversations && scope !in pendingEmptyConversations) return
            selectedConversationScope = scope
            lastNotice = null
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun closeConversation(scope: ChatScope) {
        val revision = synchronized(stateLock) {
            if (isLocked() || sendingMessage || scope != selectedConversationScope) return
            if (!scope.isCurrent() && !scope.isRestored()) return
            if (!drafts[scope].isNullOrBlank() || coordinator.allUnresolvedSaves().any { it.scope == scope }) return
            cachedConversations[scope]?.takeIf { it.active }?.revision ?: return
        }
        val operation = generation
        execute {
            val result = coordinator.storeFor(scope.storeKind)?.closeConversation(scope, revision)
            val snapshot = synchronized(stateLock) {
                if (operation != generation) return@execute
                if (result is StoreResult.Ok) {
                    cachedConversations[scope] = result.value
                    lastNotice = null
                } else {
                    lastNotice = ChatNotice("save_retry_failed", tone = ChatNoticeTone.WARNING)
                }
                buildStateLocked()
            }
            emitOnMain(snapshot)
        }
    }

    fun updateDraft(conversationId: String, text: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            val scope = selectedConversationScope ?: if (conversationId == "pending") {
                createConversation() ?: return
            } else return
            if (!scope.isCurrent() || (conversationId != "pending" && scope.conversationId != conversationId)) return
            drafts[scope] = text
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    /**
     * Sends a single user prompt through the selected VPS route and saves both user and assistant
     * messages to the conversation's bound store.
     *
     * If saving the received assistant reply fails, preserves the reply in [SaveState.UNRESOLVED_SAVE]
     * bound strictly to its original store so [retrySave] retries only storage with zero duplicate inference.
     */
    fun sendMessage(
        promptText: String? = null,
        expectedScope: ChatScope? = state.selectedConversationScope,
        expectedRouteId: String? = state.selectedRouteId,
    ) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val profileId: String
        val scope: ChatScope
        val route: ModelRouteProfile
        val expectedRevision: Long
        val textToSend: String
        val title: String?
        val approvedOrigin: com.mythen.core.chat.NormalizedOrigin

        synchronized(stateLock) {
            profileId = currentProfileId ?: return
            if (sendingMessage || expectedScope != selectedConversationScope ||
                expectedRouteId != selectedRouteIdByProfile[profileId]) return
            scope = selectedConversationScope ?: run {
                val principal = currentAccount ?: return
                coordinator.newConversationScope(
                    principal = principal,
                    profileId = profileId,
                    workspace = currentWorkspace,
                    conversationId = "chat-${UUID.randomUUID()}",
                ).also {
                    pendingEmptyConversations[it] = "Chat"
                    selectedConversationScope = it
                }
            }
            if (!scope.isCurrent() || cachedConversations[scope]?.active == false) return
            val rawDraft = promptText ?: drafts[scope].orEmpty()
            textToSend = rawDraft.trim()
            if (textToSend.isEmpty()) return

            route = selectedRouteLocked(profileId) ?: run {
                lastNotice = ChatNotice("no_route", tone = ChatNoticeTone.WARNING)
                emitOnMain(buildStateLocked())
                return
            }

            val originCheck = OriginValidator.validate(route.baseUrl, route.preset)
            if (originCheck !is OriginCheckResult.Valid) {
                val rej = originCheck as OriginCheckResult.Rejected
                routeValidationError = rej.reason
                routeValidationDetail = rej.detail
                lastNotice = ChatNotice("route_invalid", rej.detail, ChatNoticeTone.DANGER)
                emitOnMain(buildStateLocked())
                return
            }
            approvedOrigin = originCheck.origin

            if (boundExecutor(profileId) == null) {
                lastNotice = ChatNotice("vps_offline", tone = ChatNoticeTone.WARNING)
                emitOnMain(buildStateLocked())
                return
            }

            expectedRevision = cachedConversations[scope]?.revision ?: 0L
            title = cachedConversations[scope]?.title ?: pendingEmptyConversations[scope]
            sendingMessage = true
            lastNotice = null
            emitOnMain(buildStateLocked())
        }

        val userMsgId = "usr-${UUID.randomUUID()}"
        val assistantMsgId = "ast-${UUID.randomUUID()}"
        val priorHistory = synchronized(stateLock) {
            cachedConversations[scope]?.messages.orEmpty()
                .filter { it.saveState == SaveState.SAVED || it.saveState == SaveState.INCOMPLETE_STREAM }
                .map { ChatPromptMessage(it.role, it.text) }
        }

        val operation = generation
        val volatileTicket = coordinator.volatileGeneration
        execute {
            val turnOutcome = coordinator.sendTurn(
                scope = scope,
                expectedRevision = expectedRevision,
                userMessageId = userMsgId,
                userText = textToSend,
                assistantMessageId = assistantMsgId,
                generation = volatileTicket,
                route = route,
                title = title,
            ) {
                val messages = priorHistory + ChatPromptMessage(ChatRole.USER, textToSend)
                executeInferenceViaVps(profileId, route, approvedOrigin, messages)
            }

            val reloaded = if (turnOutcome is ChatTurnOutcome.InferenceRejectedOrFailed ||
                turnOutcome is ChatTurnOutcome.ReplyReceivedSaveFailed) load(scope) else null
            val snapshot = synchronized(stateLock) {
                if (operation != generation) return@execute
                if (reloaded != null) cachedConversations[scope] = reloaded
                sendingMessage = false
                when (turnOutcome) {
                    is ChatTurnOutcome.Saved -> {
                        pendingEmptyConversations.remove(scope)
                        cachedConversations[scope] = turnOutcome.conversation
                        drafts.remove(scope)
                        lastNotice = if (turnOutcome.inferenceResult.incomplete) {
                            ChatNotice("incomplete_saved", tone = ChatNoticeTone.WARNING)
                        } else {
                            null
                        }
                    }
                    is ChatTurnOutcome.ReplyReceivedSaveFailed -> {
                        // Reload conversation so user message (if committed) is up to date alongside unresolved assistant message.
                        if (reloaded != null) pendingEmptyConversations.remove(scope)
                        drafts.remove(scope)
                        lastNotice = ChatNotice(
                            messageKey = "save_failed",
                            detail = turnOutcome.unresolved.failureReason,
                            tone = ChatNoticeTone.DANGER,
                        )
                    }
                    is ChatTurnOutcome.RejectedBeforeInference -> {
                        lastNotice = ChatNotice(
                            messageKey = "rejected_before_inference",
                            detail = turnOutcome.reason,
                            tone = ChatNoticeTone.DANGER,
                        )
                    }
                    is ChatTurnOutcome.InferenceRejectedOrFailed -> {
                        drafts.remove(scope)
                        lastNotice = ChatNotice(
                            messageKey = "inference_rejected",
                            detail = turnOutcome.inferenceResult.errorMessage
                                ?: turnOutcome.inferenceResult.errorCode
                                ?: turnOutcome.inferenceResult.outcome.name,
                            tone = ChatNoticeTone.DANGER,
                        )
                    }
                }
                buildStateLocked()
            }
            emitOnMain(snapshot)
        }
    }

    /**
     * Retries saving a previously received assistant message ONLY to its original store (reply_then_failed_save).
     * Queries the target store first and performs ZERO duplicate model inference.
     */
    fun retrySave(conversationId: String, messageId: String) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val unresolved: UnresolvedSaveRecord
        synchronized(stateLock) {
            unresolved = coordinator.allUnresolvedSaves()
                .firstOrNull { it.scope == selectedConversationScope && it.scope.isCurrent() && it.scope.conversationId == conversationId && it.message.messageId == messageId }
                ?: return
            if (retryingSaveMessageId != null) return
            retryingSaveMessageId = messageId
            emitOnMain(buildStateLocked())
        }

        val operation = generation
        execute {

            val retryResult = coordinator.retrySave(unresolved.scope, messageId)
            val reloaded = if (retryResult is RetrySaveOutcome.Conflict || retryResult is RetrySaveOutcome.ConfirmedAlreadyCommitted) load(unresolved.scope) else null
            val snapshot = synchronized(stateLock) {
                if (operation != generation) return@execute
                retryingSaveMessageId = null
                when (retryResult) {
                    is RetrySaveOutcome.SavedNow -> {
                        cachedConversations[unresolved.scope] = retryResult.conversation
                        lastNotice = ChatNotice("save_retried_ok", tone = ChatNoticeTone.SUCCESS)
                    }
                    is RetrySaveOutcome.ConfirmedAlreadyCommitted -> {
                        val committedConv = retryResult.conversation
                        if (committedConv != null) {
                            cachedConversations[unresolved.scope] = committedConv
                        } else {
                            if (reloaded != null) cachedConversations[unresolved.scope] = reloaded
                        }
                        lastNotice = ChatNotice("save_already_committed", tone = ChatNoticeTone.SUCCESS)
                    }
                    is RetrySaveOutcome.StillUnresolved -> {
                        lastNotice = ChatNotice(
                            messageKey = "save_retry_failed",
                            detail = retryResult.reason,
                            tone = ChatNoticeTone.WARNING,
                        )
                    }
                    is RetrySaveOutcome.Conflict -> {
                        if (reloaded != null) cachedConversations[unresolved.scope] = reloaded
                        lastNotice = ChatNotice(
                            messageKey = "save_retry_failed",
                            detail = retryResult.reason,
                            tone = ChatNoticeTone.DANGER,
                        )
                    }
                    is RetrySaveOutcome.NotFound -> {
                        lastNotice = ChatNotice("save_retry_failed", retryResult.reason, ChatNoticeTone.WARNING)
                    }
                }
                buildStateLocked()
            }
            emitOnMain(snapshot)
        }
    }

    fun selectRoute(routeId: String) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return
            val list = routesByProfile[profileId].orEmpty()
            if (list.any { it.id == routeId }) {
                selectedRouteIdByProfile[profileId] = routeId
                routeValidationError = null
                routeValidationDetail = null
                activeTestPreview = null
                lastTestResult = null
            }
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    /**
     * Validates and updates a model route destination (SEC-011).
     * Any origin change clears existing credential bindings and verification metadata.
     */
    fun saveRoute(
        routeId: String?,
        preset: ProviderPreset,
        baseUrl: String,
        model: String,
        credentialRefName: String?,
    ): Boolean {
        if (isLocked()) {
            emitLockedNotice()
            return false
        }
        val trimmedUrl = baseUrl.trim()
        val trimmedModel = model.trim()
        val trimmedRef = credentialRefName?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmedRef != null && !trimmedRef.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,127}"))) {
            synchronized(stateLock) {
                routeValidationError = OriginRejectionReason.MISSING_CREDENTIAL_REF
                emitOnMain(buildStateLocked())
            }
            return false
        }

        val originCheck = OriginValidator.validate(trimmedUrl, preset)
        if (originCheck is OriginCheckResult.Rejected) {
            val snapshot = synchronized(stateLock) {
                routeValidationError = originCheck.reason
                routeValidationDetail = originCheck.detail
                buildStateLocked()
            }
            emitOnMain(snapshot)
            return false
        }

        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return false
            val routes = routesByProfile.getOrPut(profileId) { mutableListOf() }
            val existingIdx = if (routeId != null) routes.indexOfFirst { it.id == routeId } else -1

            if (routeId != null && existingIdx < 0) return false
            if (existingIdx >= 0) {
                val existing = routes[existingIdx]
                when (
                    val upd = OriginValidator.updateDestination(
                        current = existing,
                        newBaseUrl = trimmedUrl,
                        newPreset = preset,
                        newModel = trimmedModel,
                    )
                ) {
                    is DestinationUpdateResult.Rejected -> {
                        routeValidationError = upd.reason
                        routeValidationDetail = upd.detail
                        return false
                    }
                    is DestinationUpdateResult.Updated -> {
                        // If origin changed, ignore prior credential binding unless user explicitly supplied a fresh one.
                        val effectiveCred = if (upd.originChanged && trimmedRef == existing.credentialRefName) {
                            null
                        } else {
                            trimmedRef
                        }
                        val nextRoute = try {
                            upd.route.copy(
                                credentialRefName = effectiveCred,
                                requiresCredential = preset !in setOf(ProviderPreset.OLLAMA, ProviderPreset.CUSTOM_COMPATIBLE) || effectiveCred != null,
                                verifiedAtMs = upd.route.verifiedAtMs.takeIf { existing.credentialRefName == effectiveCred },
                                lastVerifiedModelId = upd.route.lastVerifiedModelId.takeIf { existing.credentialRefName == effectiveCred },
                            )
                        } catch (ex: IllegalArgumentException) {
                            routeValidationError = OriginRejectionReason.MISSING_CREDENTIAL_REF
                            routeValidationDetail = ex.message
                            return false
                        }
                        routes[existingIdx] = nextRoute
                        selectedRouteIdByProfile[profileId] = nextRoute.id
                        routeValidationError = null
                        routeValidationDetail = null
                        activeTestPreview = null
                        lastNotice = if (upd.originChanged && existing.credentialRefName != null) {
                            ChatNotice("route_origin_cleared_cred", tone = ChatNoticeTone.WARNING)
                        } else {
                            ChatNotice("route_saved", tone = ChatNoticeTone.SUCCESS)
                        }
                    }
                }
            } else {
                val newRoute = try {
                    ModelRouteProfile(
                        id = "route-${UUID.randomUUID()}",
                        preset = preset,
                        baseUrl = trimmedUrl,
                        model = trimmedModel,
                        credentialRefName = trimmedRef,
                        requiresCredential = preset !in setOf(ProviderPreset.OLLAMA, ProviderPreset.CUSTOM_COMPATIBLE) || trimmedRef != null,
                    )
                } catch (ex: IllegalArgumentException) {
                    routeValidationError = OriginRejectionReason.INVALID_MODEL_IDENTIFIER
                    routeValidationDetail = ex.message
                    return false
                }
                routes.add(newRoute)
                selectedRouteIdByProfile[profileId] = newRoute.id
                routeValidationError = null
                routeValidationDetail = null
                activeTestPreview = null
                lastNotice = ChatNotice("route_saved", tone = ChatNoticeTone.SUCCESS)
            }
            buildStateLocked()
        }
        emitOnMain(snapshot)
        return true
    }

    fun prepareRouteTestPreview(routeId: String): InferencePreview? {
        if (isLocked()) {
            emitLockedNotice()
            return null
        }
        val preview: InferencePreview
        val snapshot = synchronized(stateLock) {
            val profileId = currentProfileId ?: return null
            val route = routesByProfile[profileId]?.firstOrNull { it.id == routeId } ?: return null
            val hostLabel = currentProfile?.let { "${it.label} · ${it.target.account}@${it.target.host}:${it.target.port}" } ?: profileId
            val owner = currentAccount ?: "vps-user"
            val res = testGate.prepareTestPreview(
                route = route,
                executionHost = hostLabel,
                credentialOwner = owner,
            )
            if (res.isFailure) {
                val msg = res.exceptionOrNull()?.message ?: "invalid_route"
                routeValidationDetail = msg
                lastNotice = ChatNotice("route_invalid", msg, ChatNoticeTone.DANGER)
                emitOnMain(buildStateLocked())
                return null
            }
            preview = res.getOrThrow()
            activeTestPreview = preview
            lastTestResult = null
            buildStateLocked()
        }
        emitOnMain(snapshot)
        return preview
    }

    fun cancelRouteTestPreview(previewId: String) {
        if (isLocked()) return
        val snapshot = synchronized(stateLock) {
            if (activeTestPreview?.previewId != previewId) return
            testGate.cancelTestPreview(previewId)
            activeTestPreview = null
            lastNotice = ChatNotice("test_cancelled", tone = ChatNoticeTone.INFO)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun approveAndRunRouteTest(previewId: String, routeId: String) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val profileId: String
        val route: ModelRouteProfile
        synchronized(stateLock) {
            profileId = currentProfileId ?: return
            if (testingRoute || activeTestPreview?.previewId != previewId) return
            route = routesByProfile[profileId]?.firstOrNull { it.id == routeId } ?: return
            if (connectionExecutorProvider(profileId) == null) {
                activeTestPreview = null
                lastNotice = ChatNotice("vps_offline", tone = ChatNoticeTone.WARNING)
                emitOnMain(buildStateLocked())
                return
            }
            testingRoute = true
            emitOnMain(buildStateLocked())
        }

        val operation = generation
        execute {

            val outcome = testGate.executeApprovedTest(
                previewId = previewId,
                currentRoute = route,
                transport = ProviderHttpTransport { req ->
                    executeRawHttpViaVps(profileId, req)
                },
            )

            val snapshot = synchronized(stateLock) {
                if (operation != generation) return@execute
                testingRoute = false
                if (activeTestPreview?.previewId != previewId || routesByProfile[profileId]?.contains(route) != true) {
                    emitOnMain(buildStateLocked())
                    return@execute
                }
                activeTestPreview = null
                when (outcome) {
                    is TestExecutionOutcome.Blocked -> {
                        lastTestResult = null
                        lastNotice = ChatNotice("test_failed", outcome.reason, ChatNoticeTone.DANGER)
                    }
                    is TestExecutionOutcome.Executed -> {
                        lastTestResult = outcome.result
                        if (outcome.result.verified) {
                            val list = routesByProfile[profileId]
                            val idx = list?.indexOfFirst { it.id == route.id } ?: -1
                            if (list != null && idx >= 0) {
                                list[idx] = outcome.updatedRoute
                            }
                            lastNotice = ChatNotice("test_verified", tone = ChatNoticeTone.SUCCESS)
                        } else {
                            lastNotice = ChatNotice(
                                "test_failed",
                                outcome.result.errorMessage ?: outcome.result.errorCode ?: outcome.result.outcome.name,
                                ChatNoticeTone.DANGER,
                            )
                        }
                    }
                }
                buildStateLocked()
            }
            emitOnMain(snapshot)
        }
    }

    fun setOllamaTargetModel(modelName: String) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val snapshot = synchronized(stateLock) {
            ollamaTargetModel = modelName.trim()
            val profileId = currentProfileId
            val insp = ollamaInspection
            if (profileId != null && insp != null) {
                ollamaPlan = vpsModelPlanner.evaluatePlan(profileId, ollamaTargetModel, insp)
            }
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun inspectOllamaCapacity(targetModelName: String = ollamaTargetModel) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val profileId: String
        val executor: RemoteCommandExecutor
        synchronized(stateLock) {
            profileId = currentProfileId ?: return
            executor = boundExecutor(profileId) ?: run {
                lastNotice = ChatNotice("vps_offline", tone = ChatNoticeTone.WARNING)
                emitOnMain(buildStateLocked())
                return
            }
            ollamaTargetModel = targetModelName.trim()
            ollamaInspecting = true
            ollamaInterruptionRecovery = null
            emitOnMain(buildStateLocked())
        }

        val operation = generation
        execute {
            val inspRes = vpsModelPlanner.inspectHost(executor)
            val snapshot = synchronized(stateLock) {
                if (operation != generation) return@execute
                ollamaInspecting = false
                if (inspRes.isSuccess) {
                    val insp = inspRes.getOrThrow()
                    ollamaInspection = insp
                    ollamaPlan = vpsModelPlanner.evaluatePlan(profileId, ollamaTargetModel, insp)
                } else {
                    lastNotice = ChatNotice(
                        "ollama_step_failed",
                        inspRes.exceptionOrNull()?.message ?: "inspect_failed",
                        ChatNoticeTone.DANGER,
                    )
                }
                buildStateLocked()
            }
            emitOnMain(snapshot)
        }
    }

    fun approveAndRunOllamaStep(step: VpsModelStep) {
        if (isLocked()) {
            emitLockedNotice()
            return
        }
        val profileId: String
        val executor: RemoteCommandExecutor
        val targetModel: String
        synchronized(stateLock) {
            profileId = currentProfileId ?: return
            val ready = ollamaPlan as? VpsModelPlanOutcome.Ready ?: return
            // Runtime and service administration stay manual. Only the current first pending
            // model step can execute, after a fresh inspection sees the prerequisites.
            if (step.kind !in setOf(VpsStepKind.MODEL_DOWNLOAD, VpsStepKind.SINGLE_REPLY_CHECK)) return
            if (ollamaRunningStepId != null || ollamaInspecting || step.disruptiveToExistingSessions ||
                ready.steps.firstOrNull { it.disposition == StepDisposition.APPROVAL_REQUIRED } !== step) return
            executor = boundExecutor(profileId) ?: run {
                lastNotice = ChatNotice("vps_offline", tone = ChatNoticeTone.WARNING)
                emitOnMain(buildStateLocked())
                return
            }
            targetModel = ollamaTargetModel
            ollamaRunningStepId = step.stepId
            emitOnMain(buildStateLocked())
        }

        val token = vpsModelPlanner.approveStep(step, profileId, targetModel)
        val operation = generation
        execute {

            when (step.kind) {
                VpsStepKind.RUNTIME_CHECK_OR_INSTALL, VpsStepKind.SERVICE_IMPACT_AND_PRIVACY -> return@execute
                VpsStepKind.MODEL_DOWNLOAD -> {
                    val dlRes = vpsModelPlanner.executeApprovedModelDownload(token, executor)
                    val recovery = if (dlRes.isFailure) {
                        vpsModelPlanner.inspectDownloadAfterInterruption(targetModel, executor)
                    } else {
                        null
                    }
                    val updatedInsp = vpsModelPlanner.inspectHost(executor).getOrNull()
                    val snapshot = synchronized(stateLock) {
                        if (operation != generation) return@execute
                        ollamaRunningStepId = null
                        ollamaInterruptionRecovery = recovery
                        if (updatedInsp != null) {
                            ollamaInspection = updatedInsp
                            ollamaPlan = vpsModelPlanner.evaluatePlan(profileId, targetModel, updatedInsp)
                        }
                        lastNotice = if (dlRes.isSuccess) {
                            ChatNotice("ollama_step_ok", targetModel, ChatNoticeTone.SUCCESS)
                        } else {
                            ChatNotice(
                                "ollama_step_failed",
                                dlRes.exceptionOrNull()?.message ?: "download_interrupted",
                                ChatNoticeTone.WARNING,
                            )
                        }
                        buildStateLocked()
                    }
                    emitOnMain(snapshot)
                }
                VpsStepKind.SINGLE_REPLY_CHECK -> {
                    val ollamaRoute = ModelRouteProfile(
                        id = "local-ollama-$profileId",
                        preset = ProviderPreset.OLLAMA,
                        baseUrl = "http://127.0.0.1:11434",
                        model = targetModel,
                        credentialRefName = null,
                        requiresCredential = false,
                    )
                    val hostInsp = vpsModelPlanner.inspectHost(executor).getOrNull()
                    val localActive = hostInsp?.runtime?.daemonRunning == true
                    val outcome = vpsModelPlanner.verifyApprovedLocalReply(
                        token = token,
                        route = ollamaRoute,
                        transport = ProviderHttpTransport { req ->
                            executeRawHttpViaVps(profileId, req)
                        },
                        localExecutionActiveOnVps = localActive,
                    )
                    val snapshot = synchronized(stateLock) {
                        if (operation != generation) return@execute
                        ollamaRunningStepId = null
                        if (hostInsp != null) {
                            ollamaInspection = hostInsp
                            ollamaPlan = vpsModelPlanner.evaluatePlan(profileId, targetModel, hostInsp)
                        }
                        when (outcome) {
                            is TestExecutionOutcome.Blocked -> {
                                lastNotice = ChatNotice("test_failed", outcome.reason, ChatNoticeTone.DANGER)
                            }
                            is TestExecutionOutcome.Executed -> {
                                lastTestResult = outcome.result
                                if (outcome.result.verified) {
                                    val routes = routesByProfile.getOrPut(profileId) { mutableListOf() }
                                    val idx = routes.indexOfFirst { it.id == ollamaRoute.id }
                                    if (idx >= 0) {
                                        routes[idx] = outcome.updatedRoute
                                    } else {
                                        routes.add(outcome.updatedRoute)
                                    }
                                    selectedRouteIdByProfile[profileId] = outcome.updatedRoute.id
                                    lastNotice = ChatNotice("test_verified", tone = ChatNoticeTone.SUCCESS)
                                } else {
                                    lastNotice = ChatNotice(
                                        "test_failed",
                                        outcome.result.errorMessage ?: outcome.result.errorCode ?: outcome.result.outcome.name,
                                        ChatNoticeTone.DANGER,
                                    )
                                }
                            }
                        }
                        buildStateLocked()
                    }
                    emitOnMain(snapshot)
                }
            }
        }
    }

    /**
     * Wipes volatile in-memory transcripts and drafts on lock or background (SEC-016).
     */
    fun onLockOrBackground() {
        val snapshot = synchronized(stateLock) {
            invalidateTasks()
            coordinator.wipeVolatileState()
            clearRemoteView()
            val volatileScopes = cachedConversations.keys
                .filter { it.storeKind == ChatStoreKind.VOLATILE }
                .toList()
            for (vs in volatileScopes) {
                cachedConversations.remove(vs)
                drafts.remove(vs)
            }
            val pendingVol = pendingEmptyConversations.keys
                .filter { it.storeKind == ChatStoreKind.VOLATILE }
                .toList()
            for (pv in pendingVol) {
                pendingEmptyConversations.remove(pv)
                drafts.remove(pv)
            }
            if (selectedConversationScope?.storeKind == ChatStoreKind.VOLATILE) {
                selectedConversationScope = cachedConversations.keys
                    .firstOrNull { it.profileId == currentProfileId }
            }
            activeTestPreview = null
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    fun destroy() {
        destroyed = true
        onLockOrBackground()
        workerExecutor.shutdownNow()
    }

    private fun executeInferenceViaVps(
        profileId: String,
        route: ModelRouteProfile,
        approvedOrigin: com.mythen.core.chat.NormalizedOrigin,
        messages: List<ChatPromptMessage>,
    ): InferenceResult {
        val built = when (val builtRes = ProviderRequestBuilder.build(route, approvedOrigin, messages)) {
            is RequestBuildResult.Ready -> builtRes.request
            is RequestBuildResult.Rejected -> {
                return InferenceResult(
                    outcome = InferenceOutcome.ERROR,
                    text = "",
                    requestedModel = route.model,
                    errorCode = builtRes.reason.name,
                    errorMessage = builtRes.detail,
                    possibleCharge = route.requiresCredential,
                )
            }
        }
        val raw = executeRawHttpViaVps(profileId, built)
        return ProviderResponseParser.parse(route, approvedOrigin, raw)
    }

    private fun executeRawHttpViaVps(
        profileId: String,
        request: com.mythen.core.chat.BuiltProviderRequest,
    ): RawProviderResponse {
        val executor = workerConnection.get()?.takeIf { it.first == profileId }?.second
            ?: return RawProviderResponse(
                httpStatus = 0,
                body = "",
                transportError = "vps_offline",
            )
        val invocation = ProviderRequestBuilder.buildVpsHttpInvocation(request)
        val execOut = try {
            executor.run(invocation.command, invocation.stdinBytes, 60_000L, 262_144)
        } catch (ex: Exception) {
            return RawProviderResponse(
                httpStatus = 0,
                body = "",
                transportError = "ssh_exec_failed",
            )
        }
        if (execOut.exitCode != 0 || execOut.truncated) {
            return RawProviderResponse(httpStatus = 0, body = "", transportError = "incomplete_vps_response")
        }
        val stdoutStr = execOut.stdoutText().trim()
        if (stdoutStr.isEmpty()) {
            return RawProviderResponse(
                httpStatus = 0,
                body = "",
                transportError = "empty_vps_http_output_exit_${execOut.exitCode}",
            )
        }
        val obj = try {
            JSONObject(stdoutStr)
        } catch (_: Exception) {
            null
        } ?: return RawProviderResponse(
            httpStatus = 0,
            body = "",
            transportError = "malformed_vps_http_envelope",
        )

        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            val err = obj.optString("error", "transport_error").ifBlank { "transport_error" }
            return if (err == "redirect_rejected") {
                RawProviderResponse(
                    httpStatus = if (obj.has("status") && !obj.isNull("status")) obj.optInt("status", 302) else 302,
                    body = "",
                    redirectedFromUrl = "redirect_rejected",
                )
            } else {
                RawProviderResponse(
                    httpStatus = 0,
                    body = "",
                    transportError = if (err == "missing_credential_ref") err else "provider_transport_error",
                )
            }
        }
        val status = obj.optInt("status", 502).takeIf { it in 100..599 } ?: 502
        val body = obj.optString("body", "")
        val finalUrl = if (obj.has("final_url") && !obj.isNull("final_url")) obj.optString("final_url") else null
        val truncated = obj.optBoolean("truncated", false)
        return RawProviderResponse(
            httpStatus = status,
            body = body,
            finalUrl = finalUrl,
            streamTruncated = truncated,
        )
    }

    private fun load(scope: ChatScope): ChatConversation? =
        (coordinator.storeFor(scope.storeKind)?.loadConversation(scope) as? StoreResult.Ok)?.value

    private fun vpsStoreFor(profileId: String): VpsSqliteChatStore? {
        if (connectionExecutorProvider(profileId) == null) return null
        return synchronized(stateLock) {
            val verifiedProfile = profileBindings[profileId]?.takeIf {
                profileId == currentProfileId && hostVerifiedByProfile[profileId] == true && it.pin != null
            } ?: return null
            vpsStoresByProfile.getOrPut(profileId) {
                val dynamicExecutor = com.mythen.core.chat.RemoteCommandExecutor { command, stdin, timeoutMs, maxOutputBytes ->
                    val live = workerConnection.get()?.takeIf { it.first == profileId }?.second
                        ?: throw IllegalStateException("vps_offline")
                    live.run(command, stdin, timeoutMs, maxOutputBytes)
                }
                VpsSqliteChatStore(
                    executor = dynamicExecutor,
                    verifiedProfile = verifiedProfile,
                    accessValidator = { principal, pid, workspace ->
                        val verified = hostVerifiedByProfile[pid] ?: false
                        val expectedPrincipal = principalByProfile[pid]
                        val expectedWorkspace = workspaceByProfile[pid]
                        VpsAccessState(
                            hostVerified = verified,
                            accountAuthorized = pid == profileId && principal == expectedPrincipal && workspace == expectedWorkspace,
                            revoked = false,
                            verifiedPrincipal = expectedPrincipal ?: principal,
                            verifiedWorkspace = expectedWorkspace ?: workspace,
                        )
                    },
                )
            }
        }
    }

    private fun ensureDefaultRoutesLocked(profileId: String) {
        val list = routesByProfile.getOrPut(profileId) {
            mutableListOf(
                ModelRouteProfile(
                    id = "preset-openai-$profileId",
                    preset = ProviderPreset.OPENAI,
                    baseUrl = "https://api.openai.com",
                    model = "gpt-5-mini",
                    credentialRefName = "OPENAI_API_KEY",
                    requiresCredential = true,
                ),
                ModelRouteProfile(
                    id = "preset-anthropic-$profileId",
                    preset = ProviderPreset.ANTHROPIC,
                    baseUrl = "https://api.anthropic.com",
                    model = "claude-sonnet-4",
                    credentialRefName = "ANTHROPIC_API_KEY",
                    requiresCredential = true,
                ),
                ModelRouteProfile(
                    id = "preset-gemini-$profileId",
                    preset = ProviderPreset.GEMINI,
                    baseUrl = "https://generativelanguage.googleapis.com",
                    model = "gemini-2.5-flash",
                    credentialRefName = "GEMINI_API_KEY",
                    requiresCredential = true,
                ),
                ModelRouteProfile(
                    id = "preset-ollama-$profileId",
                    preset = ProviderPreset.OLLAMA,
                    baseUrl = "http://127.0.0.1:11434",
                    model = "qwen3:0.6b",
                    credentialRefName = null,
                    requiresCredential = false,
                ),
            )
        }
        if (selectedRouteIdByProfile[profileId] == null && list.isNotEmpty()) {
            selectedRouteIdByProfile[profileId] = list.first().id
        }
    }

    private fun selectedRouteLocked(profileId: String): ModelRouteProfile? {
        val list = routesByProfile[profileId] ?: return null
        val id = selectedRouteIdByProfile[profileId]
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    private fun buildStateLocked(): ChatUiState {
        val profileId = currentProfileId
        val connected = profileId != null && connectionExecutorProvider(profileId) != null
        val writerMode = if (profileId != null && connected) {
            vpsStoresByProfile[profileId]?.writerMode ?: VpsWriterMode.UNKNOWN
        } else {
            VpsWriterMode.UNKNOWN
        }

        val unresolvedList = coordinator.allUnresolvedSaves()
        val summaries = mutableListOf<ChatConversationSummary>()
        for ((scope, conv) in cachedConversations) {
            if (!scope.isCurrent() && !scope.isRestored()) continue
            val hasUnresolved = unresolvedList.any { it.scope == scope }
            summaries.add(
                ChatConversationSummary(
                    scope = scope,
                    title = conv.title,
                    revision = conv.revision,
                    updatedAtMs = conv.updatedAtMs,
                    messageCount = conv.messages.size + unresolvedList.count { u ->
                        u.scope == scope && conv.messages.none { m -> m.messageId == u.message.messageId }
                    },
                    hasUnresolvedSave = hasUnresolved,
                    active = conv.active,
                ),
            )
        }
        for ((scope, pendingTitle) in pendingEmptyConversations) {
            if (!scope.isCurrent() && !scope.isRestored()) continue
            if (cachedConversations.containsKey(scope)) continue
            val hasUnresolved = unresolvedList.any { it.scope == scope }
            summaries.add(
                ChatConversationSummary(
                    scope = scope,
                    title = pendingTitle,
                    revision = 0L,
                    updatedAtMs = 0L,
                    messageCount = unresolvedList.count { it.scope == scope },
                    hasUnresolvedSave = hasUnresolved,
                    active = true,
                ),
            )
        }
        summaries.sortByDescending { it.updatedAtMs }

        val activeScope = selectedConversationScope
        val activeConv = activeScope?.let { cachedConversations[it] }
        val activeTitle = activeConv?.title ?: activeScope?.let { pendingEmptyConversations[it] }
        val activeMessages = if (activeScope != null) {
            val committed = activeConv?.messages.orEmpty()
            val unresolvedForScope = unresolvedList.filter { it.scope == activeScope }
            val display = committed.map { msg ->
                val matchUnresolved = unresolvedForScope.firstOrNull { it.message.messageId == msg.messageId }
                ChatDisplayMessage(
                    message = matchUnresolved?.message ?: msg,
                    unresolvedRecord = matchUnresolved,
                    inertOutput = renderInertChatText(msg.text),
                )
            }.toMutableList()
            for (u in unresolvedForScope) {
                if (committed.none { it.messageId == u.message.messageId }) {
                    display.add(
                        ChatDisplayMessage(
                            message = u.message,
                            unresolvedRecord = u,
                            inertOutput = renderInertChatText(u.message.text),
                        ),
                    )
                }
            }
            display
        } else {
            emptyList()
        }

        return ChatUiState(
            locked = isLocked(),
            profileId = profileId,
            hostLabel = currentHostLabel,
            account = currentAccount,
            workspace = currentWorkspace,
            vpsConnected = connected,
            historyRequest = generation.takeIf {
                connected && currentProfile?.pin != null && historyReadGeneration != it && !isLocked()
            },
            historyDestination = currentProfile?.target?.let { "${it.account}@${it.host}:${it.port}" },
            vpsWriterMode = writerMode,
            defaultStoreKind = coordinator.preference.defaultStoreKind,
            conversations = summaries,
            selectedConversationScope = activeScope,
            selectedConversationTitle = activeTitle,
            selectedConversationRevision = activeConv?.revision ?: 0L,
            selectedMessages = activeMessages,
            draftByConversation = drafts.filterKeys { it.isCurrent() }.mapKeys { it.key.conversationId },
            loadingConversations = loadingConversations,
            sendingMessage = sendingMessage,
            retryingSaveMessageId = retryingSaveMessageId,
            routes = profileId?.let { routesByProfile[it]?.toList() } ?: emptyList(),
            selectedRouteId = profileId?.let { selectedRouteIdByProfile[it] },
            routeValidationError = routeValidationError,
            routeValidationDetail = routeValidationDetail,
            activeTestPreview = activeTestPreview,
            testingRoute = testingRoute,
            lastTestResult = lastTestResult,
            ollamaInspecting = ollamaInspecting,
            ollamaTargetModel = ollamaTargetModel,
            ollamaInspection = ollamaInspection,
            ollamaPlan = ollamaPlan,
            ollamaRunningStepId = ollamaRunningStepId,
            ollamaInterruptionRecovery = ollamaInterruptionRecovery,
            lastNotice = lastNotice,
            totalInferenceCalls = coordinator.inferenceInvocationCount,
        ).also { latestState = it }
    }

    private fun describeStoreResult(result: StoreResult<*>): String = when (result) {
        is StoreResult.Ok -> "ok"
        is StoreResult.Conflict -> result.reason
        is StoreResult.Denied -> result.reason
        is StoreResult.ReadOnly -> result.reason
        is StoreResult.Unavailable -> result.reason
        is StoreResult.WriteFailed -> result.reason
        is StoreResult.IncompatibleSchema -> "schema_v${result.foundVersion}"
    }

    private fun emitLockedNotice() {
        val snapshot = synchronized(stateLock) {
            lastNotice = ChatNotice("locked", tone = ChatNoticeTone.WARNING)
            buildStateLocked()
        }
        emitOnMain(snapshot)
    }

    private fun emitOnMain(snapshot: ChatUiState) {
        if (destroyed || latestState !== snapshot) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onStateChanged(snapshot)
        } else {
            mainHandler.post {
                if (!destroyed && latestState === snapshot) {
                    onStateChanged(snapshot)
                }
            }
        }
    }
}
