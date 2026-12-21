package inc.`fun`.joyride

/** Pure lifecycle policy so pending one-shot conversations are covered by JVM tests. */
object AssistantSessionPolicy {
    fun shouldFinishStandaloneSession(
        hasVisibleBubble: Boolean,
        continuousListening: Boolean,
        serviceDestroyed: Boolean,
        hasPendingInteraction: Boolean
    ): Boolean = !hasVisibleBubble && !continuousListening &&
        !serviceDestroyed && !hasPendingInteraction
}
