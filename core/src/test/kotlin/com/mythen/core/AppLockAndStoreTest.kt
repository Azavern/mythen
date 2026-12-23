package com.mythen.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockAndStoreTest {
    private class FakeProtectedStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null
        var unavailableReason: String? = null
        var failWriteAtomic: Boolean = false
        var failWriteBackup: Boolean = false

        override fun read(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }

        override fun writeAtomic(bytes: ByteArray): Boolean {
            if (unavailableReason != null || failWriteAtomic) return false
            primary = bytes.copyOf()
            return true
        }

        override fun readBackup(): StorageReadResult {
            unavailableReason?.let { return StorageReadResult.Unavailable(it) }
            return backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        }

        override fun writeBackup(bytes: ByteArray): Boolean {
            if (unavailableReason != null || failWriteBackup) return false
            backup = bytes.copyOf()
            return true
        }
    }

    @Test
    fun initialCreationAndReopenPersistSchemaVersionOne() {
        val storage = FakeProtectedStorage()
        val store = VersionedAppStore(storage)

        val initial = store.load()
        assertTrue(initial is StoreLoadResult.Ok)
        val ok = initial as StoreLoadResult.Ok
        assertEquals(CURRENT_SCHEMA_VERSION, ok.state.schemaVersion)
        assertTrue(ok.state.lockEnabled)
        assertEquals("ONE_MINUTE", ok.state.lockTimeout)
        assertEquals(null, ok.migratedFromVersion)

        assertTrue(
            store.save(
                ok.state.copy(
                    tutorialCompletedOrDismissed = true,
                    locale = "EN",
                    completedSetupSteps = listOf("step_a"),
                ),
            ),
        )
        assertNotNull(storage.backup)

        val reopened = store.load() as StoreLoadResult.Ok
        assertTrue(reopened.state.tutorialCompletedOrDismissed)
        assertEquals("EN", reopened.state.locale)
        assertEquals(listOf("step_a"), reopened.state.completedSetupSteps)
    }

    @Test
    fun v0MigrationBacksUpPriorBytesAndMigratesLegacyKeys() {
        val storage = FakeProtectedStorage()
        val v0Json = """{"tutorialDone":true,"lang":"id","lockOn":false,"steps":["host","key","host"]}"""
        storage.primary = v0Json.toByteArray(Charsets.UTF_8)

        val store = VersionedAppStore(storage)
        val result = store.load()
        assertTrue(result is StoreLoadResult.Ok)
        val ok = result as StoreLoadResult.Ok
        assertEquals(0, ok.migratedFromVersion)
        assertEquals(CURRENT_SCHEMA_VERSION, ok.state.schemaVersion)
        assertTrue(ok.state.tutorialCompletedOrDismissed)
        assertEquals("ID", ok.state.locale)
        assertFalse(ok.state.lockEnabled)
        assertEquals(listOf("host", "key"), ok.state.completedSetupSteps)
        assertEquals(v0Json, storage.backup?.toString(Charsets.UTF_8))
    }

    @Test
    fun interruptedV0MigrationRestoresFromBackup() {
        val storage = FakeProtectedStorage()
        val v0Json = """{"tutorialDone":true,"lang":"en","lockOn":true,"steps":["pinned"]}"""
        storage.primary = v0Json.toByteArray(Charsets.UTF_8)
        storage.failWriteAtomic = true

        val store = VersionedAppStore(storage)
        val result = store.load()
        assertTrue(result is StoreLoadResult.CorruptRestored)
        val restored = (result as StoreLoadResult.CorruptRestored).state
        assertEquals(CURRENT_SCHEMA_VERSION, restored.schemaVersion)
        assertTrue(restored.tutorialCompletedOrDismissed)
        assertEquals("EN", restored.locale)
        assertTrue(restored.lockEnabled)
        assertEquals(listOf("pinned"), restored.completedSetupSteps)
    }

    @Test
    fun corruptPrimaryRestoresBackupAndSaveNeverClobbersGoodBackup() {
        val storage = FakeProtectedStorage()
        val store = VersionedAppStore(storage)

        val good = PersistedAppState(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            tutorialCompletedOrDismissed = true,
            locale = "ID",
            lockEnabled = true,
            lockTimeout = "FIVE_MINUTES",
        )
        assertTrue(store.save(good))
        // Save a second time so backup holds a valid copy.
        assertTrue(store.save(good.copy(locale = "EN")))
        val goodBackupSnapshot = storage.backup?.copyOf()

        // Corrupt primary bytes.
        storage.primary = "{truncated".toByteArray(Charsets.UTF_8)
        val restored = store.load()
        assertTrue(restored is StoreLoadResult.CorruptRestored)
        assertEquals("ID", (restored as StoreLoadResult.CorruptRestored).state.locale)

        // Saving new valid state must NOT replace the good backup with corrupt primary bytes.
        assertTrue(store.save(good.copy(locale = "SYSTEM")))
        assertEquals(goodBackupSnapshot?.toString(Charsets.UTF_8), storage.backup?.toString(Charsets.UTF_8))

        // Invalid UTF-8 with missing backup returns LockedUnavailable.
        storage.primary = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        storage.backup = null
        assertTrue(store.load() is StoreLoadResult.LockedUnavailable)
    }

    @Test
    fun unsupportedFutureSchemaFallsBackToBackupOrLocks() {
        val storage = FakeProtectedStorage()
        val store = VersionedAppStore(storage)
        storage.primary = """{"schemaVersion":99,"lockEnabled":false}""".toByteArray(Charsets.UTF_8)
        assertTrue(store.load() is StoreLoadResult.LockedUnavailable)

        storage.backup = """{"schemaVersion":1,"lockEnabled":true,"locale":"EN"}""".toByteArray(Charsets.UTF_8)
        val restored = store.load()
        assertTrue(restored is StoreLoadResult.CorruptRestored)
        assertTrue((restored as StoreLoadResult.CorruptRestored).state.lockEnabled)
    }

    @Test
    fun unavailableProtectedStorageStaysLockedWithNoPlaintextFallback() {
        val storage = FakeProtectedStorage()
        storage.unavailableReason = "keystore_locked"
        val controller = MythenController(VersionedAppStore(storage), SampleOnlyTransport()) { 1_000L }

        controller.startFreshOrReopen()
        assertTrue(controller.state.locked)
        assertTrue(controller.state.storageUnavailable)

        // Even with device authorization, unavailable protected storage stays locked.
        controller.unlock(deviceAuthorized = true)
        assertTrue(controller.state.locked)
        assertTrue(controller.state.storageUnavailable)
    }

    @Test
    fun lockWhilePendingConsentAndUnlockNeverApproveOrSubmit() {
        var now = 1_000L
        val storage = FakeProtectedStorage()
        val controller = MythenController(VersionedAppStore(storage), SampleOnlyTransport()) { now }
        controller.startFreshOrReopen()
        controller.unlock(true)
        controller.selectSkipOnboarding()
        controller.startLiveSetup()
        controller.updateLiveDraft("sensitive-draft")

        val pending = ConsentRequest(
            requestId = "req-lock-1",
            host = "host-1",
            account = "acct-1",
            destination = "tool",
            operation = "op",
            expectedEffect = "effect",
            privilege = "scoped",
            costNotice = "free",
            maskedArguments = "***",
            recoveryHint = "retry",
            createdAtMs = 1_000L,
            expiresAtMs = 120_000L,
        )
        controller.openConsentPreview(pending)

        controller.onDeviceLocked()
        assertTrue(controller.state.locked)

        // Blocked while locked.
        val blockedApprove = controller.approveActiveConsent(pending.host, pending.account, pending.maskedArguments)
        assertEquals(ConsentOutcome.REFUSED, blockedApprove.outcome)
        assertEquals(0, controller.state.liveSetupEffectCount)

        // Cancelled unlock stays locked.
        controller.unlock(deviceAuthorized = false)
        assertTrue(controller.state.locked)

        // Successful unlock never approves pending consent or submits draft.
        controller.unlock(deviceAuthorized = true)
        assertFalse(controller.state.locked)
        assertEquals(pending, controller.state.activeConsent)
        assertEquals(0, controller.state.liveSetupEffectCount)
        assertEquals("sensitive-draft", controller.state.liveSession.draftText)

        // Changing lock configuration never approves pending consent either.
        controller.setLockConfig(enabled = true, timeout = LockTimeout.IMMEDIATE)
        assertEquals(pending, controller.state.activeConsent)
        assertEquals(0, controller.state.liveSetupEffectCount)

        // IMMEDIATE locks on background.
        controller.onBackgrounded()
        assertTrue(controller.state.locked)
    }

    @Test
    fun backgroundTimeoutHonorsConfiguredDuration() {
        var now = 10_000L
        val controller = MythenController(VersionedAppStore(FakeProtectedStorage()), SampleOnlyTransport()) { now }
        controller.startFreshOrReopen()
        controller.unlock(true)

        // Default ONE_MINUTE: 59,999 ms stays unlocked; 60,000 ms locks.
        controller.onBackgrounded()
        now += 59_999L
        controller.onForegrounded()
        assertFalse(controller.state.locked)

        controller.onBackgrounded()
        now += 60_000L
        controller.onForegrounded()
        assertTrue(controller.state.locked)

        // OFF timeout never auto-locks on background/foreground.
        controller.unlock(true)
        controller.setLockConfig(enabled = true, timeout = LockTimeout.OFF)
        controller.onBackgrounded()
        now += 600_000L
        controller.onForegrounded()
        assertFalse(controller.state.locked)
    }
}
