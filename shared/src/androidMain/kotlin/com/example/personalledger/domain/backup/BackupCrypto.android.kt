package com.example.personalledger.domain.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

actual object BackupCrypto {
    private val random = SecureRandom()

    actual fun secureRandomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        random.nextBytes(bytes)
        return bytes
    }

    actual fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int,
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, keyLengthBytes * 8)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    actual fun encrypt(
        encKey: ByteArray,
        macKey: ByteArray,
        iv: ByteArray,
        plaintext: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(iv))
        val ciphertext = cipher.doFinal(plaintext)
        val tag = hmacSha256(macKey, iv, ciphertext)
        return ciphertext + tag
    }

    actual fun decrypt(
        encKey: ByteArray,
        macKey: ByteArray,
        iv: ByteArray,
        ciphertextAndTag: ByteArray,
    ): ByteArray {
        if (ciphertextAndTag.size <= BackupFormat.TAG_LEN) {
            throw BackupException.InvalidFile("فایل پشتیبان خراب است")
        }
        val split = ciphertextAndTag.size - BackupFormat.TAG_LEN
        val ciphertext = ciphertextAndTag.copyOfRange(0, split)
        val tag = ciphertextAndTag.copyOfRange(split, ciphertextAndTag.size)
        val expected = hmacSha256(macKey, iv, ciphertext)
        if (!constantTimeEquals(tag, expected)) {
            throw BackupException.AuthenticationFailed(
                "رمز عبور اشتباه است یا فایل پشتیبان خراب شده",
            )
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(ciphertext)
    }

    private fun hmacSha256(macKey: ByteArray, iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(macKey, "HmacSHA256"))
        mac.update(iv)
        mac.update(ciphertext)
        return mac.doFinal()
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].toInt() xor b[i].toInt())
        }
        return diff == 0
    }
}
