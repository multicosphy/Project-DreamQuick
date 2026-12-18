package com.dreamquick.app.privacy

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dreamquick.core.ui.component.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.privacyPreferences by preferencesDataStore(name = "journal_privacy")
private val enabledKey = booleanPreferencesKey("lock_enabled")

class PrivacyLock internal constructor(
    private val activity: FragmentActivity,
    private val scope: CoroutineScope,
) {
    private val session = PrivacySession()
    private val store = activity.applicationContext.privacyPreferences
    private val keyguard = activity.getSystemService(KeyguardManager::class.java)
    private var prompt: BiometricPrompt? = null
    internal var startCredential: (Intent) -> Unit = {}
    private var credentialTicket: Long? = null
    private var saving = false
    private var loading = false

    var enabled by mutableStateOf(true)
        private set
    var isUnlocked by mutableStateOf(false)
        private set
    var lockEpoch by mutableIntStateOf(0)
        private set
    internal var readFailed by mutableStateOf(false)
        private set
    internal var ready by mutableStateOf(false)
        private set

    internal fun load() {
        if (loading || ready) return
        loading = true
        readFailed = false
        secureWindow(true)
        scope.launch {
            try {
                store.data.map { it[enabledKey] ?: false }.distinctUntilChanged().collect { value ->
                    if (!ready || (!saving && value != session.enabled)) {
                        session.loaded(value)
                        ready = true
                        publish()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A broken preferences file must never silently disable the lock.
                ready = false
                readFailed = true
                session.loaded(true)
                publish()
            } finally {
                loading = false
            }
        }
    }

    private fun publish() {
        enabled = session.enabled
        isUnlocked = session.isUnlocked
        secureWindow(enabled)
    }

    private fun secureWindow(secure: Boolean) {
        if (secure) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun open(afterUnlock: () -> Unit) {
        when {
            !ready -> {
                if (readFailed) load()
                message("正在读取隐私设置，请稍后重试。", "Reading privacy settings. Please try again.")
            }
            isUnlocked -> afterUnlock()
            else -> authenticate(afterUnlock)
        }
    }

    fun requestLockChange(value: Boolean) {
        if (!ready || saving || value == enabled) return
        // Even a previously unlocked journal requires a fresh challenge to change this preference.
        authenticate {
            saving = true
            scope.launch {
                try {
                    store.edit { it[enabledKey] = value }
                    session.persisted(value)
                    publish()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message("没能保存。隐私锁设置未变。", "Couldn’t save. The lock setting hasn’t changed.")
                } finally {
                    saving = false
                }
            }
        }
    }

    private fun authenticate(action: () -> Unit) {
        if (!keyguard.isDeviceSecure) {
            message("请先给手机设置锁屏密码。", "Set a screen lock on your phone first.")
            return
        }
        val ticket = session.challenge(action) ?: return
        val legacy = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
        val manager = BiometricManager.from(activity)
        if (legacy && manager.canAuthenticate(BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            launchCredential(ticket)
            return
        }
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(local("验证身份", "Verify your identity"))
        if (legacy) {
            builder.setAllowedAuthenticators(BIOMETRIC_STRONG)
                .setNegativeButtonText(local("用锁屏密码", "Use screen lock"))
        } else {
            builder.setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                success(ticket)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!session.isCurrent(ticket)) return
                if (legacy && errorCode in setOf(
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_LOCKOUT,
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT, BiometricPrompt.ERROR_HW_UNAVAILABLE,
                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                    )
                ) {
                    launchCredential(ticket)
                } else {
                    session.cancel()
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) Toast.makeText(activity, errString, Toast.LENGTH_SHORT).show()
                }
            }
        }
        try {
            prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            prompt?.authenticate(builder.build())
        } catch (_: RuntimeException) {
            unavailable()
        }
    }

    @Suppress("DEPRECATION")
    private fun launchCredential(ticket: Long) {
        if (!session.isCurrent(ticket)) return
        // DEVICE_CREDENTIAL alone and STRONG | DEVICE_CREDENTIAL are unsupported on API 26–29.
        val intent = keyguard.createConfirmDeviceCredentialIntent(local("验证身份", "Verify your identity"), null)
        if (intent == null) {
            unavailable()
            return
        }
        try {
            credentialTicket = ticket
            startCredential(intent)
        } catch (_: RuntimeException) {
            unavailable()
        }
    }

    internal fun credentialResult(ok: Boolean) {
        val ticket = credentialTicket ?: return
        credentialTicket = null
        if (!session.isCurrent(ticket)) return
        if (ok) success(ticket) else session.cancel()
    }

    private fun success(ticket: Long) {
        if (activity.isFinishing || activity.isDestroyed || keyguard.isDeviceLocked) {
            if (session.isCurrent(ticket)) session.cancel()
            return
        }
        val continuation = session.authorize(ticket) ?: return
        publish()
        continuation()
    }

    private fun unavailable() {
        session.cancel()
        credentialTicket = null
        message("手机暂时无法验证身份，请稍后重试。", "Verification is unavailable. Try again later.")
    }

    internal fun background(screenOff: Boolean = false) {
        lockEpoch++
        if (screenOff) credentialTicket = null
        val keepCredentialPrompt = credentialTicket != null
        val cancelPrompt = session.pending && !keepCredentialPrompt
        session.lock(keepCredentialPrompt)
        if (cancelPrompt) prompt?.cancelAuthentication()
        publish()
    }

    private fun local(zh: String, en: String): String =
        if (activity.resources.configuration.locales[0].language == "zh") zh else en

    private fun message(zh: String, en: String) =
        Toast.makeText(activity, local(zh, en), Toast.LENGTH_SHORT).show()
}

@Composable
fun rememberPrivacyLock(): PrivacyLock {
    val context = LocalContext.current
    val activity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<FragmentActivity>().first()
    }
    val scope = rememberCoroutineScope()
    val lock = remember(activity) { PrivacyLock(activity, scope) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        lock.credentialResult(it.resultCode == Activity.RESULT_OK)
    }
    DisposableEffect(activity, lock) {
        lock.startCredential = { launcher.launch(it) }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) lock.background()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) lock.background(screenOff = true)
            }
        }
        ContextCompat.registerReceiver(
            activity, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        activity.lifecycle.addObserver(observer)
        onDispose {
            lock.background(screenOff = true)
            activity.lifecycle.removeObserver(observer)
            activity.unregisterReceiver(receiver)
        }
    }
    LaunchedEffect(lock) { lock.load() }
    return lock
}

@Composable
fun PrivacyGate(
    privacy: PrivacyLock,
    isPrivate: Boolean?,
    onCancel: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (privacy.isUnlocked || isPrivate != true) {
        // Keep one composition slot while the graph installs. Do not show restored content
        // until the route is known. Private routes leave composition when locked, including dialogs.
        val waiting = isPrivate == null && !privacy.isUnlocked
        Box(Modifier.fillMaxSize()) {
            Box(if (waiting) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier) {
                content()
            }
            if (waiting) Surface(Modifier.fillMaxSize()) {}
        }
        return
    }
    BackHandler(onBack = onCancel)
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Text(tr("梦记已锁定", "Your journal is locked"), style = MaterialTheme.typography.headlineSmall)
            if (privacy.readFailed) {
                Text(tr("暂时读不到隐私设置。", "Couldn’t read your privacy settings."))
                Button(onClick = privacy::load) { Text(tr("再试一次", "Try again")) }
            } else if (privacy.ready) {
                Button(onClick = { privacy.open {} }) { Text(tr("解锁", "Unlock")) }
            }
            TextButton(onClick = onCancel) { Text(tr("去记梦", "Record a dream")) }
        }
    }
}
