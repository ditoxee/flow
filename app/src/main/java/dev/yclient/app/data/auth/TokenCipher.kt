package dev.yclient.app.data.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Шифрует токен ключом AES-GCM из Android Keystore. Ключ не покидает Keystore,
 * поэтому даже скопированный файл DataStore без устройства бесполезен.
 */
class TokenCipher(private val keyAlias: String = KEY_ALIAS) {
    /** Шифрует [plain]; результат: base64(iv + шифротекст). */
    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + sealed)
    }

    /**
     * Расшифровывает строку из [encrypt].
     *
     * @throws java.security.GeneralSecurityException если ключ потерян или данные повреждены.
     */
    fun decrypt(encoded: String): String {
        val bytes = Base64.getDecoder().decode(encoded)
        require(bytes.size > IV_LENGTH_BYTES) { "Encrypted token is too short: ${bytes.size} bytes" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(TAG_LENGTH_BITS, bytes, 0, IV_LENGTH_BYTES)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), spec)
        val plain = cipher.doFinal(bytes, IV_LENGTH_BYTES, bytes.size - IV_LENGTH_BYTES)
        return String(plain, Charsets.UTF_8)
    }

    /** Удаляет ключ: после выхода старый шифротекст расшифровать нельзя. */
    fun deleteKey() {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec =
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "yclient.token.key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** Длина IV, которую Keystore генерирует для GCM. */
        const val IV_LENGTH_BYTES = 12

        /** Длина тега аутентификации GCM. */
        const val TAG_LENGTH_BITS = 128

        const val KEY_SIZE_BITS = 256
    }
}
