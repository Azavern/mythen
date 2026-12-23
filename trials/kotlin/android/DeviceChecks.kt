package local.mythen.trial.kotlinapp

import android.content.res.AssetManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID

private fun unwrap(value: Any?): Any? = when (value) {
    JSONObject.NULL, null -> null
    is JSONObject -> value.keys().asSequence().associateWith { unwrap(value.get(it)) }
    is JSONArray -> List(value.length()) { unwrap(value.get(it)) }
    else -> value
}

fun loadFixture(assets: AssetManager): RoutingFixture {
    val text = assets.open("switch_during_paste.json").bufferedReader().use { it.readText() }
    return RoutingFixture(unwrap(JSONObject(text)) as Map<*, *>)
}

/** Test one app-scoped key and a fixed synthetic message. No key import, enumeration or export. */
fun testSigning(): Boolean {
    val provider = "AndroidKeyStore"
    val store = KeyStore.getInstance(provider).apply { load(null) }
    val alias = "mythen-trial-" + UUID.randomUUID()
    check(!store.containsAlias(alias))
    val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
        .setDigests(KeyProperties.DIGEST_SHA256)
        .build()
    try {
        val pair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, provider)
            .apply { initialize(spec) }.generateKeyPair()
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update("offline trial".toByteArray())
        val signature = signer.sign()
        fun verifies(message: String): Boolean {
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(pair.public)
            verifier.update(message.toByteArray())
            return verifier.verify(signature)
        }
        check(verifies("offline trial") && !verifies("changed sample"))
    } finally {
        if (store.containsAlias(alias)) store.deleteEntry(alias)
    }
    return !store.containsAlias(alias)
}
