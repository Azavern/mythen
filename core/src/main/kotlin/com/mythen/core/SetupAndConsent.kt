package com.mythen.core

interface PracticeTransport {
    fun simulateReply(prompt: String): String
    val liveCapable: Boolean get() = false
}

class SampleOnlyTransport : PracticeTransport {
    var callCount: Int = 0
        private set

    override val liveCapable: Boolean = false

    override fun simulateReply(prompt: String): String {
        callCount += 1
        val length = prompt.trim().length
        return "Sample reply #$callCount (offline simulation, $length chars processed; no host contacted)."
    }
}

class ConsentGate(private val clockMs: () -> Long) {
    private data class PendingEntry(
        val request: ConsentRequest,
        val rawFingerprint: String,
        val safeFingerprint: String,
    )

    private val pendingPreviews = linkedMapOf<String, PendingEntry>()
    private val resolvedIds = mutableSetOf<String>()
    private var activeRequestId: String? = null

    fun preview(request: ConsentRequest) {
        if (request.requestId in resolvedIds) {
            return
        }
        val entry = PendingEntry(
            request = request,
            rawFingerprint = rawBindingFingerprint(
                request.host,
                request.account,
                request.destination,
                request.operation,
                request.maskedArguments,
                request.expiresAtMs,
            ),
            safeFingerprint = safeBindingFingerprint(
                request.host,
                request.account,
                request.destination,
                request.operation,
                request.maskedArguments,
                request.expiresAtMs,
            ),
        )
        pendingPreviews[request.requestId] = entry
        activeRequestId = request.requestId
    }

    fun current(): ConsentRequest? {
        val id = activeRequestId ?: return null
        return pendingPreviews[id]?.request
    }

    fun decide(
        requestId: String,
        approve: Boolean,
        currentHost: String,
        currentAccount: String,
        currentArgs: String,
        executor: () -> Result<Int>,
    ): ConsentResult {
        if (requestId in resolvedIds) {
            return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "consent_already_resolved",
            )
        }

