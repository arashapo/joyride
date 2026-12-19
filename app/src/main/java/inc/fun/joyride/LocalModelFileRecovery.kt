package inc.`fun`.joyride

import java.io.File

/**
 * Recovers interrupted imports while retaining the previous model until the
 * currently installed file has actually initialized successfully.
 */
object LocalModelFileRecovery {
    internal fun installFailureRecoveryMessage(
        hadPreviousModel: Boolean,
        recoverySucceeded: Boolean
    ): String = when {
        hadPreviousModel && recoverySucceeded -> "مدل قبلی بازیابی شد."
        !hadPreviousModel && recoverySucceeded ->
            "مدل قبلی‌ای وجود نداشت؛ فایل مدل ناموفق کنار گذاشته شد."
        else ->
            "بازیابی خودکار کامل نشد؛ فایل پشتیبان و فایل‌های باقی‌مانده حذف نشده‌اند."
    }

    fun recover(
        modelFile: File,
        temporaryFile: File,
        backupFile: File,
        failedFile: File? = null
    ): Boolean {
        val installedModelIsUsable = modelFile.isFile && modelFile.length() > 0L
        if (!installedModelIsUsable && backupFile.isFile && backupFile.length() > 0L) {
            if (modelFile.exists() && !modelFile.delete()) return false
            if (!backupFile.renameTo(modelFile)) return false
        }
        if (modelFile.isFile && modelFile.length() > 0L) {
            // Do not discard .bak yet: a non-empty model can still be corrupt.
            if (temporaryFile.exists() && !temporaryFile.delete()) return false
            if (failedFile?.exists() == true && !failedFile.delete()) return false
            return true
        }
        if (temporaryFile.exists() && !temporaryFile.delete()) return false
        if (failedFile?.exists() == true && modelFile.isFile && modelFile.length() > 0L &&
            !failedFile.delete()
        ) return false
        return true
    }

    /** Restore the previous model only after the installed candidate fails to initialize. */
    fun restoreBackupAfterLoadFailure(
        modelFile: File,
        backupFile: File,
        failedModelFile: File
    ): Boolean {
        if (!backupFile.isFile || backupFile.length() == 0L) return false
        if (failedModelFile.exists() && !failedModelFile.delete()) return false
        val movedCurrent = !modelFile.exists() || modelFile.renameTo(failedModelFile)
        if (!movedCurrent) return false
        if (!backupFile.renameTo(modelFile)) {
            if (failedModelFile.exists()) failedModelFile.renameTo(modelFile)
            return false
        }
        if (failedModelFile.exists()) failedModelFile.delete()
        return true
    }

    fun discardBackupAfterSuccessfulLoad(backupFile: File) {
        if (backupFile.exists()) backupFile.delete()
    }
}
