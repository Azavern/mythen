package com.mythen.core.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProxyJumpAndExecTest {
    private val fp1 = "SHA256:" + "A".repeat(43)
    private val fp2 = "SHA256:" + "B".repeat(43)
    private val fp3 = "SHA256:" + "C".repeat(43)
    private val fp4 = "SHA256:" + "D".repeat(43)
    private val fp5 = "SHA256:" + "E".repeat(43)

    private val pin1 = HostPin("ssh-ed25519", fp1)
    private val pin2 = HostPin("ssh-ed25519", fp2)
    private val pin3 = HostPin("ssh-ed25519", fp3)
    private val pin4 = HostPin("ssh-ed25519", fp4)
    private val pin5 = HostPin("ssh-ed25519", fp5)

    private fun uuid(n: Int): String =
        UUID.fromString("00000000-0000-4000-8000-${n.toString().padStart(12, '0')}").toString()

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

    private class RecordingConnection(
        val label: String,
        val onDirectTcpIp: ((String, Int, Long) -> TunnelStreams)? = null,
    ) : SshConnection {
        private val open = AtomicBoolean(true)
        var closeCount = 0
            private set

        override val active: Boolean
            get() = open.get()

        override fun inspect(): HostReport = HostReport("ubuntu", "24.04", "x86_64", "ops", true)

        override fun openDirectTcpIp(remoteHost: String, remotePort: Int, timeoutMs: Long): TunnelStreams {
            return onDirectTcpIp?.invoke(remoteHost, remotePort, timeoutMs)
                ?: super.openDirectTcpIp(remoteHost, remotePort, timeoutMs)
        }

        override fun close() {
            open.set(false)
            closeCount++
        }
    }

    @Test
    fun sshProfileJumpProfileIdValidatesUuidAndRoundTripsWithLegacyFallback() {
        val storage = MemoryStorage()
        val store = VersionedSshProfileStore(storage)

        val bastion = SshProfile(uuid(1), "Bastion", SshTarget("bastion.example", 22, "ops"), pin1)
        val target = SshProfile(
            id = uuid(2),
            label = "Private App",
            target = SshTarget("10.0.1.5", 22, "deploy"),
            pin = pin2,
            jumpProfileId = bastion.id,
        )
        assertEquals(bastion.id, target.jumpProfileId)
        assertTrue(store.save(ProfileCatalog(profiles = listOf(bastion, target))))

        val loaded = (store.load() as ProfileStoreResult.Ok).catalog
        assertNull(loaded.findById(bastion.id)?.jumpProfileId)
        assertEquals(bastion.id, loaded.findById(target.id)?.jumpProfileId)

        // Legacy JSON without jumpProfileId deserializes cleanly with null.
        val legacyJson = """{"version":1,"profiles":[""" +
            """{"id":"${uuid(3)}","label":"Old","target":{"host":"old.example","port":22,"account":"ops"}}]}"""
        storage.primary = legacyJson.toByteArray(Charsets.UTF_8)
        val legacyLoaded = (store.load() as ProfileStoreResult.Ok).catalog.profiles.single()
        assertNull(legacyLoaded.jumpProfileId)

        // Invalid non-UUID or non-canonical uppercase jumpProfileId is rejected.
        for (badJump in listOf("", "not-a-uuid", "12345", "00000000-0000-4000-8000-00000000000A")) {
            try {
                SshProfile(uuid(4), "Bad", SshTarget("bad.example", 22, "ops"), jumpProfileId = badJump)
                fail("Expected IllegalArgumentException for jumpProfileId=$badJump")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
    }

    @Test
    fun updateProfileClearsPinOnHostOrPortChangeAndPreservesPinOnLabelOrAccountChange() {
        val p1 = SshProfile(uuid(1), "Prod", SshTarget("alpha.example", 22, "ops"), pin1)
        val p2 = SshProfile(uuid(2), "Staging", SshTarget("beta.example", 22, "ops"), pin2)
        val catalog = ProfileCatalog(profiles = listOf(p1, p2))

        // Changing host clears pin automatically, even if caller copied old pin.
        val hostChanged = catalog.updateProfile(p1.copy(target = SshTarget("alpha-new.example", 22, "ops")))
        assertNull(hostChanged.findById(p1.id)?.pin)
        assertEquals(pin2, hostChanged.findById(p2.id)?.pin)

        // Changing port clears pin automatically.
        val portChanged = catalog.updateProfile(p1.copy(target = SshTarget("alpha.example", 2222, "ops")))
        assertNull(portChanged.findById(p1.id)?.pin)

        // SshProfile.withEdit also clears pin on host/port change.
        val editedViaHelper = p1.withEdit(target = SshTarget("gamma.example", 22, "ops"))
        assertNull(editedViaHelper.pin)

        // Changing only label, account, or host case preserves verified pin.
        val labelAndAccountChanged = catalog.updateProfile(
            p1.copy(label = "Prod Primary", target = SshTarget("ALPHA.EXAMPLE", 22, "deploy")),
        )
        assertEquals(pin1, labelAndAccountChanged.findById(p1.id)?.pin)
        assertEquals("Prod Primary", labelAndAccountChanged.findById(p1.id)?.label)

        // Re-pinning after endpoint change works once host/port already match stored profile.
        val repinned = hostChanged.findById(p1.id)!!.verify(pin3, fp3)
        val savedRepinned = hostChanged.updateProfile(repinned)
        assertEquals(pin3, savedRepinned.findById(p1.id)?.pin)

        // Missing profile ID fails with INVALID_TARGET.
        try {
            catalog.updateProfile(SshProfile(uuid(99), "Ghost", SshTarget("ghost.example", 22, "ops")))
            fail("Expected INVALID_TARGET")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }

        // Colliding target fails with DUPLICATE.
        try {
            catalog.updateProfile(p1.copy(target = SshTarget("beta.example", 22, "ops")))
            fail("Expected DUPLICATE")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.DUPLICATE, failure.reason)
        }
    }

    @Test
    fun resolveHostChainOrdersHopsAndRejectsCyclesMissingHopsAndExcessiveDepth() {
        val h1 = SshProfile(uuid(1), "Hop 1", SshTarget("h1.example", 22, "ops"), pin1)
        val h2 = SshProfile(uuid(2), "Hop 2", SshTarget("h2.example", 22, "ops"), pin2, jumpProfileId = h1.id)
        val h3 = SshProfile(uuid(3), "Hop 3", SshTarget("h3.example", 22, "ops"), pin3, jumpProfileId = h2.id)
        val h4 = SshProfile(uuid(4), "Hop 4", SshTarget("h4.example", 22, "ops"), pin4, jumpProfileId = h3.id)
        val h5 = SshProfile(uuid(5), "Hop 5", SshTarget("h5.example", 22, "ops"), pin5, jumpProfileId = h4.id)
        val catalog = ProfileCatalog(profiles = listOf(h1, h2, h3, h4, h5))

        // Direct 1-hop and 4-hop chains resolve in outermost-to-target order.
        assertEquals(listOf(h1), resolveHostChain(catalog, h1.id))
        assertEquals(listOf(h1, h2, h3, h4), resolveHostChain(catalog, h4.id, maxHops = 4))

        // Exceeding maxHops fails with INVALID_TARGET.
        try {
            resolveHostChain(catalog, h5.id, maxHops = 4)
            fail("Expected INVALID_TARGET for 5 hops with maxHops=4")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }

        // Missing target fails with INVALID_TARGET.
        try {
            resolveHostChain(catalog, uuid(999))
            fail("Expected INVALID_TARGET for missing target")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }

        // Missing jump profile fails with INVALID_TARGET.
        val brokenJump = SshProfile(uuid(10), "Orphan", SshTarget("orphan.example", 22, "ops"), jumpProfileId = uuid(777))
        try {
            resolveHostChain(ProfileCatalog(profiles = listOf(brokenJump)), brokenJump.id)
            fail("Expected INVALID_TARGET for missing jumpProfileId")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }

        // Self-loop fails with INVALID_TARGET.
        val selfLoop = SshProfile(uuid(20), "Self", SshTarget("self.example", 22, "ops"), jumpProfileId = uuid(20))
        try {
            resolveHostChain(ProfileCatalog(profiles = listOf(selfLoop)), selfLoop.id)
            fail("Expected INVALID_TARGET for self-loop")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }

        // Two-hop and three-hop cycles fail with INVALID_TARGET.
        val cycA = SshProfile(uuid(30), "A", SshTarget("a.example", 22, "ops"), jumpProfileId = uuid(32))
        val cycB = SshProfile(uuid(31), "B", SshTarget("b.example", 22, "ops"), jumpProfileId = uuid(30))
        val cycC = SshProfile(uuid(32), "C", SshTarget("c.example", 22, "ops"), jumpProfileId = uuid(31))
        try {
            resolveHostChain(ProfileCatalog(profiles = listOf(cycA, cycB, cycC)), cycA.id)
            fail("Expected INVALID_TARGET for 3-node cycle")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.INVALID_TARGET, failure.reason)
        }
    }

    @Test
    fun connectAndProbeHostChainEnforceEveryHopPinBeforeAuthAndCloseHopsOnFailure() {
        val bastion = SshProfile(uuid(1), "Bastion", SshTarget("bastion.example", 22, "ops"), pin1)
        val innerJump = SshProfile(uuid(2), "Inner", SshTarget("10.0.0.2", 22, "ops"), pin2, jumpProfileId = bastion.id)
        val target = SshProfile(uuid(3), "Target", SshTarget("10.0.0.3", 22, "deploy"), pin3, jumpProfileId = innerJump.id)
        val catalog = ProfileCatalog(profiles = listOf(bastion, innerJump, target))

        val events = mutableListOf<String>()
        val createdConnections = mutableListOf<RecordingConnection>()
        val transport = object : SshTransport {
            override fun probe(target: SshTarget, guard: SshGuard): HostPin = pin1

            override fun connect(target: SshTarget, pin: HostPin, auth: SshAuth, guard: SshGuard): SshConnection {
                auth.close()
                events.add("direct:${target.normalizedHost}:${pin.fingerprint}")
                return RecordingConnection(target.normalizedHost).also { createdConnections.add(it) }
            }

            override fun probeThroughJump(jumpConnection: SshConnection, target: SshTarget, guard: SshGuard): HostPin {
                val parent = (jumpConnection as RecordingConnection).label
                events.add("probe:$parent->${target.normalizedHost}")
                return pin3
            }

            override fun connectThroughJump(
                jumpConnection: SshConnection,
                target: SshTarget,
                pin: HostPin,
                auth: SshAuth,
                guard: SshGuard,
            ): SshConnection {
                auth.close()
                val parent = (jumpConnection as RecordingConnection).label
                events.add("jump:$parent->${target.normalizedHost}:${pin.fingerprint}")
                return RecordingConnection(target.normalizedHost).also { createdConnections.add(it) }
            }
        }

        // Full 3-hop connect verifies and chains every hop, then closes all 3 in reverse order.
        val chained = connectHostChain(
            catalog = catalog,
            targetProfileId = target.id,
            transport = transport,
            authForHop = { SshAuth.Password("pw".toByteArray()) },
            guard = SshAttempt(),
        )
        assertTrue(chained.active)
        assertEquals(
            listOf(
                "direct:bastion.example:$fp1",
                "jump:bastion.example->10.0.0.2:$fp2",
                "jump:10.0.0.2->10.0.0.3:$fp3",
            ),
            events,
        )
        chained.close()
        assertFalse(chained.active)
        assertTrue(createdConnections.all { it.closeCount == 1 })

        // Probing an unpinned target succeeds when jump hops are pinned, and closes jump hops after probe.
        val unpinnedTarget = target.copy(pin = null)
        val probeCatalog = ProfileCatalog(profiles = listOf(bastion, innerJump, unpinnedTarget))
        events.clear()
        createdConnections.clear()
        val observedPin = probeHostChain(
            catalog = probeCatalog,
            targetProfileId = unpinnedTarget.id,
            transport = transport,
            authForHop = { SshAuth.Password("pw".toByteArray()) },
            guard = SshAttempt(),
        )
        assertEquals(pin3, observedPin)
        assertEquals(2, createdConnections.size)
        assertTrue(createdConnections.all { !it.active && it.closeCount == 1 })

        // Unpinned intermediate jump hop blocks BEFORE requesting any credential (SEC-002).
        val unpinnedJumpCatalog = ProfileCatalog(
            profiles = listOf(bastion, innerJump.copy(pin = null), target),
        )
        var authRequests = 0
        try {
            connectHostChain(
                catalog = unpinnedJumpCatalog,
                targetProfileId = target.id,
                transport = transport,
                authForHop = {
                    authRequests++
                    SshAuth.Password("pw".toByteArray())
                },
                guard = SshAttempt(),
            )
            fail("Expected WRONG_PIN when intermediate jump host has no pin")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.WRONG_PIN, failure.reason)
        }
        assertEquals(0, authRequests)

        // HOST_CHANGED on hop 2 closes hop 1 cleanly and sends zero auth to hop 3.
        val closedBeforeError = mutableListOf<RecordingConnection>()
        val failingHop2Transport = object : SshTransport {
            override fun probe(target: SshTarget, guard: SshGuard): HostPin = pin1
            override fun connect(target: SshTarget, pin: HostPin, auth: SshAuth, guard: SshGuard): SshConnection {
                auth.close()
                return RecordingConnection(target.normalizedHost).also { closedBeforeError.add(it) }
            }
            override fun connectThroughJump(
                jumpConnection: SshConnection,
                target: SshTarget,
                pin: HostPin,
                auth: SshAuth,
                guard: SshGuard,
            ): SshConnection {
                auth.close()
                throw SshFailure(SshProblem.HOST_CHANGED, pin5)
            }
        }
        val authRequestedHops = mutableListOf<String>()
        try {
            connectHostChain(
                catalog = catalog,
                targetProfileId = target.id,
                transport = failingHop2Transport,
                authForHop = { hop ->
                    authRequestedHops.add(hop.id)
                    SshAuth.Password("pw".toByteArray())
                },
                guard = SshAttempt(),
            )
            fail("Expected HOST_CHANGED on hop 2")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.HOST_CHANGED, failure.reason)
            assertEquals(pin5, failure.observed)
        }
        assertEquals(listOf(bastion.id, innerJump.id), authRequestedHops)
        assertEquals(1, closedBeforeError.single().closeCount)
        assertFalse(closedBeforeError.single().active)
    }

    @Test
    fun directTcpIpSocketFactoryTunnelsInProcessWithoutOpeningLocalhostPorts() {
        val inboundData = "SSH-2.0-SyntheticPeer\r\n".toByteArray(Charsets.UTF_8)
        val outboundCapture = ByteArrayOutputStream()
        val streamsClosed = AtomicBoolean(false)
        var capturedHost: String? = null
        var capturedPort = -1

        val fakeJump = RecordingConnection("bastion") { remoteHost, remotePort, _ ->
            capturedHost = remoteHost
            capturedPort = remotePort
            object : TunnelStreams {
                override val active: Boolean get() = !streamsClosed.get()
                override val inputStream: InputStream = ByteArrayInputStream(inboundData)
                override val outputStream: OutputStream = outboundCapture
                override fun close() {
                    streamsClosed.set(true)
                }
            }
        }

        val factory = DirectTcpIpSocketFactory(fakeJump, timeoutMs = 4_000L)
        val socket = factory.createSocket("10.0.0.99", 2222)
        assertEquals("10.0.0.99", capturedHost)
        assertEquals(2222, capturedPort)
        assertTrue(socket.isConnected)
        assertFalse(socket.isClosed)
        // Must handle JSch socket option calls safely in memory without binding any OS port.
        socket.tcpNoDelay = true
        socket.soTimeout = 5_000
        assertEquals(5_000, socket.soTimeout)

        val readBytes = factory.getInputStream(socket).readBytes()
        assertArrayEquals(inboundData, readBytes)
        val writeBytes = "SSH-2.0-Mythen\r\n".toByteArray(Charsets.UTF_8)
        factory.getOutputStream(socket).write(writeBytes)
        assertArrayEquals(writeBytes, outboundCapture.toByteArray())

        socket.close()
        assertTrue(streamsClosed.get())
        assertTrue(socket.isClosed)

        // JschTransport.connectThroughJump and probeThroughJump reject inactive jump connections
        // and still zero caller credentials before returning.
        val transport = JschTransport()
        val inactiveJump = RecordingConnection("closed-bastion").apply { close() }
        val pw = "jump-secret-pw".toByteArray(Charsets.UTF_8)
        try {
            transport.connectThroughJump(
                inactiveJump,
                SshTarget("10.0.0.5", 22, "ops"),
                pin2,
                SshAuth.Password(pw),
                SshAttempt(),
            )
            fail("Expected UNREACHABLE for inactive jump connection")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNREACHABLE, failure.reason)
        }
        assertArrayEquals(ByteArray(pw.size), pw)

        try {
            transport.probeThroughJump(inactiveJump, SshTarget("10.0.0.5", 22, "ops"), SshAttempt())
            fail("Expected UNREACHABLE for probeThroughJump on inactive jump connection")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNREACHABLE, failure.reason)
        }

        // JschTransport.connectThroughJump propagates UNSUPPORTED from a jump connection lacking
        // direct-tcpip support and zeroes credentials cleanly.
        val noDirectTcpJump = RecordingConnection("no-direct-tcpip")
        val pw2 = "jump-secret-pw-2".toByteArray(Charsets.UTF_8)
        try {
            transport.connectThroughJump(
                noDirectTcpJump,
                SshTarget("10.0.0.6", 22, "ops"),
                pin2,
                SshAuth.Password(pw2),
                SshAttempt(),
            )
            fail("Expected UNSUPPORTED when jump connection lacks openDirectTcpIp")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }
        assertArrayEquals(ByteArray(pw2.size), pw2)
    }

    @Test
    fun legacyFakesThrowUnsupportedForExecCommandDirectTcpIpAndJumpTransport() {
        val legacyConnection = object : SshConnection {
            override val active: Boolean = true
            override fun inspect(): HostReport = HostReport("ubuntu", "24.04", "x86_64", "ops", false)
            override fun close() = Unit
        }
        try {
            legacyConnection.execCommand("uname -a")
            fail("Expected UNSUPPORTED for default execCommand")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }
        try {
            legacyConnection.openDirectTcpIp("10.0.0.1", 22)
            fail("Expected UNSUPPORTED for default openDirectTcpIp")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }

        val legacyTransport = object : SshTransport {
            override fun probe(target: SshTarget, guard: SshGuard): HostPin = pin1
            override fun connect(target: SshTarget, pin: HostPin, auth: SshAuth, guard: SshGuard): SshConnection =
                legacyConnection
        }
        val target = SshTarget("10.0.0.1", 22, "ops")
        try {
            legacyTransport.probeThroughJump(legacyConnection, target, SshAttempt())
            fail("Expected UNSUPPORTED for default probeThroughJump")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }
        try {
            legacyTransport.connectThroughJump(
                legacyConnection,
                target,
                pin1,
                SshAuth.Password("pw".toByteArray()),
                SshAttempt(),
            )
            fail("Expected UNSUPPORTED for default connectThroughJump")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.UNSUPPORTED, failure.reason)
        }
    }

    @Test
    fun passphraseEncryptedOpenSshAndPemKeysDecryptWithValidPassphraseRejectWrongOrMissingAndZeroBuffers() {
        JschTransport.ensureBouncyCastleKeyConfig()
        val keyGenClient = JSch()
        val validPassphrase = "synthetic-passphrase-42"

        // 1. Ephemeral OpenSSH v1 encrypted Ed25519 key.
        val edPair = KeyPair.genKeyPair(keyGenClient, KeyPair.ED25519)
        val edOut = ByteArrayOutputStream()
        edPair.writeOpenSSHv1PrivateKey(edOut, validPassphrase.toByteArray(Charsets.UTF_8))
        val encryptedOpenSshEd25519 = edOut.toByteArray()
        edPair.dispose()

        // 2. Ephemeral PEM encrypted RSA key.
        val rsaPair = KeyPair.genKeyPair(keyGenClient, KeyPair.RSA, 2048)
        val rsaOut = ByteArrayOutputStream()
        rsaPair.writePrivateKey(rsaOut, validPassphrase.toByteArray(Charsets.UTF_8))
        val encryptedPemRsa = rsaOut.toByteArray()
        rsaPair.dispose()

        for ((label, keyBytes) in listOf("OpenSSH-Ed25519" to encryptedOpenSshEd25519, "PEM-RSA" to encryptedPemRsa)) {
            assertEquals("$label boundary", KeyBoundaryStatus.OK, validatePrivateKeyBoundary(keyBytes))

            // Valid passphrase decrypts cleanly.
            val okClient = JSch()
            val okPass = validPassphrase.toByteArray(Charsets.UTF_8)
            val identity = loadImportedIdentity(okClient, keyBytes.copyOf(), okPass)
            assertFalse("$label should be decrypted", identity.isEncrypted)
            assertNotNull("$label should have publicKeyBlob", identity.publicKeyBlob)
            okClient.removeAllIdentity()

            // Wrong passphrase fails with INVALID_KEY and zeroes buffers via JschTransport.connect.
            val transport = JschTransport()
            val wrongKeyCopy = keyBytes.copyOf()
            val wrongPass = "wrong-passphrase".toByteArray(Charsets.UTF_8)
            try {
                transport.connect(
                    SshTarget("127.0.0.1", 1, "ops"),
                    pin1,
                    SshAuth.Imported(wrongKeyCopy, wrongPass),
                    SshAttempt(),
                )
                fail("$label expected INVALID_KEY for wrong passphrase")
            } catch (failure: SshFailure) {
                assertEquals("$label wrong passphrase", SshProblem.INVALID_KEY, failure.reason)
            }
            assertArrayEquals("$label key zeroed on wrong passphrase", ByteArray(wrongKeyCopy.size), wrongKeyCopy)
            assertArrayEquals("$label pass zeroed on wrong passphrase", ByteArray(wrongPass.size), wrongPass)

            // Missing passphrase fails with INVALID_KEY and zeroes key buffer.
            val missingPassKeyCopy = keyBytes.copyOf()
            try {
                transport.connect(
                    SshTarget("127.0.0.1", 1, "ops"),
                    pin1,
                    SshAuth.Imported(missingPassKeyCopy, null),
                    SshAttempt(),
                )
                fail("$label expected INVALID_KEY for missing passphrase")
            } catch (failure: SshFailure) {
                assertEquals("$label missing passphrase", SshProblem.INVALID_KEY, failure.reason)
            }
            assertArrayEquals("$label key zeroed on missing passphrase", ByteArray(missingPassKeyCopy.size), missingPassKeyCopy)

            // Valid passphrase passes key decryption stage in connect (fails at transport/closed port, NOT INVALID_KEY)
            // and still zeroes both buffers in finally!
            val validKeyCopy = keyBytes.copyOf()
            val validPassCopy = validPassphrase.toByteArray(Charsets.UTF_8)
            try {
                transport.connect(
                    SshTarget("127.0.0.1", 1, "ops"),
                    pin1,
                    SshAuth.Imported(validKeyCopy, validPassCopy),
                    SshAttempt(),
                )
                fail("$label expected connection error on closed loopback port")
            } catch (failure: SshFailure) {
                assertTrue(
                    "$label valid passphrase must pass key decryption and fail at transport, got ${failure.reason}",
                    failure.reason == SshProblem.UNREACHABLE || failure.reason == SshProblem.TIMEOUT,
                )
            }
            assertArrayEquals("$label key zeroed after connect", ByteArray(validKeyCopy.size), validKeyCopy)
            assertArrayEquals("$label pass zeroed after connect", ByteArray(validPassCopy.size), validPassCopy)
        }
    }

    @Test
    fun collectBoundedStreamsHandlesConcurrentLargeStdoutStderrAndTruncation() {
        // Exact boundary without truncation.
        val exact = collectBoundedStreams(
            ByteArrayInputStream("hello".toByteArray()),
            ByteArrayInputStream("world".toByteArray()),
            maxOutputBytes = 10,
        )
        assertFalse(exact.truncated)
        assertEquals("hello", String(exact.stdout, Charsets.UTF_8))
        assertEquals("world", String(exact.stderr, Charsets.UTF_8))

        // Concurrent large pipes (> 64 KiB each) must never deadlock and must enforce shared budget.
        val outPipeIn = PipedInputStream(4096)
        val outPipeOut = PipedOutputStream(outPipeIn)
        val errPipeIn = PipedInputStream(4096)
        val errPipeOut = PipedOutputStream(errPipeIn)
        val totalWritten = AtomicInteger(0)

        val outWriter = Thread {
            outPipeOut.use { out ->
                val chunk = ByteArray(1024) { 'O'.code.toByte() }
                repeat(80) {
                    out.write(chunk)
                    totalWritten.addAndGet(chunk.size)
                }
            }
        }
        val errWriter = Thread {
            errPipeOut.use { err ->
                val chunk = ByteArray(1024) { 'E'.code.toByte() }
                repeat(80) {
                    err.write(chunk)
                    totalWritten.addAndGet(chunk.size)
                }
            }
        }
        outWriter.start()
        errWriter.start()

        val bounded = collectBoundedStreams(outPipeIn, errPipeIn, maxOutputBytes = 16_384)
        outWriter.join(5_000)
        errWriter.join(5_000)

        assertTrue(bounded.truncated)
        assertEquals(160 * 1024, totalWritten.get())
        assertTrue(bounded.stdout.size + bounded.stderr.size <= 16_384)
        assertEquals(16_384, bounded.stdout.size + bounded.stderr.size)
    }

    @Test
    fun execResultEqualityComparesByteArraysByContent() {
        val a = ExecResult(0, byteArrayOf(1, 2), byteArrayOf(3), truncated = false)
        val b = ExecResult(0, byteArrayOf(1, 2), byteArrayOf(3), truncated = false)
        val c = ExecResult(1, byteArrayOf(1, 2), byteArrayOf(3), truncated = false)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertFalse(a == c)
    }
}
