package com.example.personalledger.domain.backup

/**
 * Binary envelope for `.plbackup` files.
 *
 * Layout (big-endian unless noted):
 * - magic: 8 bytes `PLBACKUP`
 * - formatVersion: u16
 * - kdfId: u8
 * - cipherId: u8
 * - flags: u16 (reserved; 0)
 * - kdfIterations: u32
 * - saltLen: u16
 * - nonceLen: u16
 * - salt: saltLen bytes
 * - nonce/IV: nonceLen bytes
 * - ciphertextLen: u32 (ciphertext || HMAC-SHA256 tag)
 * - ciphertextAndTag: ciphertextLen bytes
 *
 * Cipher v1 = AES-256-CBC + HMAC-SHA256 (Encrypt-then-MAC), chosen because
 * AES-GCM is not exposed in public CommonCrypto headers usable from KMP iOS.
 * Android uses the same construction via javax.crypto for cross-platform files.
 *
 * No sensitive ledger metadata appears outside the ciphertext.
 */
object BackupFormat {
    val MAGIC: ByteArray = byteArrayOf(
        'P'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte(), 'A'.code.toByte(),
        'C'.code.toByte(), 'K'.code.toByte(), 'U'.code.toByte(), 'P'.code.toByte(),
    )

    const val FILE_EXTENSION = "plbackup"
    const val SUGGESTED_MIME = "application/octet-stream"
    const val FORMAT_VERSION: Int = 1
    const val KDF_PBKDF2_HMAC_SHA256: Int = 1
    /** AES-256-CBC with Encrypt-then-MAC HMAC-SHA256. */
    const val CIPHER_AES_256_CBC_HMAC_SHA256: Int = 1
    const val FLAGS_NONE: Int = 0

    const val SALT_LEN = 16
    const val NONCE_LEN = 16 // AES block IV
    const val TAG_LEN = 32 // HMAC-SHA256
    const val ENC_KEY_LEN = 32
    const val MAC_KEY_LEN = 32
    const val DERIVED_KEY_LEN = ENC_KEY_LEN + MAC_KEY_LEN
    const val DEFAULT_PBKDF2_ITERATIONS = 210_000
    const val MIN_PASSWORD_LENGTH = 8

    const val MAX_FILE_BYTES = 32 * 1024 * 1024
    const val MAX_PLAINTEXT_BYTES = 28 * 1024 * 1024

    const val HEADER_FIXED_LEN = 8 + 2 + 1 + 1 + 2 + 4 + 2 + 2
}

data class BackupEnvelope(
    val formatVersion: Int,
    val kdfId: Int,
    val cipherId: Int,
    val flags: Int,
    val kdfIterations: Int,
    val salt: ByteArray,
    val nonce: ByteArray,
    /** Ciphertext with authentication tag appended. */
    val ciphertextAndTag: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BackupEnvelope) return false
        return formatVersion == other.formatVersion &&
            kdfId == other.kdfId &&
            cipherId == other.cipherId &&
            flags == other.flags &&
            kdfIterations == other.kdfIterations &&
            salt.contentEquals(other.salt) &&
            nonce.contentEquals(other.nonce) &&
            ciphertextAndTag.contentEquals(other.ciphertextAndTag)
    }

    override fun hashCode(): Int {
        var result = formatVersion
        result = 31 * result + kdfId
        result = 31 * result + cipherId
        result = 31 * result + flags
        result = 31 * result + kdfIterations
        result = 31 * result + salt.contentHashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + ciphertextAndTag.contentHashCode()
        return result
    }
}
