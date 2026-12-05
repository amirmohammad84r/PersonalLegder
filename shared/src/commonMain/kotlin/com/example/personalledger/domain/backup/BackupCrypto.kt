package com.example.personalledger.domain.backup

/**
 * Platform AES-256-CBC + HMAC-SHA256 (Encrypt-then-MAC) and PBKDF2-HMAC-SHA256.
 * No third-party crypto dependency: Android javax.crypto / iOS CommonCrypto.
 */
expect object BackupCrypto {
    fun secureRandomBytes(size: Int): ByteArray

    /** Derives [BackupFormat.DERIVED_KEY_LEN] bytes (enc key || mac key). */
    fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int = BackupFormat.DERIVED_KEY_LEN,
    ): ByteArray

    /**
     * Encrypt-then-MAC.
     * @return ciphertext || hmac-sha256 tag
     */
    fun encrypt(
        encKey: ByteArray,
        macKey: ByteArray,
        iv: ByteArray,
        plaintext: ByteArray,
    ): ByteArray

    /**
     * Verifies HMAC then decrypts. Throws [BackupException.AuthenticationFailed] on mismatch.
     */
    fun decrypt(
        encKey: ByteArray,
        macKey: ByteArray,
        iv: ByteArray,
        ciphertextAndTag: ByteArray,
    ): ByteArray
}

fun CharArray.clearPassword() {
    for (i in indices) {
        this[i] = '\u0000'
    }
}

fun ByteArray.clearSensitive() {
    for (i in indices) {
        this[i] = 0
    }
}

fun ByteArray.splitDerivedKeys(): Pair<ByteArray, ByteArray> {
    require(size >= BackupFormat.DERIVED_KEY_LEN)
    val enc = copyOfRange(0, BackupFormat.ENC_KEY_LEN)
    val mac = copyOfRange(BackupFormat.ENC_KEY_LEN, BackupFormat.DERIVED_KEY_LEN)
    return enc to mac
}
