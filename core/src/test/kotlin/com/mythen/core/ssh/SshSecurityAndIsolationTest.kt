package com.mythen.core.ssh

import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSchException
import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SshSecurityAndIsolationTest {
    private val fpA = "SHA256:" + "A".repeat(43)
    private val fpB = "SHA256:" + "B".repeat(43)
    private val pinA = HostPin("ssh-ed25519", fpA)
    private val pinB = HostPin("ssh-ed25519", fpB)

    private class MemoryStorage : ProtectedStorage {
        var primary: ByteArray? = null
        var backup: ByteArray? = null
        override fun read(): StorageReadResult = primary?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        override fun writeAtomic(bytes: ByteArray): Boolean {
            primary = bytes.copyOf()
            return true
        }
        override fun readBackup(): StorageReadResult = backup?.let { StorageReadResult.Ok(it.copyOf()) } ?: StorageReadResult.Missing
        override fun writeBackup(bytes: ByteArray): Boolean {
            backup = bytes.copyOf()
            return true
        }
    }

    private class FakeIdentity : Identity {
        var cleared = AtomicInteger(0)
        override fun setPassphrase(passphrase: ByteArray?): Boolean = false
        override fun getPublicKeyBlob(): ByteArray? = byteArrayOf(1, 2, 3)
        override fun getSignature(data: ByteArray?): ByteArray? = null
        override fun getSignature(data: ByteArray?, alg: String?): ByteArray? = null
        override fun getAlgName(): String = "ssh-ed25519"
        override fun getName(): String = "device"
        override fun isEncrypted(): Boolean = false
        override fun clear() {
            cleared.incrementAndGet()
        }
    }

    private fun uuid(n: Int): String = UUID.fromString("00000000-0000-4000-8000-${n.toString().padStart(12, '0')}").toString()

    @Test
    fun sshAttemptCancellationStopsGateAndReturnsCleanupOnce() {
        val attempt = SshAttempt()
        attempt.check()

        var disconnected = false
        attempt.onCancel { disconnected = true }

        val cleanup = attempt.cancel()
        assertTrue(cleanup != null)
        cleanup!!.invoke()
        assertTrue(disconnected)
        assertNull(attempt.cancel())

        try {
            attempt.check()
            fail("Expected CANCELLED after cancel()")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.CANCELLED, failure.reason)
        }

        try {
            attempt.onCancel { }
            fail("Expected CANCELLED on late onCancel()")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.CANCELLED, failure.reason)
        }
    }

    @Test
    fun verifyRejectsWrongPinWithoutMutatingProfile() {
        val profile = SshProfile(uuid(1), "VPS", SshTarget("vps.example", 22, "ops"))
        try {
            profile.verify(pinA, fpB)
            fail("Expected WRONG_PIN")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.WRONG_PIN, failure.reason)
        }
        assertNull(profile.pin)

        val verified = profile.verify(pinA, "  $fpA  ")
        assertEquals(pinA, verified.pin)
    }

    @Test
    fun sshAuthVariantsZeroSecretsAndClearIdentityOnClose() {
        val secret = "synthetic-password".toByteArray(Charsets.UTF_8)
        SshAuth.Password(secret).use { }
        assertArrayEquals(ByteArray(secret.size), secret)

        val key = "synthetic-key".toByteArray(Charsets.UTF_8)
        val pass = "synthetic-pass".toByteArray(Charsets.UTF_8)
        SshAuth.Imported(key, pass).use { }
        assertArrayEquals(ByteArray(key.size), key)
        assertArrayEquals(ByteArray(pass.size), pass)

        val keyOnly = "synthetic-key-only".toByteArray(Charsets.UTF_8)
        SshAuth.Imported(keyOnly, null).use { }
        assertArrayEquals(ByteArray(keyOnly.size), keyOnly)

        val identity = FakeIdentity()
        SshAuth.Device(identity).use { }
        assertEquals(1, identity.cleared.get())
    }

    @Test
    fun connectZeroesImportedKeyAndClearsDeviceIdentityEvenOnFailure() {
        val transport = JschTransport()
        val target = SshTarget("127.0.0.1", 1, "ops")

        val badKey = "missing pem markers".toByteArray(Charsets.UTF_8)
        val pass = "pass".toByteArray(Charsets.UTF_8)
        try {
            transport.connect(target, pinA, SshAuth.Imported(badKey, pass), SshAttempt())
            fail("Expected INVALID_KEY for malformed key boundary")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_KEY, failure.reason)
        }
        assertArrayEquals(ByteArray(badKey.size), badKey)
        assertArrayEquals(ByteArray(pass.size), pass)

        val deviceIdentity = FakeIdentity()
        try {
            transport.connect(target, pinA, SshAuth.Device(deviceIdentity), SshAttempt())
            fail("Expected failure connecting to closed port")
        } catch (_: SshFailure) {
            // Expected.
        }
        assertTrue(deviceIdentity.cleared.get() >= 1)
    }

    @Test
    fun classifyHandshakeFailureDistinguishesPostKexIoFromDenied() {
        assertEquals(SshProblem.TIMEOUT, classifyHandshakeFailure(SocketTimeoutException("read timeout"), hasHostKey = true))
        assertEquals(
            SshProblem.TIMEOUT,
            classifyHandshakeFailure(JSchException("wrap", SocketTimeoutException("timeout")), hasHostKey = true),
        )
        assertEquals(SshProblem.UNREACHABLE, classifyHandshakeFailure(EOFException("eof"), hasHostKey = true))
        assertEquals(
            SshProblem.UNREACHABLE,
            classifyHandshakeFailure(JSchException("Session.connect: reset", IOException("reset")), hasHostKey = true),
        )
        assertEquals(
            SshProblem.UNREACHABLE,
            classifyHandshakeFailure(JSchException("connection is closed by foreign host"), hasHostKey = true),
        )
        assertEquals(
            SshProblem.UNREACHABLE,
            classifyHandshakeFailure(JSchException("Packet corrupt"), hasHostKey = true),
        )
        assertEquals(
            SshProblem.DENIED,
            classifyHandshakeFailure(JSchException("Auth fail for methods 'publickey'"), hasHostKey = true),
        )
        assertEquals(
            SshProblem.DENIED,
            classifyHandshakeFailure(JSchException("Credential required"), hasHostKey = true),
        )
        assertEquals(
            SshProblem.UNREACHABLE,
            classifyHandshakeFailure(JSchException("Auth fail"), hasHostKey = false),
        )
    }

    @Test
    fun runWithDeadlineNeverOverridesCancelledOrHostChangedAndIsolatesHungCalls() {
        val cancelledTimeout = AtomicBoolean(false)
        try {
            runWithDeadline(
                timeoutMs = 20L,
                onTimeout = { cancelledTimeout.set(true) },
            ) {
                Thread.sleep(80L)
                throw SshFailure(SshProblem.CANCELLED)
            }
            fail("Expected CANCELLED")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.CANCELLED, failure.reason)
        }
        assertTrue(cancelledTimeout.get())

        try {
            runWithDeadline(
                timeoutMs = 20L,
                onTimeout = { },
            ) {
                Thread.sleep(80L)
                throw SshFailure(SshProblem.HOST_CHANGED, pinB)
            }
            fail("Expected HOST_CHANGED")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.HOST_CHANGED, failure.reason)
            assertEquals(pinB, failure.observed)
        }

        // One hung onTimeout must not delay another call's timeout.
        val releaseHung = CountDownLatch(1)
        val releaseFast = CountDownLatch(1)
        val fastTimeoutAt = AtomicLong(0L)
        val started = System.nanoTime()
        val hungDone = CountDownLatch(1)
        val fastDone = CountDownLatch(1)
        val fastTimedOut = AtomicBoolean(false)

        Thread {
            try {
                runWithDeadline(timeoutMs = 30L, onTimeout = { releaseHung.await(5, TimeUnit.SECONDS) }) {
                    releaseHung.await(5, TimeUnit.SECONDS)
                }
            } catch (_: SshFailure) {
                // Expected.
            } finally {
                hungDone.countDown()
            }
        }.apply { isDaemon = true; start() }

        Thread {
            try {
                runWithDeadline(
                    timeoutMs = 50L,
                    onTimeout = {
                        fastTimeoutAt.set(System.nanoTime())
                        releaseFast.countDown()
                    },
                ) {
                    releaseFast.await(5, TimeUnit.SECONDS)
                }
            } catch (failure: SshFailure) {
                fastTimedOut.set(failure.reason == SshProblem.TIMEOUT)
            } finally {
                fastDone.countDown()
            }
        }.apply { isDaemon = true; start() }

        assertTrue(fastDone.await(600L, TimeUnit.MILLISECONDS))
        assertTrue("Expected fast call to fail with TIMEOUT", fastTimedOut.get())
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(fastTimeoutAt.get() - started)
        assertTrue("Expected fast timeout under 500ms, got ${elapsedMs}ms", elapsedMs < 500L)
        releaseHung.countDown()
        assertTrue(hungDone.await(1_000L, TimeUnit.MILLISECONDS))
    }

    @Test
    fun identicalLabelsAndMultipleAccountsRemainStrictlyIsolated() {
        val storage = MemoryStorage()
        val store = VersionedSshProfileStore(storage)

        val hostOneOps = SshProfile(uuid(1), "Production", SshTarget("alpha.example", 22, "ops"), pinA)
        val hostTwoOps = SshProfile(uuid(2), "Production", SshTarget("beta.example", 22, "ops"), pinB)
        val hostOneDeploy = SshProfile(uuid(3), "Production", SshTarget("alpha.example", 22, "deploy"))

        assertTrue(store.save(ProfileCatalog(profiles = listOf(hostOneOps, hostTwoOps, hostOneDeploy))))
        val loaded = (store.load() as ProfileStoreResult.Ok).catalog.profiles.associateBy { it.id }

        assertEquals(3, loaded.size)
        assertEquals(pinA, loaded[hostOneOps.id]?.pin)
        assertEquals(pinB, loaded[hostTwoOps.id]?.pin)
        assertNull(loaded[hostOneDeploy.id]?.pin)

        // Pinning deploy account on host one must not affect ops account or host two.
        val updatedDeploy = hostOneDeploy.verify(pinB, fpB)
        val updatedCatalog = ProfileCatalog(profiles = listOf(hostOneOps, hostTwoOps, updatedDeploy))
        assertTrue(store.save(updatedCatalog))

        val after = (store.load() as ProfileStoreResult.Ok).catalog.profiles.associateBy { it.id }
        assertEquals(pinA, after[hostOneOps.id]?.pin)
        assertEquals(pinB, after[hostTwoOps.id]?.pin)
        assertEquals(pinB, after[hostOneDeploy.id]?.pin)
        assertEquals("alpha.example", after[hostOneOps.id]?.target?.normalizedHost)
        assertEquals("beta.example", after[hostTwoOps.id]?.target?.normalizedHost)
        assertEquals("deploy", after[hostOneDeploy.id]?.target?.account)
    }
}
