package com.dreamquick.app.privacy

/** Only the preference lives on disk. Neither a successful challenge nor its continuation is saved. */
internal class PrivacySession {
    var enabled = true
        private set
    var ready = false
        private set
    private var authorized = false
    private var challenge: (() -> Unit)? = null
    private var serial = 0L

    val isUnlocked get() = ready && (!enabled || authorized)
    val pending get() = challenge != null

    fun loaded(enabled: Boolean) {
        this.enabled = enabled
        ready = true
        authorized = false
        cancel()
    }

    fun challenge(action: () -> Unit): Long? {
        if (!ready || pending) return null
        challenge = action
        return ++serial
    }

    fun isCurrent(ticket: Long) = pending && serial == ticket

    fun authorize(ticket: Long): (() -> Unit)? {
        if (!isCurrent(ticket)) return null
        val action = challenge
        challenge = null
        authorized = true
        return action
    }

    fun persisted(enabled: Boolean) {
        this.enabled = enabled
    }

    fun cancel() {
        challenge = null
    }

    fun lock(keepCredentialPrompt: Boolean = false) {
        authorized = false
        if (!keepCredentialPrompt) cancel()
    }
}
