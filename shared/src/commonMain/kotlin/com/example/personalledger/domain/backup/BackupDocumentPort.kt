package com.example.personalledger.domain.backup

/**
 * Platform document picker / SAF bridge for `.plbackup` export and import.
 */
expect object BackupDocumentPort {
    /**
     * Opens a create-document picker and writes [bytes] to the user-chosen location.
     * @throws BackupException.Cancelled if the user dismisses the picker
     * @throws BackupException.IoFailure on write failures
     */
    suspend fun exportBytes(suggestedFileName: String, bytes: ByteArray)

    /**
     * Opens an open-document picker filtered toward `.plbackup` and returns file bytes.
     * Validates size before fully loading when the platform allows.
     */
    suspend fun importBytes(): ByteArray
}
