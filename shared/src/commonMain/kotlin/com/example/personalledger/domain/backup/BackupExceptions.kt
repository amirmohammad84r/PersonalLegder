package com.example.personalledger.domain.backup

sealed class BackupException(message: String) : Exception(message) {
    class WeakPassword(message: String) : BackupException(message)
    class PasswordMismatch(message: String) : BackupException(message)
    class AuthenticationFailed(message: String) : BackupException(message)
    class InvalidFile(message: String) : BackupException(message)
    class UnsupportedVersion(message: String) : BackupException(message)
    class FileTooLarge(message: String) : BackupException(message)
    class Cancelled(message: String = "لغو شد") : BackupException(message)
    class IoFailure(message: String) : BackupException(message)
    class ValidationFailed(message: String) : BackupException(message)
    class RestoreFailed(message: String) : BackupException(message)
}
