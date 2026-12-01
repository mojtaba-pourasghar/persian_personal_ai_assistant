package ir.alita.engines.models

import android.util.Base64
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Verifies `manifest.json.sig` (ECDSA P-256 / SHA-256, base64 DER) against the public key
 * compiled into the app. A valid signature + per-file SHA-256 means a compromised or spoofed
 * server cannot push arbitrary model files to the device.
 */
class ManifestVerifier(private val publicKeyBase64: String) {
    val isConfigured: Boolean get() = publicKeyBase64.isNotBlank()

    fun verify(manifest: ByteArray, signatureBase64: String): Boolean = runCatching {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(publicKeyBase64, Base64.DEFAULT)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(manifest)
            verify(Base64.decode(signatureBase64.trim(), Base64.DEFAULT))
        }
    }.getOrDefault(false)

    companion object {
        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