        val entry = pendingPreviews[requestId]
            ?: return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                messageKey = "consent_no_active_preview",
            )

        val now = clockMs()
        if (now >= entry.request.expiresAtMs) {
            resolve(requestId)
            return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.EXPIRED,
                effectCount = 0,
                recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                messageKey = "consent_expired",
            )
        }

        if (!approve) {
            resolve(requestId)
            return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "consent_refused",
            )
        }

        val expectedRaw = rawBindingFingerprint(
            currentHost,
            currentAccount,
            entry.request.destination,
            entry.request.operation,
            currentArgs,
            entry.request.expiresAtMs,
        )
        val expectedSafe = safeBindingFingerprint(
            currentHost,
            currentAccount,
            entry.request.destination,
            entry.request.operation,
            currentArgs,
            entry.request.expiresAtMs,
        )
        val contextMatches = currentHost == entry.request.host &&
            currentAccount == entry.request.account &&
            currentArgs == entry.request.maskedArguments &&
            expectedRaw == entry.rawFingerprint &&
            expectedSafe == entry.safeFingerprint

        if (!contextMatches) {
            resolve(requestId)
            return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                messageKey = "consent_binding_mismatch",
            )
        }

        // Resolve before invoking executor so replays or re-entrant calls cannot execute twice.
        resolve(requestId)
        return try {
            val outcome = executor()
            if (outcome.isSuccess) {
                ConsentResult(
                    requestId = requestId,
                    outcome = ConsentOutcome.APPROVED,
                    effectCount = outcome.getOrThrow(),
                    recoveryAction = RecoveryAction.DISMISS,
                    messageKey = "consent_approved",
                )
            } else {
                ConsentResult(
                    requestId = requestId,
                    outcome = ConsentOutcome.FAILED,
                    effectCount = 0,
                    recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                    messageKey = "consent_execution_failed",
                )
            }
        } catch (_: InterruptedException) {
            ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.UNKNOWN,
                effectCount = null,
                recoveryAction = RecoveryAction.INSPECT_TARGET,
                messageKey = "consent_outcome_unknown",
            )
        } catch (_: Exception) {
            ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.FAILED,
                effectCount = 0,
                recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                messageKey = "consent_execution_failed",
            )
        }
    }

    fun cancel(requestId: String): ConsentResult {
        if (requestId in resolvedIds) {
            return ConsentResult(
                requestId = requestId,
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "consent_already_resolved",
            )
        }
        resolve(requestId)
        return ConsentResult(
            requestId = requestId,
            outcome = ConsentOutcome.CANCELLED,
            effectCount = 0,
            recoveryAction = RecoveryAction.DISMISS,
            messageKey = "consent_cancelled",
        )
    }

    fun markUnknown(requestId: String): ConsentResult {
        resolve(requestId)
        return ConsentResult(
            requestId = requestId,
            outcome = ConsentOutcome.UNKNOWN,
            effectCount = null,
            recoveryAction = RecoveryAction.INSPECT_TARGET,
            messageKey = "consent_outcome_unknown",
        )
    }

    fun expirePendingOnDisconnect(disconnectedAtMs: Long): List<ConsentResult> {
        if (pendingPreviews.isEmpty()) {
            return emptyList()
        }
        val entries = pendingPreviews.values.toList()
        val results = mutableListOf<ConsentResult>()
        for (entry in entries) {
            val id = entry.request.requestId
            resolve(id)
            val reasonKey = if (disconnectedAtMs >= entry.request.expiresAtMs) {
                "consent_expired_disconnect"
            } else {
                "consent_invalidated_disconnect"
            }
            results.add(
                ConsentResult(
                    requestId = id,
                    outcome = ConsentOutcome.EXPIRED,
                    effectCount = 0,
                    recoveryAction = RecoveryAction.RECONNECT_AND_CHECK,
                    messageKey = reasonKey,
                ),
            )
        }
        return results
    }

    private fun resolve(requestId: String) {
        pendingPreviews.remove(requestId)
        resolvedIds.add(requestId)
        if (activeRequestId == requestId) {
            activeRequestId = pendingPreviews.keys.lastOrNull()
        }
    }

    private fun rawBindingFingerprint(
        host: String,
        account: String,
        destination: String,
        operation: String,
        maskedArguments: String,
        expiresAtMs: Long,
    ): String = "$host|$account|$destination|$operation|$maskedArguments|$expiresAtMs"

    private fun safeBindingFingerprint(
        host: String,
        account: String,
        destination: String,
        operation: String,
        maskedArguments: String,
        expiresAtMs: Long,
    ): String = listOf(host, account, destination, operation, maskedArguments, expiresAtMs.toString())
        .joinToString(":") { "${it.length}#$it" }
}

data class UiState(
    val locked: Boolean,
    val storageUnavailable: Boolean,
    val lockEnabled: Boolean,
    val lockTimeout: LockTimeout,
    val locale: AppLocale,
    val route: LaunchRoute,
    val tutorialDismissed: Boolean,
    val inReplay: Boolean,
    val returnRouteAfterReplay: LaunchRoute,
    val liveSession: SessionSnapshot,
    val practiceStep: Int,
    val practiceTranscript: List<String>,
    val practiceCompleted: Boolean,
    val activeConsent: ConsentRequest?,
    val lastConsentResult: ConsentResult?,
    val liveSetupEffectCount: Int,
    val donationUrlReachable: Boolean,
    val redactedEvents: List<RedactedEvent>,
    val sessionLayout: SessionLayout = SessionLayout.GROUPED_PANEL,
)

