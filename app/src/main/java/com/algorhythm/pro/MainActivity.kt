package com.algorhythm.pro

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.algorhythm.pro.biometric.BiometricAuthManager
import com.algorhythm.pro.data.ConfigVault
import com.algorhythm.pro.ui.AlgoApp
import com.algorhythm.pro.ui.AlgoViewModel
import com.algorhythm.pro.ui.theme.AlgoRhythmTheme
import java.util.concurrent.Executor

class MainActivity : FragmentActivity() {

    private val viewModel: AlgoViewModel by viewModels()

    private var locked by mutableStateOf(false)
    private var autoStartListening by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        autoStartListening = intent?.getBooleanExtra(EXTRA_START_LISTENING, false) == true
        locked = ConfigVault.isVaultLockEnabled() && canUnlockWithBiometrics()
        setContent {
            AlgoRhythmTheme {
                if (locked) {
                    LockScreen(onUnlock = { showUnlockPrompt() })
                } else {
                    AlgoApp(viewModel = viewModel, autoStart = autoStartListening)
                }
            }
        }
        if (locked) {
            showUnlockPrompt()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_LISTENING, false)) {
            autoStartListening = true
            if (!locked) {
                viewModel.startListening()
            }
        }
    }

    private fun canUnlockWithBiometrics(): Boolean =
        BiometricAuthManager.canAuthenticate(this)

    private fun showUnlockPrompt() {
        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    locked = true
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.unlock_title))
            .setSubtitle(getString(R.string.unlock_subtitle))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val EXTRA_START_LISTENING = "com.algorhythm.pro.extra.START_LISTENING"
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = stringResource(R.string.unlock_title), style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onUnlock) {
            Text(text = stringResource(R.string.unlock_action))
        }
    }
}
