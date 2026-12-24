package app.opensms.feature.gateway

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/** Protects the secrets that the phone has to use again, unlike the keys of the API. */
internal interface SecretBox {
    fun close(secret: String): String

    /** @return `null` if it is not possible anymore. */
    fun open(box: String): String?
}

/** With a key that never leaves the Keystore of Android, so a copy of the database is not enough to read them. */
internal class KeystoreBox
    @Inject
    constructor() : SecretBox {
        override fun close(secret: String): String {
            val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.ENCRYPT_MODE, key() ?: createKey()) }
            return Base64.encodeToString(cipher.iv + cipher.doFinal(secret.encodeToByteArray()), Base64.NO_WRAP)
        }

        override fun open(box: String): String? =
            try {
                val bytes = Base64.decode(box, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(ALGORITHM)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
                cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
            } catch (e: GeneralSecurityException) {
                Log.w("OpenSMS", "A secret cannot be read: ${e.javaClass.simpleName}")
                null
            }

        private fun key(): SecretKey? =
            KeyStore.getInstance(STORE).apply { load(null) }.getKey(NAME, null) as SecretKey?

        private fun createKey(): SecretKey {
            val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            val options =
                KeyGenParameterSpec
                    .Builder(NAME, purposes)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build()
            return KeyGenerator
                .getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    STORE,
                ).apply { init(options) }
                .generateKey()
        }

        private companion object {
            const val STORE = "AndroidKeyStore"
            const val NAME = "webhook_secrets"
            const val ALGORITHM = "AES/GCM/NoPadding"
            const val KEY_BITS = 256
            const val TAG_BITS = 128

            /** The size that the Keystore chooses for this algorithm. */
            const val IV_BYTES = 12
        }
    }
