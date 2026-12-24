package com.mythen.android.ssh

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.jcraft.jsch.Identity
import org.bouncycastle.crypto.signers.StandardDSAEncoding
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil
import org.bouncycastle.crypto.util.PublicKeyFactory
import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID

/** Use only for the unlocked profile. No private key bytes cross the Keystore boundary. */
internal object DeviceKeys {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALGORITHM = "ecdsa-sha2-nistp256"

    private fun alias(profileId: String): String {
        require(profileId.length == 36 && UUID.fromString(profileId).toString() == profileId)
        return "mythen.ssh.v1.$profileId"
    }

    private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    @Synchronized
    fun create(profileId: String): String {
        val name = alias(profileId)
        val keys = store()
        check(!keys.containsAlias(name))
        val spec = KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .apply {
                // Earlier Android versions can silently lose these keys after lock changes.
                if (Build.VERSION.SDK_INT >= 35) setUnlockedDeviceRequired(true)
            }
            .build()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
        generator.initialize(spec)
        generator.generateKeyPair()
        try {
            return checkNotNull(publicLine(profileId))
        } catch (failure: Exception) {
            keys.deleteEntry(name)
            throw failure
        }
    }

    @Synchronized
    fun publicLine(profileId: String): String? {
        val certificate = store().getCertificate(alias(profileId)) ?: return null
        val blob = publicBlob(certificate.publicKey as ECPublicKey)
        return "$ALGORITHM ${Base64.getEncoder().encodeToString(blob)}"
    }

    @Synchronized
    fun identity(profileId: String): Identity {
        val name = alias(profileId)
        val key = checkNotNull(store().getCertificate(name)).publicKey as ECPublicKey
        return SigningIdentity(name, key)
    }

    @Synchronized
    fun delete(profileId: String) {
        val name = alias(profileId)
        val keys = store()
        if (keys.containsAlias(name)) keys.deleteEntry(name)
        check(!keys.containsAlias(name))
    }

    private fun publicBlob(key: ECPublicKey): ByteArray {
        check(key.params.curve.field.fieldSize == 256)
        return OpenSSHPublicKeyUtil.encodePublicKey(PublicKeyFactory.createKey(key.encoded))
    }

    private class SigningIdentity(private val alias: String, private val key: ECPublicKey) : Identity {
        private val blob = publicBlob(key)
        @Volatile private var cleared = false

        override fun getName() = "Mythen device key"
        override fun getAlgName() = ALGORITHM
        override fun getPublicKeyBlob() = if (cleared) null else blob.copyOf()
        override fun isEncrypted() = false
        override fun setPassphrase(passphrase: ByteArray?) = passphrase == null
        override fun clear() { cleared = true }

        override fun getSignature(data: ByteArray) = getSignature(data, ALGORITHM)

        override fun getSignature(data: ByteArray, alg: String?): ByteArray? {
            if (cleared || alg != ALGORITHM) return null
            return synchronized(DeviceKeys) {
                // A deleted or replaced key must not authorize a stale connection attempt.
                val keys = store()
                val current = keys.getCertificate(alias)?.publicKey ?: return null
                if (cleared || !current.encoded.contentEquals(key.encoded)) return null
                val handle = keys.getKey(alias, null) as? PrivateKey ?: return null
                val signer = Signature.getInstance("SHA256withECDSA")
                signer.initSign(handle)
                signer.update(data)
                val result = sshSignature(key, signer.sign())
                if (cleared) null else result
            }
        }
    }

    // RFC 5656 section 3.1.2 wraps two positive SSH mpints inside a signature string.
    private fun sshSignature(key: ECPublicKey, der: ByteArray): ByteArray {
        val (r, s) = StandardDSAEncoding.INSTANCE.decode(key.params.order, der)
        return pair(ALGORITHM.toByteArray(Charsets.US_ASCII), pair(r.toByteArray(), s.toByteArray()))
    }

    private fun pair(first: ByteArray, second: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + first.size + second.size)
            .putInt(first.size).put(first)
            .putInt(second.size).put(second)
            .array()
}
