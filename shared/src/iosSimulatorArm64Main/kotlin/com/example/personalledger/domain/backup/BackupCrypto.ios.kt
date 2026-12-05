package com.example.personalledger.domain.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CommonCrypto.CCCrypt
import platform.CommonCrypto.CCHmac
import platform.CommonCrypto.CCKeyDerivationPBKDF
import platform.CommonCrypto.kCCAlgorithmAES
import platform.CommonCrypto.kCCBlockSizeAES128
import platform.CommonCrypto.kCCDecrypt
import platform.CommonCrypto.kCCEncrypt
import platform.CommonCrypto.kCCHmacAlgSHA256
import platform.CommonCrypto.kCCOptionPKCS7Padding
import platform.CommonCrypto.kCCPBKDF2
import platform.CommonCrypto.kCCPRFHmacAlgSHA256
import platform.CommonCrypto.kCCSuccess
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.size_tVar

@OptIn(ExperimentalForeignApi::class)
actual object BackupCrypto {
    actual fun secureRandomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        bytes.usePinned { pinned ->
            val status = SecRandomCopyBytes(
                kSecRandomDefault,
                size.convert(),
                pinned.addressOf(0),
            )
            if (status != errSecSuccess) {
                error("SecRandomCopyBytes failed: $status")
            }
        }
        return bytes
    }

    actual fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int,
    ): ByteArray {
        val passwordBytes = password.concatToString().encodeToByteArray()
        val out = ByteArray(keyLengthBytes)
        try {
            val status = passwordBytes.usePinned { pwdPinned ->
                salt.usePinned { saltPinned ->
                    out.usePinned { outPinned ->
                        CCKeyDerivationPBKDF(
                            algorithm = kCCPBKDF2,
                            password = pwdPinned.addressOf(0),
                            passwordLen = passwordBytes.size.convert(),
                            salt = saltPinned.addressOf(0),
                            saltLen = salt.size.convert(),
                            prf = kCCPRFHmacAlgSHA256,
                            rounds = iterations.toUInt(),
                            derivedKey = outPinned.addressOf(0),
                            derivedKeyLen = keyLengthBytes.convert(),
                        )
                    }
                }
            }
            if (status != kCCSuccess) {
                error("CCKeyDerivationPBKDF failed: $status")
            }
        } finally {
            passwordBytes.clearSensitive()
        }
        return out
    }

    actual fun encrypt(
        encKey: ByteArray,
        macKey: ByteArray,
        iv: ByteArray,
        plaintext: ByteArray,
    ): ByteArray {
        val ciphertext = aesCbc(kCCEncrypt, encKey, iv, plaintext)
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
        return aesCbc(kCCDecrypt, encKey, iv, ciphertext)
    }

    private fun aesCbc(
        operation: UInt,
        key: ByteArray,
        iv: ByteArray,
        data: ByteArray,
    ): ByteArray {
        require(key.size == BackupFormat.ENC_KEY_LEN)
        require(iv.size == BackupFormat.NONCE_LEN)
        val outCapacity = data.size + kCCBlockSizeAES128.toInt()
        val out = ByteArray(outCapacity)
        memScoped {
            val moved = alloc<size_tVar>()
            val status = key.usePinned { keyPinned ->
                iv.usePinned { ivPinned ->
                    data.usePinned { dataPinned ->
                        out.usePinned { outPinned ->
                            CCCrypt(
                                op = operation,
                                alg = kCCAlgorithmAES,
                                options = kCCOptionPKCS7Padding,
                                key = keyPinned.addressOf(0),
                                keyLength = key.size.convert(),
                                iv = ivPinned.addressOf(0),
                                dataIn = dataPinned.addressOf(0),
                                dataInLength = data.size.convert(),
                                dataOut = outPinned.addressOf(0),
                                dataOutAvailable = outCapacity.convert(),
                                dataOutMoved = moved.ptr,
                            )
                        }
                    }
                }
            }
            if (status != kCCSuccess) {
                error("CCCrypt failed: $status")
            }
            return out.copyOf(moved.value.toInt())
        }
    }

    private fun hmacSha256(macKey: ByteArray, iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val message = iv + ciphertext
        val out = ByteArray(BackupFormat.TAG_LEN)
        macKey.usePinned { keyPinned ->
            message.usePinned { msgPinned ->
                out.usePinned { outPinned ->
                    CCHmac(
                        algorithm = kCCHmacAlgSHA256,
                        key = keyPinned.addressOf(0),
                        keyLength = macKey.size.convert(),
                        data = msgPinned.addressOf(0),
                        dataLength = message.size.convert(),
                        macOut = outPinned.addressOf(0),
                    )
                }
            }
        }
        return out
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
