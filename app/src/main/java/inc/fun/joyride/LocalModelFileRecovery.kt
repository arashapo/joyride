package inc.`fun`.joyride

import java.io.File

/**
 * Recovers an interrupted model import without discarding the last known-good model.
 * If installation stopped after moving the old model to .bak, restore it first.
 */
object LocalModelFileRecovery {
    fun recover(modelFile: File, temporaryFile: File, backupFile: File): Boolean {
        val installedModelIsUsable = modelFile.isFile && modelFile.length() > 0L
        if (!installedModelIsUsable && backupFile.exists()) {
            if (modelFile.exists() && !modelFile.delete()) return false
            if (!backupFile.renameTo(modelFile)) return false
        }
        if (modelFile.isFile && modelFile.length() > 0L) {
            if (backupFile.exists()) backupFile.delete()
            if (temporaryFile.exists()) temporaryFile.delete()
            return true
        }
        // No installed or backed-up model exists; an orphaned partial import is unsafe.
        if (temporaryFile.exists()) temporaryFile.delete()
        return true
    }
}
