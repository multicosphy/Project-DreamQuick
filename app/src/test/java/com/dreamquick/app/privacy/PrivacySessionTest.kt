package com.dreamquick.app.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacySessionTest {
    @Test fun latePreferenceWriteCannotReopenBackgroundSession() {
        val session = PrivacySession().apply { loaded(false) }
        val enable = session.challenge { session.persisted(true) }!!
        val save = session.authorize(enable)!!
        session.lock()
        save()
        assertTrue(session.enabled)
        assertFalse(session.isUnlocked)
    }

    @Test fun privateUntilPreferenceReadSucceeds() {
        val session = PrivacySession()
        assertFalse(session.isUnlocked)
        assertNull(session.challenge { error("not ready") })
        session.loaded(false)
        session.lock()
        assertTrue(session.isUnlocked)
    }

    @Test fun cancellationAndBackgroundInvalidateOldSuccess() {
        val session = PrivacySession().apply { loaded(true) }
        val first = session.challenge { error("cancelled") }!!
        session.cancel()
        val second = session.challenge { error("stopped") }!!
        assertNull(session.authorize(first))
        session.lock()
        assertNull(session.authorize(second))
        assertFalse(session.isUnlocked)
    }

    @Test fun onlyOneChallengeCanGrantAccessOnce() {
        val session = PrivacySession().apply { loaded(true) }
        var entered = false
        val ticket = session.challenge { entered = true }!!
        assertNull(session.challenge { error("duplicate tap") })
        session.authorize(ticket)?.invoke()
        assertTrue(entered)
        assertNull(session.authorize(ticket))
        session.lock()
        assertFalse(session.isUnlocked)
    }

    @Test fun credentialScreenStopsActivityButKeepsChallengeUntilScreenOff() {
        val session = PrivacySession().apply { loaded(true) }
        val ticket = session.challenge {}!!
        session.lock(keepCredentialPrompt = true)
        assertFalse(session.isUnlocked)
        session.authorize(ticket)?.invoke()
        assertTrue(session.isUnlocked)
        val disable = session.challenge { session.persisted(false) }!!
        session.lock(keepCredentialPrompt = true)
        session.lock()
        assertNull(session.authorize(disable))
        assertTrue(session.enabled)
        assertFalse(session.isUnlocked)
    }
}