class MythenController(
    private val store: VersionedAppStore,
    private val transport: PracticeTransport = SampleOnlyTransport(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val consentGate = ConsentGate(clockMs)
    private var correlationSeq: Long = 1L
    private var backgroundedAtMs: Long? = null

    var onStateChanged: ((UiState) -> Unit)? = null

    var state: UiState = UiState(
        locked = true,
        storageUnavailable = false,
        lockEnabled = true,
        lockTimeout = LockTimeout.ONE_MINUTE,
        locale = AppLocale.SYSTEM,
        route = LaunchRoute.ONBOARDING,
        tutorialDismissed = false,
        inReplay = false,
        returnRouteAfterReplay = LaunchRoute.WORKSPACE,
        liveSession = SessionSnapshot(
            sessionId = "live-session-1",
            hostLabel = "unconfigured",
            draftText = "",
            completedSetupSteps = emptySet(),
        ),
        practiceStep = 0,
        practiceTranscript = emptyList(),
        practiceCompleted = false,
        activeConsent = null,
        lastConsentResult = null,
        liveSetupEffectCount = 0,
        donationUrlReachable = true,
        redactedEvents = emptyList(),
    )
        private set

    fun startFreshOrReopen() {
        when (val loaded = store.load()) {
            is StoreLoadResult.LockedUnavailable -> {
                val events = appendEvent(
                    events = state.redactedEvents,
                    event = "store_unavailable",
                    scope = "store",
                    reason = "locked_unavailable",
                    effectCount = 0,
                )
                emit(
                    state.copy(
                        locked = true,
                        storageUnavailable = true,
                        activeConsent = consentGate.current(),
                        redactedEvents = events,
                    ),
                )
            }
            is StoreLoadResult.Ok -> {
                val reason = if (loaded.migratedFromVersion != null) {
                    "migrated_v${loaded.migratedFromVersion}"
                } else {
                    "loaded_ok"
                }
                applyLoadedState(loaded.state, reason)
            }
            is StoreLoadResult.CorruptRestored -> {
                applyLoadedState(loaded.state, "corrupt_restored")
            }
        }
    }

    fun onBackgrounded() {
        backgroundedAtMs = clockMs()
        val shouldLockNow = state.storageUnavailable ||
            (state.lockEnabled && state.lockTimeout == LockTimeout.IMMEDIATE)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "app_backgrounded",
            scope = "lock",
            reason = if (shouldLockNow) "locked_immediate" else "backgrounded",
            effectCount = 0,
        )
        emit(
            state.copy(
                locked = if (shouldLockNow) true else state.locked,
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    fun onForegrounded() {
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null

        val timeoutSeconds = state.lockTimeout.seconds
        val elapsedMs = if (bgAt != null) (clockMs() - bgAt).coerceAtLeast(0L) else 0L
        val timedOut = timeoutSeconds != null && elapsedMs >= timeoutSeconds * 1000L

        val newLocked = when {
            state.storageUnavailable -> true
            !state.lockEnabled -> state.locked
            timedOut -> true
            else -> state.locked
        }
        val reason = when {
            state.storageUnavailable -> "storage_unavailable"
            newLocked && timedOut -> "timeout_locked"
            newLocked -> "remained_locked"
            else -> "unlocked"
        }
        val events = appendEvent(
            events = state.redactedEvents,
            event = "app_foregrounded",
            scope = "lock",
            reason = reason,
            effectCount = 0,
        )
        emit(
            state.copy(
                locked = newLocked,
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    fun onDeviceLocked() {
        backgroundedAtMs = null
        val newLocked = state.lockEnabled || state.storageUnavailable
        val events = appendEvent(
            events = state.redactedEvents,
            event = "device_locked",
            scope = "lock",
            reason = if (newLocked) "locked" else "lock_disabled",
            effectCount = 0,
        )
        emit(
            state.copy(
                locked = if (newLocked) true else state.locked,
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    fun unlock(deviceAuthorized: Boolean) {
        if (state.storageUnavailable) {
            val events = appendEvent(
                events = state.redactedEvents,
                event = "unlock_denied",
                scope = "lock",
                reason = "storage_unavailable",
                effectCount = 0,
            )
            emit(state.copy(locked = true, redactedEvents = events))
            return
        }
        if (!deviceAuthorized) {
            val events = appendEvent(
                events = state.redactedEvents,
                event = "unlock_denied",
                scope = "lock",
                reason = "device_auth_cancelled",
                effectCount = 0,
            )
            emit(state.copy(locked = true, redactedEvents = events))
            return
        }
        // Unlock never approves pending consent or submits any draft input.
        val events = appendEvent(
            events = state.redactedEvents,
            event = "app_unlocked",
            scope = "lock",
            reason = "device_authorized",
            effectCount = 0,
        )
        emit(
            state.copy(
                locked = false,
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    fun selectSkipOnboarding() {
        if (rejectIfLocked("select_skip_onboarding")) return

        val next = state.copy(
            tutorialDismissed = true,
            route = LaunchRoute.WORKSPACE,
            inReplay = false,
        )
        val persistedOk = persist(next)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "onboarding_skipped",
            scope = "onboarding",
            reason = if (persistedOk) "persisted" else "persist_failed",
            effectCount = 0,
        )
        emit(next.copy(redactedEvents = events))
    }

    fun startPractice(isReplay: Boolean) {
        if (rejectIfLocked("start_practice")) return

        val returnRoute = if (state.route == LaunchRoute.PRACTICE) {
            state.returnRouteAfterReplay
        } else {
            state.route
        }
        val events = appendEvent(
            events = state.redactedEvents,
            event = if (isReplay) "replay_started" else "practice_started",
            scope = if (isReplay) "replay" else "practice",
            reason = "synthetic_space_opened",
            effectCount = 0,
        )
        emit(
            state.copy(
                route = LaunchRoute.PRACTICE,
                inReplay = isReplay,
                returnRouteAfterReplay = returnRoute,
                practiceStep = 0,
                practiceTranscript = emptyList(),
                practiceCompleted = false,
                redactedEvents = events,
            ),
        )
    }

    fun advancePracticeStep(samplePrompt: String) {
        if (rejectIfLocked("advance_practice_step")) return
        if (state.route != LaunchRoute.PRACTICE) return

        if (transport.liveCapable) {
            val events = appendEvent(
                events = state.redactedEvents,
                event = "practice_denied",
                scope = if (state.inReplay) "replay" else "practice",
                reason = "live_transport_blocked",
                effectCount = 0,
            )
            emit(state.copy(redactedEvents = events))
            return
        }

        val reply = transport.simulateReply(samplePrompt)
        val nextStep = state.practiceStep + 1
        val transcript = state.practiceTranscript + listOf(
            "Sample step #$nextStep",
            reply,
        )
        val events = appendEvent(
            events = state.redactedEvents,
            event = "practice_step_completed",
            scope = if (state.inReplay) "replay" else "practice",
            reason = "simulated_step",
            effectCount = 0,
        )
        emit(
            state.copy(
                practiceStep = nextStep,
                practiceTranscript = transcript,
                practiceCompleted = nextStep >= PRACTICE_COMPLETION_STEPS,
                redactedEvents = events,
            ),
        )
    }

    fun exitPractice() {
        if (rejectIfLocked("exit_practice")) return
        if (state.route != LaunchRoute.PRACTICE) return

        val wasReplay = state.inReplay
        val targetRoute = state.returnRouteAfterReplay
        val events = appendEvent(
            events = state.redactedEvents,
            event = if (wasReplay) "replay_exited" else "practice_exited",
            scope = if (wasReplay) "replay" else "practice",
            reason = "returned_explicitly",
            effectCount = 0,
        )
        emit(
            state.copy(
                route = targetRoute,
                inReplay = false,
                redactedEvents = events,
            ),
        )
    }

    fun startLiveSetup() {
        if (rejectIfLocked("start_live_setup")) return

        val events = appendEvent(
            events = state.redactedEvents,
            event = "live_setup_opened",
            scope = "setup",
            reason = "explicit_choice",
            effectCount = 0,
        )
        emit(
            state.copy(
                route = LaunchRoute.LIVE_SETUP,
                inReplay = false,
                redactedEvents = events,
            ),
        )
    }

    fun updateLiveDraft(text: String) {
        if (rejectIfLocked("update_live_draft")) return

        val events = appendEvent(
            events = state.redactedEvents,
            event = "draft_updated",
            scope = "session",
            reason = "local_edit",
            effectCount = 0,
        )
        emit(
            state.copy(
                liveSession = state.liveSession.copy(draftText = text),
                redactedEvents = events,
            ),
        )
    }

    fun openConsentPreview(request: ConsentRequest) {
        if (rejectIfLocked("open_consent_preview")) return

        consentGate.preview(request)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "consent_preview_opened",
            scope = "consent",
            reason = "awaiting_decision",
            effectCount = 0,
        )
        emit(
            state.copy(
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    fun approveActiveConsent(
        currentHost: String,
        currentAccount: String,
        currentArgs: String,
        simulateOutcome: ConsentOutcome = ConsentOutcome.APPROVED,
    ): ConsentResult {
        val active = consentGate.current()
        if (state.locked || state.storageUnavailable) {
            val blocked = ConsentResult(
                requestId = active?.requestId ?: "none",
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "app_locked",
            )
            val events = appendEvent(
                events = state.redactedEvents,
                event = "consent_blocked_locked",
                scope = "consent",
                reason = if (state.storageUnavailable) "storage_unavailable" else "app_locked",
                effectCount = 0,
            )
            emit(state.copy(lastConsentResult = blocked, redactedEvents = events))
            return blocked
        }

        if (active == null) {
            val missing = ConsentResult(
                requestId = "none",
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.RETRY_FRESH_PREVIEW,
                messageKey = "consent_no_active_preview",
            )
            val events = appendEvent(
                events = state.redactedEvents,
                event = "consent_refused",
                scope = "consent",
                reason = "no_active_preview",
                effectCount = 0,
            )
            emit(state.copy(activeConsent = null, lastConsentResult = missing, redactedEvents = events))
            return missing
        }

        val result = when (simulateOutcome) {
            ConsentOutcome.CANCELLED -> consentGate.cancel(active.requestId)
            ConsentOutcome.REFUSED -> consentGate.decide(
                requestId = active.requestId,
                approve = false,
                currentHost = currentHost,
                currentAccount = currentAccount,
                currentArgs = currentArgs,
                executor = { Result.success(0) },
            )
            else -> consentGate.decide(
                requestId = active.requestId,
                approve = true,
                currentHost = currentHost,
                currentAccount = currentAccount,
                currentArgs = currentArgs,
                executor = {
                    when (simulateOutcome) {
                        ConsentOutcome.APPROVED -> Result.success(1)
                        ConsentOutcome.FAILED -> Result.failure(IllegalStateException("simulated_failure"))
                        ConsentOutcome.UNKNOWN -> throw InterruptedException("simulated_unknown")
                        else -> Result.failure(IllegalStateException("unsupported_outcome"))
                    }
                },
            )
        }

        val updatedEffects = if (result.outcome == ConsentOutcome.APPROVED) {
            state.liveSetupEffectCount + (result.effectCount ?: 0)
        } else {
            state.liveSetupEffectCount
        }
        val events = appendEvent(
            events = state.redactedEvents,
            event = "consent_${result.outcome.name.lowercase()}",
            scope = "consent",
            reason = result.messageKey,
            effectCount = result.effectCount,
        )
        emit(
            state.copy(
                activeConsent = consentGate.current(),
                lastConsentResult = result,
                liveSetupEffectCount = updatedEffects,
                redactedEvents = events,
            ),
        )
        return result
    }

    fun declineActiveConsent(isCancel: Boolean): ConsentResult {
        val active = consentGate.current()
        if (state.locked || state.storageUnavailable) {
            val blocked = ConsentResult(
                requestId = active?.requestId ?: "none",
                outcome = ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "app_locked",
            )
            val events = appendEvent(
                events = state.redactedEvents,
                event = "consent_blocked_locked",
                scope = "consent",
                reason = if (state.storageUnavailable) "storage_unavailable" else "app_locked",
                effectCount = 0,
            )
            emit(state.copy(lastConsentResult = blocked, redactedEvents = events))
            return blocked
        }

        val result = if (active == null) {
            ConsentResult(
                requestId = "none",
                outcome = if (isCancel) ConsentOutcome.CANCELLED else ConsentOutcome.REFUSED,
                effectCount = 0,
                recoveryAction = RecoveryAction.DISMISS,
                messageKey = "consent_no_active_preview",
            )
        } else if (isCancel) {
            consentGate.cancel(active.requestId)
        } else {
            consentGate.decide(
                requestId = active.requestId,
                approve = false,
                currentHost = active.host,
                currentAccount = active.account,
                currentArgs = active.maskedArguments,
                executor = { Result.success(0) },
            )
        }

        val events = appendEvent(
            events = state.redactedEvents,
            event = "consent_${result.outcome.name.lowercase()}",
            scope = "consent",
            reason = result.messageKey,
            effectCount = result.effectCount,
        )
        emit(
            state.copy(
                activeConsent = consentGate.current(),
                lastConsentResult = result,
                redactedEvents = events,
            ),
        )
        return result
    }

    fun simulateDisconnectAndReconnect(elapsedMs: Long) {
        val disconnectedAtMs = clockMs() + elapsedMs.coerceAtLeast(0L)
        val expiredResults = consentGate.expirePendingOnDisconnect(disconnectedAtMs)
        val lastResult = expiredResults.lastOrNull() ?: state.lastConsentResult
        val events = appendEvent(
            events = state.redactedEvents,
            event = "disconnect_reconnect",
            scope = "consent",
            reason = if (expiredResults.isEmpty()) "no_pending_previews" else "pending_invalidated",
            effectCount = 0,
        )
        emit(
            state.copy(
                activeConsent = consentGate.current(),
                lastConsentResult = lastResult,
                redactedEvents = events,
            ),
        )
    }

    fun setLocale(locale: AppLocale) {
        if (rejectIfLocked("set_locale")) return

        val next = state.copy(locale = locale)
        val persistedOk = persist(next)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "locale_changed",
            scope = "settings",
            reason = if (persistedOk) locale.name.lowercase() else "persist_failed",
            effectCount = 0,
        )
        emit(next.copy(redactedEvents = events))
    }

    fun setSessionLayout(layout: SessionLayout) {
        if (rejectIfLocked("set_session_layout")) return

        val next = state.copy(sessionLayout = layout)
        val persistedOk = persist(next)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "session_layout_changed",
            scope = "settings",
            reason = if (persistedOk) layout.name.lowercase() else "persist_failed",
            effectCount = 0,
        )
        emit(next.copy(redactedEvents = events))
    }

    fun setLockConfig(enabled: Boolean, timeout: LockTimeout) {
        if (rejectIfLocked("set_lock_config")) return

        val next = state.copy(
            lockEnabled = enabled,
            lockTimeout = timeout,
        )
        val persistedOk = persist(next)
        val events = appendEvent(
            events = state.redactedEvents,
            event = "lock_config_changed",
            scope = "lock",
            reason = if (persistedOk) {
                if (enabled) "enabled" else "disabled"
            } else {
                "persist_failed"
            },
            effectCount = 0,
        )
        emit(next.copy(redactedEvents = events))
    }

    fun setDonationReachable(reachable: Boolean) {
        val events = appendEvent(
            events = state.redactedEvents,
            event = "donation_status_changed",
            scope = "settings",
            reason = if (reachable) "reachable" else "unreachable",
            effectCount = 0,
        )
        emit(
            state.copy(
                donationUrlReachable = reachable,
                redactedEvents = events,
            ),
        )
    }

    fun canAccessFeature(featureId: String): Boolean = true

    private fun applyLoadedState(loaded: PersistedAppState, reason: String) {
        val locale = AppLocale.entries
            .firstOrNull { it.name.equals(loaded.locale, ignoreCase = true) }
            ?: AppLocale.SYSTEM
        val timeout = LockTimeout.entries
            .firstOrNull { it.name.equals(loaded.lockTimeout, ignoreCase = true) }
            ?: LockTimeout.ONE_MINUTE
        val sessionLayout = SessionLayout.entries
            .firstOrNull { it.name.equals(loaded.sessionLayout.trim(), ignoreCase = true) }
            ?: SessionLayout.GROUPED_PANEL
        val targetRoute = if (loaded.tutorialCompletedOrDismissed) {
            LaunchRoute.WORKSPACE
        } else {
            LaunchRoute.ONBOARDING
        }
        val events = appendEvent(
            events = state.redactedEvents,
            event = "app_started",
            scope = "app",
            reason = reason,
            effectCount = 0,
        )
        emit(
            state.copy(
                locked = loaded.lockEnabled,
                storageUnavailable = false,
                lockEnabled = loaded.lockEnabled,
                lockTimeout = timeout,
                locale = locale,
                sessionLayout = sessionLayout,
                route = targetRoute,
                tutorialDismissed = loaded.tutorialCompletedOrDismissed,
                inReplay = false,
                returnRouteAfterReplay = targetRoute,
                liveSession = state.liveSession.copy(
                    completedSetupSteps = loaded.completedSetupSteps.toSet(),
                ),
                activeConsent = consentGate.current(),
                redactedEvents = events,
            ),
        )
    }

    private fun persist(target: UiState): Boolean {
        if (target.storageUnavailable) return false
        return store.save(
            PersistedAppState(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                tutorialCompletedOrDismissed = target.tutorialDismissed,
                locale = target.locale.name,
                lockEnabled = target.lockEnabled,
                lockTimeout = target.lockTimeout.name,
                completedSetupSteps = target.liveSession.completedSetupSteps.toList(),
                sessionLayout = target.sessionLayout.name,
            ),
        )
    }

    private fun rejectIfLocked(action: String): Boolean {
        if (!state.locked && !state.storageUnavailable) {
            return false
        }
        val events = appendEvent(
            events = state.redactedEvents,
            event = "action_blocked_locked",
            scope = "lock",
            reason = if (state.storageUnavailable) "storage_unavailable" else action,
            effectCount = 0,
        )
        emit(state.copy(redactedEvents = events))
        return true
    }

    private fun appendEvent(
        events: List<RedactedEvent>,
        event: String,
        scope: String,
        reason: String,
        effectCount: Int?,
    ): List<RedactedEvent> {
        val entry = RedactedEvent(
            event = event,
            atEpochMs = clockMs(),
            correlation = "corr-${correlationSeq++}",
            principal = "local-user",
            scope = scope,
            policyRevision = POLICY_REVISION,
            reason = reason,
            effectCount = effectCount,
        )
        val updated = events + entry
        return if (updated.size > MAX_REDACTED_EVENTS) {
            updated.takeLast(MAX_REDACTED_EVENTS)
        } else {
            updated
        }
    }

    private fun emit(newState: UiState) {
        state = newState
        onStateChanged?.invoke(newState)
    }

    private companion object {
        const val POLICY_REVISION = 1
        const val PRACTICE_COMPLETION_STEPS = 3
        const val MAX_REDACTED_EVENTS = 500
    }
}
