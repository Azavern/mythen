package com.mythen.core.alerts

import com.mythen.core.ssh.ExecResult
import com.mythen.core.ssh.SshConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsAndTelegramTest {
    private val baseNowMs = 1_760_000_000_000L

    @Test
    fun `VPS proof stays scoped and uncertain test dispatch consumes its permission`() {
        var sent = 0
        val pairing = TelegramPairingManager(clock = { baseNowMs })
        val recipient = TelegramRecipient(42L, TelegramChatType.PRIVATE)
        val challenge = (pairing.startChallenge("owner", "a", recipient) as PairingActionResult.Ok).challenge!!
        val ssh = object : SshConnection {
            override val active = true
            override fun inspect() = error("Unexpected inspection")
            override fun close() = Unit
            override fun execCommand(command: String, stdin: ByteArray?, timeoutMs: Long, maxOutputBytes: Int): ExecResult {
                assertFalse(command.contains(challenge.code))
                sent++
                return if (sent == 1) {
                    assertTrue(stdin!!.decodeToString().contains(challenge.code))
                    ExecResult(0, "verified".encodeToByteArray(), byteArrayOf(), false)
                } else {
                    // A partial answer cannot prove service acceptance.
                    ExecResult(0, "accepted".encodeToByteArray(), byteArrayOf(), true)
                }
            }
        }
        val vps = VpsTelegram(ssh, "a")
        val config = VpsTelegram.Binding(42, 1, "42.0", false)
        assertFalse(vps.verify(config, challenge.copy(profileId = "b")))
        assertFalse(vps.verify(config.copy(recipient = 43), challenge))
        assertEquals(0, sent)
        assertTrue(vps.verify(config, challenge))
        pairing.verifyChallengeResponse(challenge.challengeId, challenge.code, "owner", "a", recipient)
        repeat(2) {
            val result = pairing.sendPairingTest("owner", "a", true, AlertLocale.EN) { _, _ ->
                vps.test(config, AlertLocale.EN)
            }
            assertTrue(result is PairingActionResult.Rejected)
        }
        assertEquals(2, sent)
        assertFalse(pairing.route("owner", "a").testAcceptedByService)
    }

    @Test
    fun `android permission denied emits zero system alerts while keeping Activity intact`() {
        val dispatcher = AndroidNotificationDispatcher()
        val event = ActivityEvent(
            eventId = "evt-1",
            runId = "run-alpha",
            profileId = "profile-a",
            observedAtMs = baseNowMs,
            status = AlertStatus.WAITING_INPUT,
            summaryKey = "agent.awaiting_input",
        )

        val denied = dispatcher.onVerifiedEvent(event, permissionGranted = false, locale = AlertLocale.EN)
        assertTrue(denied.recordedInActivity)
        assertEquals(0, denied.systemAlertsEmitted)
        assertNull(denied.payload)
        assertEquals(0, dispatcher.emittedCount())
        assertEquals(1, dispatcher.ledger.allEvents().size)

        // Fresh event with permission granted emits exactly one generic lock-screen-safe alert.
        val event2 = event.copy(eventId = "evt-2", observedAtMs = baseNowMs + 1000L)
        val grantedEn = dispatcher.onVerifiedEvent(event2, permissionGranted = true, locale = AlertLocale.EN)
        assertEquals(1, grantedEn.systemAlertsEmitted)
        assertNotNull(grantedEn.payload)
        assertFalse(grantedEn.payload!!.hasActionButtons)
        val enText = "${grantedEn.payload.title} ${grantedEn.payload.body}"
        assertFalse(enText.contains("profile-a"))
        assertFalse(enText.contains("run-alpha"))
        assertFalse(enText.contains("evt-2"))
        assertFalse(enText.contains("agent.awaiting_input"))

        // Indonesian locale also emits generic text without markers or action buttons.
        val event3 = event.copy(eventId = "evt-3", status = AlertStatus.COMPLETED, observedAtMs = baseNowMs + 2000L)
        val grantedId = dispatcher.onVerifiedEvent(event3, permissionGranted = true, locale = AlertLocale.ID)
        assertEquals(1, grantedId.systemAlertsEmitted)
        assertTrue(grantedId.payload!!.body.contains("Buka Mythen"))
        assertFalse(grantedId.payload.hasActionButtons)

        // Unknown and stale events emit zero system alerts.
        val staleEvent = event.copy(eventId = "evt-stale", status = AlertStatus.WAITING_INPUT, stale = true)
        val staleResult = dispatcher.onVerifiedEvent(staleEvent, permissionGranted = true, locale = AlertLocale.EN)
        assertEquals(0, staleResult.systemAlertsEmitted)
        assertNull(staleResult.payload)
    }

    @Test
    fun `stale or resolved notification never exposes approval buttons or decision authority`() {
        val ledger = ActivityLedger()
        val event = ActivityEvent(
            eventId = "evt-10",
            runId = "run-a",
            profileId = "profile-a",
            observedAtMs = baseNowMs,
            status = AlertStatus.WAITING_INPUT,
            summaryKey = "agent.awaiting_input",
        )
        assertTrue(ledger.record(event))

        // Locked view requires unlock first and exposes no decision buttons.
        val lockedView = ledger.openAlert("profile-a", "evt-10", isUnlocked = false) { AlertStatus.WAITING_INPUT }!!
        assertTrue(lockedView.requiresUnlock)
        assertFalse(lockedView.refreshedFromSource)
        assertFalse(lockedView.showApprovalButtons)
        assertFalse(lockedView.canDecide)

        // Resolved elsewhere: opening refreshes status and shows zero pending approval actions.
        val resolvedView = ledger.openAlert("profile-a", "evt-10", isUnlocked = true) { AlertStatus.RESOLVED }!!
        assertFalse(resolvedView.requiresUnlock)
        assertTrue(resolvedView.refreshedFromSource)
        assertEquals(AlertStatus.RESOLVED, resolvedView.event.status)
        assertFalse(resolvedView.showApprovalButtons)
        assertFalse(resolvedView.canDecide)

        // Source unavailable marks event stale and needsRefresh.
        val event2 = event.copy(eventId = "evt-11")
        ledger.record(event2)
        val offlineView = ledger.openAlert("profile-a", "evt-11", isUnlocked = true) { null }!!
        assertFalse(offlineView.refreshedFromSource)
        assertTrue(offlineView.event.stale)
        assertTrue(offlineView.event.needsRefresh)
        assertFalse(offlineView.showApprovalButtons)
        assertFalse(offlineView.canDecide)

        // Raw commands or secrets rejected from summaryKey.
        try {
            ActivityEvent("e1", "r1", "p1", baseNowMs, AlertStatus.WAITING_INPUT, "rm -rf /tmp/secret")
            throw AssertionError("Expected IllegalArgumentException for unsafe summaryKey")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `telegram pairing rejects group wrong recipient expired replayed challenge and enforces consent gates`() {
        var now = baseNowMs
        val engine = TelegramDispatchEngine(clock = { now })
        val pairing = TelegramPairingManager(clock = { now }, dispatchEngine = engine)

        // Off by default
        assertEquals(TelegramRouteState.DISABLED, pairing.route("owner-1", "profile-a").state)

        // Group, supergroup, channel, and negative/zero IDs strictly rejected.
        assertEquals(
            PairingRejectionReason.NON_PRIVATE_RECIPIENT,
            (pairing.startChallenge("owner-1", "profile-a", TelegramRecipient(-100123456L, TelegramChatType.GROUP)) as PairingActionResult.Rejected).reason,
        )
        assertEquals(
            PairingRejectionReason.NON_PRIVATE_RECIPIENT,
            (pairing.startChallenge("owner-1", "profile-a", TelegramRecipient(12345L, TelegramChatType.CHANNEL)) as PairingActionResult.Rejected).reason,
        )
        assertEquals(
            PairingRejectionReason.INVALID_RECIPIENT_ID,
            (pairing.startChallenge("owner-1", "profile-a", TelegramRecipient(-99L, TelegramChatType.PRIVATE)) as PairingActionResult.Rejected).reason,
        )
        assertEquals(
            PairingRejectionReason.INVALID_RECIPIENT_ID,
            (pairing.startChallenge("owner-1", "profile-a", TelegramRecipient(0L, TelegramChatType.PRIVATE)) as PairingActionResult.Rejected).reason,
        )

        // Valid private recipient starts challenge.
        val privateRecipient = TelegramRecipient(987654321L, TelegramChatType.PRIVATE)
        val started = pairing.startChallenge("owner-1", "profile-a", privateRecipient, ttlMs = 60_000L) as PairingActionResult.Ok
        assertEquals(TelegramRouteState.CHALLENGE_PENDING, started.route.state)
        val challenge = started.challenge!!

        // Wrong recipient rejected.
        assertEquals(
            PairingRejectionReason.WRONG_RECIPIENT,
            (pairing.verifyChallengeResponse(challenge.challengeId, challenge.code, "owner-1", "profile-a", TelegramRecipient(111111L, TelegramChatType.PRIVATE)) as PairingActionResult.Rejected).reason,
        )
        // Wrong principal rejected.
        assertEquals(
            PairingRejectionReason.WRONG_PRINCIPAL,
            (pairing.verifyChallengeResponse(challenge.challengeId, challenge.code, "owner-2", "profile-a", privateRecipient) as PairingActionResult.Rejected).reason,
        )

        // Correct verification consumes challenge once.
        val verified = pairing.verifyChallengeResponse(challenge.challengeId, challenge.code, "owner-1", "profile-a", privateRecipient)
        assertTrue(verified is PairingActionResult.Ok)

        // Replay of the same challenge is strictly rejected.
        assertEquals(
            PairingRejectionReason.CHALLENGE_REPLAYED,
            (pairing.verifyChallengeResponse(challenge.challengeId, challenge.code, "owner-1", "profile-a", privateRecipient) as PairingActionResult.Rejected).reason,
        )

        // Without separate test consent, zero test messages are sent.
        var sentCount = 0
        val noConsent = pairing.sendPairingTest("owner-1", "profile-a", separateTestConsent = false, locale = AlertLocale.EN) { _, _ ->
            sentCount++
            TransportResult.ACCEPTED
        }
        assertEquals(PairingRejectionReason.SEPARATE_TEST_CONSENT_REQUIRED, (noConsent as PairingActionResult.Rejected).reason)
        assertEquals(0, sentCount)

        // With separate test consent, sends generic test -> TEST_SENT (still NOT routine-enabled!).
        val testSent = pairing.sendPairingTest("owner-1", "profile-a", separateTestConsent = true, locale = AlertLocale.EN) { _, text ->
            sentCount++
            assertEquals(GenericNotificationFormatter.formatTelegramPairingTest(AlertLocale.EN), text)
            TransportResult.ACCEPTED
        } as PairingActionResult.Ok
        assertEquals(TelegramRouteState.TEST_SENT, testSent.route.state)
        assertEquals(1, sentCount)
        assertEquals(
            PairingRejectionReason.RECEIPT_NOT_CONFIRMED,
            (pairing.enableRoutineAlerts("owner-1", "profile-a", setOf(AlertEventType.INPUT_REQUESTED)) as PairingActionResult.Rejected).reason,
        )

        // In-app receipt confirmation moves to RECEIPT_CONFIRMED (still requires explicit event selection).
        val receipt = pairing.confirmReceiptInApp("owner-1", "profile-a", confirmed = true) as PairingActionResult.Ok
        assertEquals(TelegramRouteState.RECEIPT_CONFIRMED, receipt.route.state)
        assertEquals(
            PairingRejectionReason.EMPTY_EVENT_SELECTION,
            (pairing.enableRoutineAlerts("owner-1", "profile-a", emptySet()) as PairingActionResult.Rejected).reason,
        )

        // Explicit event selection enables routine alerts.
        val enabled = pairing.enableRoutineAlerts("owner-1", "profile-a", setOf(AlertEventType.INPUT_REQUESTED, AlertEventType.TASK_FAILED)) as PairingActionResult.Ok
        assertEquals(TelegramRouteState.ENABLED, enabled.route.state)

        // Expired challenge test on a second profile.
        val started2 = pairing.startChallenge("owner-1", "profile-b", privateRecipient, ttlMs = 10_000L) as PairingActionResult.Ok
        now += 10_000L
        assertEquals(
            PairingRejectionReason.CHALLENGE_EXPIRED,
            (pairing.verifyChallengeResponse(started2.challenge!!.challengeId, started2.challenge.code, "owner-1", "profile-b", privateRecipient) as PairingActionResult.Rejected).reason,
        )
    }

    @Test
    fun `revoked_alert_route handles duplicates stale events rate limits uncertain sends and offline disablement`() {
        var now = baseNowMs
        val engine = TelegramDispatchEngine(clock = { now }, maxEventAgeMs = 60_000L, maxPerWindow = 2, windowMs = 60_000L)
        val pairing = TelegramPairingManager(clock = { now }, dispatchEngine = engine)
        val recipient = TelegramRecipient(444555666L, TelegramChatType.PRIVATE)

        // Complete pairing flow.
        val started = pairing.startChallenge("owner-1", "profile-a", recipient) as PairingActionResult.Ok
        pairing.verifyChallengeResponse(started.challenge!!.challengeId, started.challenge.code, "owner-1", "profile-a", recipient)
        pairing.sendPairingTest("owner-1", "profile-a", true, AlertLocale.EN) { _, _ -> TransportResult.ACCEPTED }
        pairing.confirmReceiptInApp("owner-1", "profile-a", true)
        val route = (pairing.enableRoutineAlerts("owner-1", "profile-a", setOf(AlertEventType.INPUT_REQUESTED, AlertEventType.TASK_COMPLETED)) as PairingActionResult.Ok).route

        // Duplicate suppression.
        val e1 = VerifiedToolEvent("e1", "run-1", "owner-1", "profile-a", AlertStatus.WAITING_INPUT, now)
        assertEquals(DeliveryOutcome.QUEUED, engine.enqueue(e1, route).outcome)
        assertEquals(DeliveryOutcome.SUPPRESSED_DUPLICATE, engine.enqueue(e1, route).outcome)

        // Stale event suppression.
        val stale = VerifiedToolEvent("e-old", "run-1", "owner-1", "profile-a", AlertStatus.WAITING_INPUT, now - 120_000L)
        assertEquals(DeliveryOutcome.SUPPRESSED_STALE, engine.enqueue(stale, route).outcome)

        // Uncertain send recorded and NOT blindly retried.
        val e2 = VerifiedToolEvent("e2", "run-1", "owner-1", "profile-a", AlertStatus.COMPLETED, now)
        assertEquals(DeliveryOutcome.QUEUED, engine.enqueue(e2, route).outcome)
        var transportCalls = 0
        val flushed = engine.flushQueue(route) { _, text ->
            transportCalls++
            // Fixed localized text only; never raw IDs or run IDs.
            assertFalse(text.contains("run-1"))
            assertFalse(text.contains("profile-a"))
            if (transportCalls == 1) TransportResult.ACCEPTED else TransportResult.TIMEOUT_UNCERTAIN
        }
        assertEquals(2, transportCalls)
        assertEquals(DeliveryOutcome.ACCEPTED, flushed[0].outcome)
        assertEquals(DeliveryOutcome.UNCERTAIN, flushed[1].outcome)
        assertEquals(1, flushed[1].attempts)

        // Receipt observed stays distinct from service acceptance.
        assertTrue(engine.markReceiptObserved(route.routeId, route.routeRevision, "run-1", "e1"))

        // Rate limit enforced (maxPerWindow = 2 already reached).
        val e3 = VerifiedToolEvent("e3", "run-1", "owner-1", "profile-a", AlertStatus.WAITING_INPUT, now)
        engine.enqueue(e3, route)
        val rateLimited = engine.flushQueue(route) { _, _ -> throw AssertionError("Rate-limited send must not invoke transport") }
        assertEquals(DeliveryOutcome.SUPPRESSED_RATE_LIMITED, rateLimited.single().outcome)

        // Advance past window, enqueue a fresh event, then disable OFFLINE -> halts queued dispatch immediately and stays PENDING_DEACTIVATION.
        now += 61_000L
        val e4 = VerifiedToolEvent("e4", "run-1", "owner-1", "profile-a", AlertStatus.WAITING_INPUT, now)
        assertEquals(DeliveryOutcome.QUEUED, engine.enqueue(e4, route).outcome)
        assertEquals(1, engine.pendingCount(route.routeId))

        val offlineDisabled = pairing.disable("owner-1", "profile-a", vpsOnline = false, vpsAcknowledged = false)
        assertEquals(TelegramRouteState.PENDING_DEACTIVATION, offlineDisabled.state)
        assertTrue(offlineDisabled.pendingDeactivation)
        assertEquals(0, engine.pendingCount(route.routeId))

        // Flushing or enqueuing after revocation produces ZERO dispatches.
        var afterRevokeCalls = 0
        assertTrue(engine.flushQueue(offlineDisabled) { _, _ -> afterRevokeCalls++; TransportResult.ACCEPTED }.isEmpty())
        assertEquals(DeliveryOutcome.SUPPRESSED_REVOKED, engine.enqueue(VerifiedToolEvent("e5", "run-1", "owner-1", "profile-a", AlertStatus.WAITING_INPUT, now), route).outcome)
        assertEquals(0, afterRevokeCalls)

        // Confirmed VPS acknowledgment transitions PENDING_DEACTIVATION -> DISABLED.
        val confirmedOff = pairing.acknowledgeVpsDeactivation("owner-1", "profile-a")
        assertEquals(TelegramRouteState.DISABLED, confirmedOff.state)
        assertFalse(confirmedOff.pendingDeactivation)
    }

    @Test
    fun `inbound commands approvals redaction and python sender script stay locked down`() {
        // Inbound commands and approvals always rejected with zero side effects.
        val deniedCases = listOf(
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "/approve req-1") to InboundDisposition.REJECTED_COMMAND,
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "/run rm -rf /") to InboundDisposition.REJECTED_COMMAND,
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "approve") to InboundDisposition.REJECTED_APPROVAL_ATTEMPT,
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "setuju") to InboundDisposition.REJECTED_APPROVAL_ATTEMPT,
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "deny req-1") to InboundDisposition.REJECTED_APPROVAL_ATTEMPT,
            InboundTelegramMessage(-100555L, TelegramChatType.SUPERGROUP, "0123456789abcdef0123456789abcdef") to InboundDisposition.REJECTED_NON_PRIVATE_CHAT,
        )
        for ((msg, expected) in deniedCases) {
            val eval = InboundTelegramGuard.evaluate(msg)
            assertEquals(expected, eval.disposition)
            assertFalse(eval.sideEffectsAllowed)
        }
        val candidate = InboundTelegramGuard.evaluate(
            InboundTelegramMessage(12345L, TelegramChatType.PRIVATE, "0123456789abcdef0123456789abcdef"),
        )
        assertEquals(InboundDisposition.PAIRING_CODE_CANDIDATE, candidate.disposition)
        assertFalse(candidate.sideEffectsAllowed)

        // Bot token URL redaction (SEC-021).
        val rawErr = "Failed POST https://api.telegram.org/bot123456789:SECRET_FAKE_TOKEN_ABCDEF123456/sendMessage timeout"
        val redacted = redactTelegramBotUrl(rawErr)
        assertFalse(redacted.contains("SECRET_FAKE_TOKEN_ABCDEF123456"))
        assertTrue(redacted.contains("bot[REDACTED]"))

        // Safe Python3 sender script checks.
        val script = VpsTelegramScriptGenerator.generateSenderScript("~/.config/mythen/telegram.json")
        assertTrue(script.contains("0o077"))
        assertTrue(script.contains("allow_paid_broadcast"))
        assertTrue(script.contains("NoRedirectHandler"))
        assertTrue(script.contains("redact("))
        assertTrue(script.contains("cli_args_not_allowed"))
        assertFalse(script.contains("getUpdates"))
        assertFalse(script.contains("\\\"\\\"\\\""))
        assertFalse(script.contains('\u2014'))
        assertFalse(script.contains('\u2013'))

        // Unsafe config path rejected.
        try {
            VpsTelegramScriptGenerator.generateSenderScript("~/bad;rm -rf /")
            throw AssertionError("Expected IllegalArgumentException for unsafe config path")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
