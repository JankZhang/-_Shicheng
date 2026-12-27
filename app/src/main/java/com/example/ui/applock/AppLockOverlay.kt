package com.example.ui.applock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.system.AppLockManager
import com.example.system.BiometricAvailability

/**
 * Full-screen App Lock overlay (F-23):
 * - Automatically triggers Biometric/Device Credential verification
 * - Graceful recovery if user later disabled system lock screen credentials (no permanent lockout)
 */
@Composable
fun AppLockOverlay(
    onUnlocked: () -> Unit,
    onDisableLockWhenUnavailable: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    var availability by remember { mutableStateOf(AppLockManager.checkAvailability(context)) }
    var lastError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                availability = AppLockManager.checkAvailability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun triggerAuth() {
        if (activity == null) return
        lastError = null
        AppLockManager.promptUnlock(
            activity = activity,
            onSuccess = onUnlocked,
            onErrorOrCancel = { err -> lastError = err }
        )
    }

    LaunchedEffect(availability) {
        if (availability is BiometricAvailability.Available) {
            triggerAuth()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "应用已锁定",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text("拾程已锁定", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))

            when (val currentAvailability = availability) {
                is BiometricAvailability.Available -> {
                    Text(
                        lastError ?: "请使用指纹或系统锁屏密码解锁",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { triggerAuth() },
                        modifier = Modifier
                            .widthIn(min = 180.dp)
                            .height(50.dp)
                            .testTag("app_lock_unlock_button")
                    ) {
                        Text("解锁")
                    }
                }
                is BiometricAvailability.Unavailable -> {
                    Text(
                        "检测到系统已移除生物识别与锁屏密码，无法继续验证。\n${currentAvailability.reason}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onDisableLockWhenUnavailable,
                        modifier = Modifier.testTag("app_lock_disable_fallback_button")
                    ) {
                        Text("关闭应用锁并进入")
                    }
                }
            }
        }
    }
}
