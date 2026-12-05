package com.example.personalledger.domain.backup

import kotlinx.serialization.json.Json

/**
 * Shared encrypt/decrypt pipeline for `.plbackup` envelopes.
 */
class BackupCipher(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    },
) {
    fun encryptPayload(payload: BackupPayloadDto, password: CharArray): ByteArray {
        validatePassword(password)
        val plaintext = json.encodeToString(BackupPayloadDto.serializer(), payload)
            .encodeToByteArray()
        if (plaintext.size > BackupFormat.MAX_PLAINTEXT_BYTES) {
            throw BackupException.FileTooLarge("دادهٔ پشتیبان برای خروجی خیلی بزرگ است")
        }
        val salt = BackupCrypto.secureRandomBytes(BackupFormat.SALT_LEN)
        val iv = BackupCrypto.secureRandomBytes(BackupFormat.NONCE_LEN)
        var derived: ByteArray? = null
        var encKey: ByteArray? = null
        var macKey: ByteArray? = null
        try {
            derived = BackupCrypto.deriveKey(
                password = password,
                salt = salt,
                iterations = BackupFormat.DEFAULT_PBKDF2_ITERATIONS,
            )
            val keys = derived.splitDerivedKeys()
            encKey = keys.first
            macKey = keys.second
            val ciphertextAndTag = BackupCrypto.encrypt(encKey, macKey, iv, plaintext)
            val envelope = BackupEnvelope(
                formatVersion = BackupFormat.FORMAT_VERSION,
                kdfId = BackupFormat.KDF_PBKDF2_HMAC_SHA256,
                cipherId = BackupFormat.CIPHER_AES_256_CBC_HMAC_SHA256,
                flags = BackupFormat.FLAGS_NONE,
                kdfIterations = BackupFormat.DEFAULT_PBKDF2_ITERATIONS,
                salt = salt,
                nonce = iv,
                ciphertextAndTag = ciphertextAndTag,
            )
            return BackupEnvelopeCodec.encode(envelope)
        } finally {
            derived?.clearSensitive()
            encKey?.clearSensitive()
            macKey?.clearSensitive()
            plaintext.clearSensitive()
        }
    }

    fun decryptPayload(fileBytes: ByteArray, password: CharArray): BackupPayloadDto {
        validatePassword(password)
        val envelope = BackupEnvelopeCodec.decode(fileBytes)
        var derived: ByteArray? = null
        var encKey: ByteArray? = null
        var macKey: ByteArray? = null
        var plaintext: ByteArray? = null
        try {
            derived = BackupCrypto.deriveKey(
                password = password,
                salt = envelope.salt,
                iterations = envelope.kdfIterations,
            )
            val keys = derived.splitDerivedKeys()
            encKey = keys.first
            macKey = keys.second
            plaintext = try {
                BackupCrypto.decrypt(encKey, macKey, envelope.nonce, envelope.ciphertextAndTag)
            } catch (e: BackupException) {
                throw e
            } catch (_: Exception) {
                throw BackupException.AuthenticationFailed(
                    "رمز عبور اشتباه است یا فایل پشتیبان خراب شده",
                )
            }
            if (plaintext.size > BackupFormat.MAX_PLAINTEXT_BYTES) {
                throw BackupException.FileTooLarge("محتوای رمزگشایی‌شده بیش از حد بزرگ است")
            }
            val text = plaintext.decodeToString()
            val payload = try {
                json.decodeFromString(BackupPayloadDto.serializer(), text)
            } catch (_: Exception) {
                throw BackupException.InvalidFile("محتوای پشتیبان پس از رمزگشایی نامعتبر است")
            }
            return BackupPayloadValidator.validateAndMigrate(payload)
        } finally {
            derived?.clearSensitive()
            encKey?.clearSensitive()
            macKey?.clearSensitive()
            plaintext?.clearSensitive()
        }
    }

    fun validatePassword(password: CharArray) {
        if (password.size < BackupFormat.MIN_PASSWORD_LENGTH) {
            throw BackupException.WeakPassword(
                "رمز عبور باید حداقل ${BackupFormat.MIN_PASSWORD_LENGTH} نویسه باشد",
            )
        }
    }

    fun requireMatchingPasswords(password: CharArray, confirm: CharArray) {
        validatePassword(password)
        if (!password.contentEquals(confirm)) {
            throw BackupException.PasswordMismatch("رمز عبور و تکرار آن یکسان نیست")
        }
    }
}
