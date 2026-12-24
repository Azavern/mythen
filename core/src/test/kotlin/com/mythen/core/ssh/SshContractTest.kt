package com.mythen.core.ssh

import com.mythen.core.ProtectedStorage
import com.mythen.core.StorageReadResult
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SshContractTest {
    private val validFingerprintA = "SHA256:" + "A".repeat(43)
    private val validFingerprintB = "SHA256:" + "B".repeat(43)
    private val validPinA = HostPin("ssh-ed25519", validFingerprintA)
    private val validPinB = HostPin("ecdsa-sha2-nistp256", validFingerprintB)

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

    private fun uuid(n: Int): String = UUID.fromString("00000000-0000-4000-8000-${n.toString().padStart(12, '0')}").toString()

    @Test
    fun sshTargetNormalizesCaseWhitespaceAndIpv6Brackets() {
        val dns = SshTarget("  Example.COM  ", 22, "OpsUser")
        assertEquals("example.com", dns.normalizedHost)
        assertEquals("OpsUser", dns.account)

        val ipv6Bracketed = SshTarget("  [2001:DB8::1] ", 2222, "admin")
        val ipv6Plain = SshTarget("2001:db8::1", 2222, "admin")
        assertEquals("2001:db8::1", ipv6Bracketed.normalizedHost)
        assertEquals(ipv6Plain, ipv6Bracketed)
        assertEquals(ipv6Plain.hashCode(), ipv6Bracketed.hashCode())

        val loopback = SshTarget("[::1]", 22, "alice")
        assertEquals("::1", loopback.normalizedHost)
        assertEquals(SshTarget("::1", 22, "alice"), loopback)
    }

    @Test
    fun sshTargetRejectsInvalidHostsPortsAndAccounts() {
        val invalidCases = listOf(
            Triple("[example.com]", 22, "alice"),
            Triple("[::1", 22, "alice"),
            Triple("::1]", 22, "alice"),
            Triple("bad host.example", 22, "alice"),
            Triple("example.com", 0, "alice"),
            Triple("example.com", 65536, "alice"),
            Triple("example.com", 22, "-baduser"),
            Triple("example.com", 22, "alice;id"),
        )
        for ((host, port, account) in invalidCases) {
            try {
                SshTarget(host, port, account)
                fail("Expected IllegalArgumentException for ($host, $port, $account)")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
    }

    @Test
    fun profileCatalogRejectsCaseAndIpv6DuplicateTargetsButAllowsDuplicateLabels() {
        val first = SshProfile(uuid(1), "Primary VPS", SshTarget("SERVER.LOCAL", 22, "ops"), validPinA)
        val caseDup = SshProfile(uuid(2), "Other label", SshTarget("server.local", 22, "ops"), validPinB)
        try {
            ProfileCatalog(profiles = listOf(first, caseDup))
            fail("Expected case-variant duplicate target rejection")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        val v6A = SshProfile(uuid(3), "Node", SshTarget("[2001:DB8::10]", 22, "ops"), validPinA)
        val v6B = SshProfile(uuid(4), "Node Copy", SshTarget("2001:db8::10", 22, "ops"), validPinB)
        try {
            ProfileCatalog(profiles = listOf(v6A, v6B))
            fail("Expected bracketed/unbracketed IPv6 duplicate target rejection")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        val dupId = SshProfile(uuid(1), "Different Host", SshTarget("other.example", 22, "ops"))
        try {
            ProfileCatalog(profiles = listOf(first, dupId))
            fail("Expected duplicate profile id rejection")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        val sameLabelDistinctHost = SshProfile(uuid(5), "Primary VPS", SshTarget("second.example", 22, "ops"))
        val sameHostDifferentAccount = SshProfile(uuid(6), "Primary VPS", SshTarget("server.local", 22, "deploy"))
        val catalog = ProfileCatalog(profiles = listOf(first, sameLabelDistinctHost, sameHostDifferentAccount))
        assertEquals(3, catalog.profiles.size)
    }

    @Test
    fun hostPinValidatesAlgorithmAndSha256Fingerprint() {
        val valid = HostPin("rsa-sha2-512", validFingerprintA)
        assertEquals("rsa-sha2-512", valid.algorithm)
        assertEquals(validFingerprintA, valid.fingerprint)

        val invalidPins = listOf(
            "ssh ed25519" to validFingerprintA,
            "ssh-ed25519" to "SHA256:" + "A".repeat(42),
            "ssh-ed25519" to "SHA256:" + "A".repeat(43) + "=",
            "ssh-ed25519" to "MD5:" + "A".repeat(43),
            "" to validFingerprintA,
        )
        for ((algo, fp) in invalidPins) {
            try {
                HostPin(algo, fp)
                fail("Expected IllegalArgumentException for HostPin($algo, $fp)")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
    }

    @Test
    fun validatePrivateKeyBoundaryCoversAllStatuses() {
        assertEquals(KeyBoundaryStatus.EMPTY, validatePrivateKeyBoundary(ByteArray(0)))
        assertEquals(KeyBoundaryStatus.EMPTY, validatePrivateKeyBoundary("  \r\n\t ".toByteArray(Charsets.UTF_8)))
        assertEquals(KeyBoundaryStatus.TOO_LARGE, validatePrivateKeyBoundary(ByteArray(32769)))
        assertEquals(KeyBoundaryStatus.TOO_LARGE, validatePrivateKeyBoundary("abc".toByteArray(Charsets.UTF_8), maxBytes = 2))

        val missingEnd = "-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n".toByteArray(Charsets.UTF_8)
        val missingBegin = "abc\n-----END OPENSSH PRIVATE KEY-----\n".toByteArray(Charsets.UTF_8)
        val reversed = "-----END PRIVATE KEY-----\nbody\n-----BEGIN PRIVATE KEY-----".toByteArray(Charsets.UTF_8)
        val plain = "not a key at all".toByteArray(Charsets.UTF_8)
        assertEquals(KeyBoundaryStatus.MISSING_BOUNDARIES, validatePrivateKeyBoundary(missingEnd))
        assertEquals(KeyBoundaryStatus.MISSING_BOUNDARIES, validatePrivateKeyBoundary(missingBegin))
        assertEquals(KeyBoundaryStatus.MISSING_BOUNDARIES, validatePrivateKeyBoundary(reversed))
        assertEquals(KeyBoundaryStatus.MISSING_BOUNDARIES, validatePrivateKeyBoundary(plain))

        val openSsh = "-----BEGIN OPENSSH PRIVATE KEY-----\nsynthetic\n-----END OPENSSH PRIVATE KEY-----\n"
            .toByteArray(Charsets.UTF_8)
        val rsa = "-----BEGIN RSA PRIVATE KEY-----\nsynthetic\n-----END RSA PRIVATE KEY-----"
            .toByteArray(Charsets.UTF_8)
        val pkcs8 = "-----BEGIN PRIVATE KEY-----\nsynthetic\n-----END PRIVATE KEY-----"
            .toByteArray(Charsets.UTF_8)
        val encrypted = "-----BEGIN ENCRYPTED PRIVATE KEY-----\nsynthetic\n-----END ENCRYPTED PRIVATE KEY-----"
            .toByteArray(Charsets.UTF_8)
        assertEquals(KeyBoundaryStatus.OK, validatePrivateKeyBoundary(openSsh))
        assertEquals(KeyBoundaryStatus.OK, validatePrivateKeyBoundary(rsa))
        assertEquals(KeyBoundaryStatus.OK, validatePrivateKeyBoundary(pkcs8))
        assertEquals(KeyBoundaryStatus.OK, validatePrivateKeyBoundary(encrypted))
    }

    @Test
    fun normalizePrivateKeyPemConvertsLineEndingsAndAppendsNewline() {
        val raw = "  \r\n-----BEGIN PRIVATE KEY-----\r\nline1\rline2\r\n-----END PRIVATE KEY-----  \r\n  "
            .toByteArray(Charsets.UTF_8)
        val normalized = String(normalizePrivateKeyPem(raw), Charsets.UTF_8)
        assertEquals("-----BEGIN PRIVATE KEY-----\nline1\nline2\n-----END PRIVATE KEY-----\n", normalized)
        assertEquals(0, normalizePrivateKeyPem("  \r\n ".toByteArray(Charsets.UTF_8)).size)
    }

    @Test
    fun isGuidedLinuxMatchesOnlyUbuntuLtsAndDebianStable() {
        assertTrue(isGuidedLinux("ubuntu", "22.04"))
        assertTrue(isGuidedLinux("Ubuntu", "24.04.1"))
        assertTrue(isGuidedLinux("ubuntu", "26.04"))
        assertTrue(isGuidedLinux("ubuntu", "26.04.2"))
        assertTrue(isGuidedLinux("debian", "12"))
        assertTrue(isGuidedLinux("Debian", "12.7"))
        assertTrue(isGuidedLinux("debian", "13"))
        assertTrue(isGuidedLinux("debian", "13.1"))

        assertFalse(isGuidedLinux("ubuntu", "20.04"))
        assertFalse(isGuidedLinux("ubuntu", "23.04"))
        assertFalse(isGuidedLinux("ubuntu", "25.10"))
        assertFalse(isGuidedLinux("ubuntu", "24.040"))
        assertFalse(isGuidedLinux("debian", "11"))
        assertFalse(isGuidedLinux("debian", "14"))
        assertFalse(isGuidedLinux("debian", "120"))
        assertFalse(isGuidedLinux("debian", "testing"))
        assertFalse(isGuidedLinux("alpine", "3.20"))
        assertFalse(isGuidedLinux("arch", "rolling"))
        assertFalse(isGuidedLinux("fedora", "41"))
        assertFalse(isGuidedLinux("unknown", "unknown"))
        assertFalse(isGuidedLinux("", ""))
    }

    @Test
    fun decodeInspectionHandlesCrlfLegacyAndCapabilityFlags() {
        val guided = decodeInspection("\"ubuntu\"\r\n\"24.04.1\"\r\nx86_64\r\nalice\r\nok\r\nok\r\n", "alice")
        assertEquals("ubuntu", guided.os)
        assertEquals("24.04.1", guided.version)
        assertEquals("x86_64", guided.arch)
        assertEquals("alice", guided.account)
        assertFalse(guided.sftp)
        assertTrue(guided.shellUsable)
        assertTrue(guided.packageReadUsable)
        assertTrue(guided.guidedSupported)

        val shellOnly = decodeInspection("alpine\n3.20\naarch64\nbob\nok\nno\n", "bob")
        assertEquals("alpine", shellOnly.os)
        assertTrue(shellOnly.shellUsable)
        assertFalse(shellOnly.packageReadUsable)
        assertFalse(shellOnly.sftp)
        assertFalse(shellOnly.guidedSupported)

        val restricted = decodeInspection("debian\r\n12.7\r\nx86_64\r\ncarol\r\nno\r\nno\r\n", "carol")
        assertFalse(restricted.shellUsable)
        assertFalse(restricted.packageReadUsable)
        assertTrue(restricted.guidedSupported)

        val legacy = decodeInspection("debian\r\n\"12\"\r\naarch64\r\ndave\r\n", "dave")
        assertEquals("debian", legacy.os)
        assertEquals("12", legacy.version)
        assertTrue(legacy.shellUsable)
        assertTrue(legacy.packageReadUsable)
        assertTrue(legacy.guidedSupported)

        try {
            decodeInspection("ubuntu\n24.04\nx86_64\nother\nok\nok\n", "alice")
            fail("Expected DENIED for mismatched account")
        } catch (failure: SshFailure) {
            assertEquals(SshProblem.DENIED, failure.reason)
        }

        val badOutputs = listOf(
            "ubuntu;id\n24.04\nx86_64\nalice\nok\nok\n",
            "ubuntu\n24.04\nx86_64\nalice\nmaybe\nok\n",
            "ubuntu\n24.04\nx86_64\nalice\nok\n",
        )
        for (bad in badOutputs) {
            try {
                decodeInspection(bad, "alice")
                fail("Expected UNSUPPORTED for $bad")
            } catch (failure: SshFailure) {
                assertEquals(SshProblem.UNSUPPORTED, failure.reason)
            }
        }
    }

    @Test
    fun versionedSshProfileStorePersistsRestoresBackupAndFailsClosed() {
        val storage = FakeProtectedStorage()
        val store = VersionedSshProfileStore(storage)

        val missing = store.load()
        assertTrue(missing is ProfileStoreResult.Ok)
        assertTrue((missing as ProfileStoreResult.Ok).catalog.profiles.isEmpty())

        val p1 = SshProfile(uuid(1), "VPS One", SshTarget("one.example", 22, "ops"), validPinA)
        val p2 = SshProfile(uuid(2), "VPS Two", SshTarget("two.example", 22, "ops"), validPinB)
        assertTrue(store.save(ProfileCatalog(profiles = listOf(p1))))
        assertTrue(store.save(ProfileCatalog(profiles = listOf(p1, p2))))
        assertNotNull(storage.backup)
        val rawJson = storage.primary!!.toString(Charsets.UTF_8)
        assertFalse(rawJson.contains("normalizedHost"))

        val reloaded = store.load() as ProfileStoreResult.Ok
        assertEquals(2, reloaded.catalog.profiles.size)

        // Corrupt primary with case-variant duplicate targets restores previous valid backup.
        val dupJson = """{"version":1,"profiles":[""" +
            """{"id":"${uuid(1)}","label":"A","target":{"host":"ONE.EXAMPLE","port":22,"account":"ops"}},""" +
            """{"id":"${uuid(2)}","label":"B","target":{"host":"one.example","port":22,"account":"ops"}}]}"""
        storage.primary = dupJson.toByteArray(Charsets.UTF_8)
        val restored = store.load()
        assertTrue(restored is ProfileStoreResult.Ok)
        assertEquals(1, (restored as ProfileStoreResult.Ok).catalog.profiles.size)

        // Corrupt primary must never overwrite the good backup during save().
        val savedBackup = storage.backup!!.copyOf()
        assertTrue(store.save(ProfileCatalog(profiles = listOf(p2))))
        assertEquals(savedBackup.toString(Charsets.UTF_8), storage.backup!!.toString(Charsets.UTF_8))

        // Invalid UTF-8 with missing backup fails closed.
        storage.primary = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        storage.backup = null
        assertTrue(store.load() is ProfileStoreResult.Unavailable)

        // Unavailable storage fails closed and never falls back to empty catalog or plaintext.
        storage.unavailableReason = "keystore_locked"
        val unavailable = store.load()
        assertTrue(unavailable is ProfileStoreResult.Unavailable)
        assertEquals("keystore_locked", (unavailable as ProfileStoreResult.Unavailable).reason)
        assertFalse(store.save(ProfileCatalog(profiles = listOf(p1))))
    }

    @Test
    fun savedKeyReferenceRoundTripsClearsAndHandlesLegacyJson() {
        val storage = FakeProtectedStorage()
        val store = VersionedSshProfileStore(storage)
        val uri = "content://com.android.externalstorage.documents/document/primary%3Assh%2Fid_ed25519"
        val name = "id_ed25519"

        val base = SshProfile(uuid(10), "Saved Key Host", SshTarget("host.example", 22, "ops"), validPinA)
        assertNull(base.savedKeyUri)
        assertNull(base.savedKeyName)

        val withKey = base.withSavedKey(uri = uri, name = name)
        assertEquals(uri, withKey.savedKeyUri)
        assertEquals(name, withKey.savedKeyName)
        assertTrue(store.save(ProfileCatalog(profiles = listOf(withKey))))

        val reloaded = store.load() as ProfileStoreResult.Ok
        val loadedProfile = reloaded.catalog.profiles.single()
        assertEquals(1, reloaded.catalog.version)
        assertEquals(uri, loadedProfile.savedKeyUri)
        assertEquals(name, loadedProfile.savedKeyName)

        val cleared = loadedProfile.withSavedKey(uri = null, name = null)
        assertNull(cleared.savedKeyUri)
        assertNull(cleared.savedKeyName)
        assertTrue(store.save(ProfileCatalog(profiles = listOf(cleared))))

        val reloadedCleared = (store.load() as ProfileStoreResult.Ok).catalog.profiles.single()
        assertNull(reloadedCleared.savedKeyUri)
        assertNull(reloadedCleared.savedKeyName)

        // Legacy JSON lacking savedKeyUri/savedKeyName deserializes with null defaults.
        val legacyJson = """{"version":1,"profiles":[""" +
            """{"id":"${uuid(11)}","label":"Legacy","target":{"host":"legacy.example","port":22,"account":"ops"}}]}"""
        storage.primary = legacyJson.toByteArray(Charsets.UTF_8)
        val legacyLoaded = (store.load() as ProfileStoreResult.Ok).catalog.profiles.single()
        assertEquals("Legacy", legacyLoaded.label)
        assertNull(legacyLoaded.savedKeyUri)
        assertNull(legacyLoaded.savedKeyName)
    }

    @Test
    fun sshProfileRejectsInvalidSavedKeyUriAndName() {
        val target = SshTarget("host.example", 22, "ops")
        val invalidUris = listOf(
            "",
            "   ",
            "content://example/key\nnext",
            "content://example/key\u0000",
            "x".repeat(1025),
        )
        for (badUri in invalidUris) {
            try {
                SshProfile(uuid(20), "Host", target, validPinA, savedKeyUri = badUri)
                fail("Expected IllegalArgumentException for savedKeyUri=$badUri")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }

        val invalidNames = listOf(
            "",
            "   ",
            "key\tname",
            "key\u0007name",
            "n".repeat(129),
        )
        for (badName in invalidNames) {
            try {
                SshProfile(uuid(21), "Host", target, validPinA, savedKeyName = badName)
                fail("Expected IllegalArgumentException for savedKeyName=$badName")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
    }
}
