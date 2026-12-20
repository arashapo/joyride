package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * User-enabled bridge for future, explicitly requested UI actions.
 * Events are intentionally not recorded or transmitted.
 */
class AssistantAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Do not inspect or retain screen contents in the background.
        // Command-specific interaction is handled only after explicit user intent.
    }

    override fun onInterrupt() = Unit
}
