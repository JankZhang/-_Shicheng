package com.example.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.data.local.IconAliasOption

object IconAliasManager {
    private const val ALIAS_BLUE = "com.example.MainActivityAliasBlue"
    private const val ALIAS_TEAL = "com.example.MainActivityAliasTeal"
    private const val ALIAS_AMBER = "com.example.MainActivityAliasAmber"

    fun applyAlias(context: Context, selected: IconAliasOption) {
        val pm = context.packageManager
        val mapping = mapOf(
            IconAliasOption.BLUE to ALIAS_BLUE,
            IconAliasOption.TEAL to ALIAS_TEAL,
            IconAliasOption.AMBER to ALIAS_AMBER
        )
        mapping.forEach { (opt, clsName) ->
            val comp = ComponentName(context.packageName, clsName)
            val targetState = if (opt == selected) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                if (pm.getComponentEnabledSetting(comp) != targetState) {
                    pm.setComponentEnabledSetting(comp, targetState, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}

sealed class BiometricAvailability {
    data object Available : BiometricAvailability()
    data class Unavailable(val reason: String) : BiometricAvailability()
}

object AppLockManager {
    private fun allowedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

    fun checkAvailability(context: Context): BiometricAvailability {
        val bm = BiometricManager.from(context)
        return when (bm.canAuthenticate(allowedAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.Available
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                BiometricAvailability.Unavailable("设备未录入生物识别或未设置锁屏密码，请先在系统设置中完成，再启用应用锁")
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                BiometricAvailability.Unavailable("此设备无可用的生物识别或锁屏凭据，无法启用应用锁")
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                BiometricAvailability.Unavailable("生物识别硬件暂不可用，无法启用应用锁")
            else ->
                BiometricAvailability.Unavailable("当前设备暂不支持应用锁验证")
        }
    }

    fun promptUnlock(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onErrorOrCancel: (String?) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onErrorOrCancel(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    // System dialog stays open for retry
                }
            }
        )
        runCatching {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("解锁「拾程」")
                .setSubtitle("请验证身份以继续")
                .setAllowedAuthenticators(allowedAuthenticators())
                .build()
            prompt.authenticate(info)
        }.onFailure { onErrorOrCancel(it.message) }
    }
}

object OriginOsHelper {
    fun isVivoOrIqoo(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        return m.contains("vivo") || b.contains("vivo") || b.contains("iqoo")
    }

    fun openBackgroundSettings(context: Context): Result<Unit> {
        val candidates = listOf(
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
            Intent().setComponent(ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity")),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
            if (ok) return Result.success(Unit)
        }
        return Result.failure(IllegalStateException("无法自动打开：请手动进入「设置 → 应用与权限 → 应用管理 → 拾程」，允许后台运行/自启动。"))
    }

    fun openAppDetails(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openNotificationSettings(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAccessibilitySettings(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openUsageAccessSettings(context: Context): Result<Unit> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pkgIntent = Intent(
                Settings.ACTION_USAGE_ACCESS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val openedDirect = runCatching { context.startActivity(pkgIntent); true }.getOrDefault(false)
            if (openedDirect) return Result.success(Unit)
        }
        return runCatching {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openOverlaySettings(context: Context): Result<Unit> {
        val direct = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { context.startActivity(direct); true }.getOrDefault(false)
        if (ok) return Result.success(Unit)
        return runCatching {
            val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    }

    fun openExactAlarmSettings(context: Context): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
