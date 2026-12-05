package com.example.personalledger.domain.backup

object BackupEnvelopeCodec {
    fun encode(envelope: BackupEnvelope): ByteArray {
        require(envelope.salt.size in 1..65_535)
        require(envelope.nonce.size in 1..65_535)
        require(envelope.ciphertextAndTag.size <= BackupFormat.MAX_FILE_BYTES)
        val size = BackupFormat.HEADER_FIXED_LEN +
            envelope.salt.size +
            envelope.nonce.size +
            4 +
            envelope.ciphertextAndTag.size
        val out = ByteArray(size)
        var o = 0
        BackupFormat.MAGIC.copyInto(out, o); o += 8
        o = writeU16(out, o, envelope.formatVersion)
        out[o++] = envelope.kdfId.toByte()
        out[o++] = envelope.cipherId.toByte()
        o = writeU16(out, o, envelope.flags)
        o = writeU32(out, o, envelope.kdfIterations)
        o = writeU16(out, o, envelope.salt.size)
        o = writeU16(out, o, envelope.nonce.size)
        envelope.salt.copyInto(out, o); o += envelope.salt.size
        envelope.nonce.copyInto(out, o); o += envelope.nonce.size
        o = writeU32(out, o, envelope.ciphertextAndTag.size)
        envelope.ciphertextAndTag.copyInto(out, o)
        return out
    }

    fun decode(bytes: ByteArray): BackupEnvelope {
        if (bytes.size > BackupFormat.MAX_FILE_BYTES) {
            throw BackupException.FileTooLarge(
                "حجم فایل پشتیبان بیش از حد مجاز است",
            )
        }
        if (bytes.size < BackupFormat.HEADER_FIXED_LEN + 4) {
            throw BackupException.InvalidFile("فایل پشتیبان نامعتبر است")
        }
        if (!bytes.copyOfRange(0, 8).contentEquals(BackupFormat.MAGIC)) {
            throw BackupException.InvalidFile("این فایل قالب پشتیبان خرج‌یار نیست")
        }
        var o = 8
        val formatVersion = readU16(bytes, o).also { o += 2 }
        if (formatVersion < 1) {
            throw BackupException.InvalidFile("نسخهٔ قالب پشتیبان نامعتبر است")
        }
        if (formatVersion > BackupFormat.FORMAT_VERSION) {
            throw BackupException.UnsupportedVersion(
                "این پشتیبان با نسخهٔ جدیدتری ساخته شده و در این اپ باز نمی‌شود",
            )
        }
        val kdfId = bytes[o++].toInt() and 0xFF
        val cipherId = bytes[o++].toInt() and 0xFF
        val flags = readU16(bytes, o).also { o += 2 }
        val iterations = readU32(bytes, o).also { o += 4 }
        val saltLen = readU16(bytes, o).also { o += 2 }
        val nonceLen = readU16(bytes, o).also { o += 2 }
        if (saltLen <= 0 || nonceLen <= 0) {
            throw BackupException.InvalidFile("فایل پشتیبان خراب است")
        }
        if (o + saltLen + nonceLen + 4 > bytes.size) {
            throw BackupException.InvalidFile("فایل پشتیبان ناقص است")
        }
        val salt = bytes.copyOfRange(o, o + saltLen); o += saltLen
        val nonce = bytes.copyOfRange(o, o + nonceLen); o += nonceLen
        val cipherLen = readU32(bytes, o).also { o += 4 }
        if (cipherLen < BackupFormat.TAG_LEN) {
            throw BackupException.InvalidFile("فایل پشتیبان خراب است")
        }
        if (o + cipherLen != bytes.size) {
            throw BackupException.InvalidFile("اندازهٔ فایل پشتیبان با محتوا هم‌خوان نیست")
        }
        if (kdfId != BackupFormat.KDF_PBKDF2_HMAC_SHA256 ||
            cipherId != BackupFormat.CIPHER_AES_256_CBC_HMAC_SHA256
        ) {
            throw BackupException.UnsupportedVersion(
                "الگوریتم رمزنگاری این پشتیبان پشتیبانی نمی‌شود",
            )
        }
        if (iterations < 10_000 || iterations > 5_000_000) {
            throw BackupException.InvalidFile("پارامترهای رمزنگاری نامعتبر است")
        }
        val ciphertextAndTag = bytes.copyOfRange(o, o + cipherLen)
        return BackupEnvelope(
            formatVersion = formatVersion,
            kdfId = kdfId,
            cipherId = cipherId,
            flags = flags,
            kdfIterations = iterations,
            salt = salt,
            nonce = nonce,
            ciphertextAndTag = ciphertextAndTag,
        )
    }

    private fun writeU16(out: ByteArray, offset: Int, value: Int): Int {
        out[offset] = ((value ushr 8) and 0xFF).toByte()
        out[offset + 1] = (value and 0xFF).toByte()
        return offset + 2
    }

    private fun writeU32(out: ByteArray, offset: Int, value: Int): Int {
        out[offset] = ((value ushr 24) and 0xFF).toByte()
        out[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        out[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        out[offset + 3] = (value and 0xFF).toByte()
        return offset + 4
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun readU32(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
