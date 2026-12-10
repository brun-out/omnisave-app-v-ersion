package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.PinVerifyOutcome
import com.example.data.local.ArchiveEntryEntity
import com.example.data.model.AppLockAuthType
import com.example.data.model.MonographSelfDestructMode
import com.example.service.GoogleSignInButton
import com.example.service.MonographCryptoHelper
import com.example.service.SecurityLockHelper
import com.example.service.signOutFromGoogle
import com.example.ui.RemoteMonographPreviewState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOmniSaveBoardPalette
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Allows system picker/export launchers to temporarily suppress immediate exit-locking
 * during an intentional SAF / Photo Picker round-trip.
 */
val LocalPickerLockSuppressor = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun PinDotsRow(
    enteredLength: Int,
    pinLength: Int,
    errorPulse: Int
) {
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorPulse) {
        if (errorPulse > 0) {
            listOf(-14f, 14f, -10f, 10f, -6f, 6f, 0f).forEach { target ->
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 36))
            }
        }
    }

    Row(
        modifier = Modifier
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until pinLength) {
            val filled = i < enteredLength
            val scale by animateFloatAsState(
                targetValue = if (filled) 1.15f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "pinDotScale_$i"
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(
                        if (filled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                    .border(
                        width = if (filled) 0.dp else 1.5.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
fun NumericPinPad(
    enabled: Boolean,
    compact: Boolean = false,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    val buttonSize = if (compact) 54.dp else 66.dp
    val rowSpacing = if (compact) 10.dp else 14.dp
    val colSpacing = if (compact) 14.dp else 20.dp

    val rows = remember {
        listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9')
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        rows.forEach { digits ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(colSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                digits.forEach { digit ->
                    Surface(
                        onClick = { if (enabled) onDigit(digit) },
                        enabled = enabled,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.72f else 0.35f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(buttonSize)
                            .minimumInteractiveComponentSize()
                            .border(1.dp, palette.hairlineBorderColor, CircleShape)
                            .testTag("pin_key_$digit")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = digit.toString(),
                                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(colSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { if (enabled) onClear() },
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(buttonSize)
                    .minimumInteractiveComponentSize()
                    .border(1.dp, palette.hairlineBorderColor, CircleShape)
                    .testTag("pin_key_clear")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "CLR",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Surface(
                onClick = { if (enabled) onDigit('0') },
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.72f else 0.35f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(buttonSize)
                    .minimumInteractiveComponentSize()
                    .border(1.dp, palette.hairlineBorderColor, CircleShape)
                    .testTag("pin_key_0")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "0",
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Surface(
                onClick = { if (enabled) onBackspace() },
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(buttonSize)
                    .minimumInteractiveComponentSize()
                    .border(1.dp, palette.hairlineBorderColor, CircleShape)
                    .testTag("pin_key_backspace")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace digit",
                        modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultLockScreen(
    authType: AppLockAuthType = AppLockAuthType.PIN_4,
    pinLength: Int = 4,
    lockoutRemainingSeconds: Int,
    cooldownEnabled: Boolean,
    onUnlockAttempt: (String, (PinVerifyOutcome) -> Unit) -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    val resolvedPinLength = if (authType == AppLockAuthType.PIN_6 || pinLength == 6) 6 else 4
    var pinInput by remember(authType, resolvedPinLength) { mutableStateOf("") }
    var passwordInput by remember(authType) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }

    val isLockedOut = cooldownEnabled && lockoutRemainingSeconds > 0
    val inputEnabled = !isLockedOut && !isVerifying

    fun submitSecret(secret: String, isPasswordMode: Boolean) {
        if (!inputEnabled) return
        if (isPasswordMode && secret.isBlank()) {
            errorMsg = "Enter your password"
            return
        }
        isVerifying = true
        onUnlockAttempt(secret) { outcome ->
            isVerifying = false
            if (!outcome.success) {
                if (isPasswordMode) passwordInput = "" else pinInput = ""
                errorPulse++
                val label = if (isPasswordMode) "password" else "PIN"
                errorMsg = when {
                    outcome.lockoutSeconds > 0 ->
                        "Too many attempts. Locked for ${outcome.lockoutSeconds}s"
                    cooldownEnabled && outcome.remainingBeforeCooldown > 0 ->
                        "Incorrect $label (${outcome.remainingBeforeCooldown} left before cooldown)"
                    else -> "Incorrect $label"
                }
            }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = palette.surfaceGlassColor,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OmniSaveBrandSticker()

                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Vault Locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = "OmniSave Vault Locked",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (authType == AppLockAuthType.PASSWORD) {
                            "Enter your security password to unlock."
                        } else {
                            "Enter your $resolvedPinLength-digit security PIN to unlock."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (authType != AppLockAuthType.PASSWORD) {
                        PinDotsRow(
                            enteredLength = pinInput.length,
                            pinLength = resolvedPinLength,
                            errorPulse = errorPulse
                        )
                    }

                    if (isLockedOut) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_cooldown_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Too many wrong attempts. Retry in ${lockoutRemainingSeconds}s.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("vault_pin_error_text")
                        )
                    } else if (authType != AppLockAuthType.PASSWORD) {
                        Spacer(Modifier.height(12.dp))
                    }

                    if (authType == AppLockAuthType.PASSWORD) {
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                errorMsg = null
                            },
                            enabled = inputEnabled,
                            singleLine = true,
                            label = { Text("Security Password") },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitSecret(passwordInput, isPasswordMode = true) }
                            ),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_password_input")
                        )
                        Button(
                            onClick = { submitSecret(passwordInput, isPasswordMode = true) },
                            enabled = inputEnabled && passwordInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("vault_password_unlock_btn")
                        ) {
                            Text(if (isVerifying) "Verifying..." else "Unlock Vault")
                        }
                    } else {
                        NumericPinPad(
                            enabled = inputEnabled,
                            compact = false,
                            onDigit = { digit ->
                                if (pinInput.length < resolvedPinLength) {
                                    errorMsg = null
                                    val updated = pinInput + digit
                                    pinInput = updated
                                    if (updated.length == resolvedPinLength) {
                                        submitSecret(updated, isPasswordMode = false)
                                    }
                                }
                            },
                            onBackspace = {
                                if (pinInput.isNotEmpty()) {
                                    pinInput = pinInput.dropLast(1)
                                    errorMsg = null
                                }
                            },
                            onClear = {
                                pinInput = ""
                                errorMsg = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnlockEntryDialog(
    entryTitle: String,
    authType: AppLockAuthType = AppLockAuthType.PIN_4,
    pinLength: Int = 4,
    lockoutRemainingSeconds: Int,
    cooldownEnabled: Boolean,
    onDismiss: () -> Unit,
    onUnlockAttempt: (String, (PinVerifyOutcome) -> Unit) -> Unit
) {
    val resolvedPinLength = if (authType == AppLockAuthType.PIN_6 || pinLength == 6) 6 else 4
    var pinInput by remember(authType, resolvedPinLength) { mutableStateOf("") }
    var passwordInput by remember(authType) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }

    val isLockedOut = cooldownEnabled && lockoutRemainingSeconds > 0
    val inputEnabled = !isLockedOut && !isVerifying

    fun submitSecret(secret: String, isPasswordMode: Boolean) {
        if (!inputEnabled) return
        if (isPasswordMode && secret.isBlank()) {
            errorMsg = "Enter your password"
            return
        }
        isVerifying = true
        onUnlockAttempt(secret) { outcome ->
            isVerifying = false
            if (!outcome.success) {
                if (isPasswordMode) passwordInput = "" else pinInput = ""
                errorPulse++
                val label = if (isPasswordMode) "password" else "PIN"
                errorMsg = when {
                    outcome.lockoutSeconds > 0 ->
                        "Locked for ${outcome.lockoutSeconds}s"
                    cooldownEnabled && outcome.remainingBeforeCooldown > 0 ->
                        "Incorrect $label (${outcome.remainingBeforeCooldown} left before cooldown)"
                    else -> "Incorrect $label"
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                if (authType == AppLockAuthType.PASSWORD) "Enter Security Password"
                else "Enter $resolvedPinLength-Digit PIN"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "\"$entryTitle\" is protected by your Built-in App Lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (authType != AppLockAuthType.PASSWORD) {
                    PinDotsRow(
                        enteredLength = pinInput.length,
                        pinLength = resolvedPinLength,
                        errorPulse = errorPulse
                    )
                }
                if (isLockedOut) {
                    Text(
                        text = "Cooldown active — retry in ${lockoutRemainingSeconds}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                } else if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                if (authType == AppLockAuthType.PASSWORD) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMsg = null
                        },
                        enabled = inputEnabled,
                        singleLine = true,
                        label = { Text("Password") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitSecret(passwordInput, isPasswordMode = true) }
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unlock_entry_password_input")
                    )
                } else {
                    NumericPinPad(
                        enabled = inputEnabled,
                        compact = true,
                        onDigit = { digit ->
                            if (pinInput.length < resolvedPinLength) {
                                errorMsg = null
                                val updated = pinInput + digit
                                pinInput = updated
                                if (updated.length == resolvedPinLength) {
                                    submitSecret(updated, isPasswordMode = false)
                                }
                            }
                        },
                        onBackspace = {
                            if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                        },
                        onClear = {
                            pinInput = ""
                            errorMsg = null
                        }
                    )
                }
            }
        },
        confirmButton = {
            if (authType == AppLockAuthType.PASSWORD) {
                Button(
                    onClick = { submitSecret(passwordInput, isPasswordMode = true) },
                    enabled = inputEnabled && passwordInput.isNotBlank(),
                    modifier = Modifier.testTag("unlock_entry_password_btn")
                ) {
                    Text(if (isVerifying) "Checking..." else "Unlock")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigureAppLockDialog(
    isUpdatingExisting: Boolean,
    initialAuthType: AppLockAuthType = AppLockAuthType.PIN_4,
    initialPinLength: Int = 4,
    subtitleOverride: String? = null,
    onDismiss: () -> Unit,
    onConfirmCredential: (secret: String, authType: AppLockAuthType) -> Unit
) {
    val defaultMode = when {
        initialAuthType == AppLockAuthType.PASSWORD -> AppLockAuthType.PASSWORD
        initialAuthType == AppLockAuthType.PIN_6 || initialPinLength == 6 -> AppLockAuthType.PIN_6
        else -> AppLockAuthType.PIN_4
    }
    var selectedMode by remember(defaultMode) { mutableStateOf(defaultMode) }
    var step by remember { mutableIntStateOf(1) }
    var firstPin by remember { mutableStateOf("") }
    var secondPin by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableIntStateOf(0) }

    val pinLen = if (selectedMode == AppLockAuthType.PIN_6) 6 else 4
    val activePin = if (step == 1) firstPin else secondPin

    fun switchMode(mode: AppLockAuthType) {
        selectedMode = mode
        step = 1
        firstPin = ""
        secondPin = ""
        passwordInput = ""
        confirmPasswordInput = ""
        errorMsg = null
    }

    fun submitCustomPassword() {
        when {
            !SecurityLockHelper.isValidCustomPassword(passwordInput) -> {
                errorMsg = "Password must be at least ${SecurityLockHelper.MIN_PASSWORD_LENGTH} characters"
            }
            passwordInput != confirmPasswordInput -> {
                errorMsg = "Passwords do not match"
            }
            else -> {
                onConfirmCredential(passwordInput, AppLockAuthType.PASSWORD)
                onDismiss()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(if (isUpdatingExisting) "Change App Lock" else "Set PIN or Password")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!subtitleOverride.isNullOrBlank()) {
                    Text(
                        text = subtitleOverride,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = selectedMode == AppLockAuthType.PIN_4,
                        onClick = { switchMode(AppLockAuthType.PIN_4) },
                        label = { Text("4-Digit PIN") },
                        modifier = Modifier.testTag("pin_length_4_chip")
                    )
                    FilterChip(
                        selected = selectedMode == AppLockAuthType.PIN_6,
                        onClick = { switchMode(AppLockAuthType.PIN_6) },
                        label = { Text("6-Digit PIN") },
                        modifier = Modifier.testTag("pin_length_6_chip")
                    )
                    FilterChip(
                        selected = selectedMode == AppLockAuthType.PASSWORD,
                        onClick = { switchMode(AppLockAuthType.PASSWORD) },
                        label = { Text("Password") },
                        modifier = Modifier.testTag("auth_mode_password_chip")
                    )
                }

                if (selectedMode == AppLockAuthType.PASSWORD) {
                    Text(
                        text = "Enter a custom password (at least ${SecurityLockHelper.MIN_PASSWORD_LENGTH} characters)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMsg = null
                        },
                        singleLine = true,
                        label = { Text("New Password") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPasswordInput,
                        onValueChange = {
                            confirmPasswordInput = it
                            errorMsg = null
                        },
                        singleLine = true,
                        label = { Text("Confirm Password") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitCustomPassword() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_password_confirm_input")
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(
                        text = if (step == 1) {
                            "Step 1 of 2: Enter a new $pinLen-digit PIN"
                        } else {
                            "Step 2 of 2: Re-enter PIN to confirm"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    PinDotsRow(
                        enteredLength = activePin.length,
                        pinLength = pinLen,
                        errorPulse = errorPulse
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    NumericPinPad(
                        enabled = true,
                        compact = true,
                        onDigit = { digit ->
                            errorMsg = null
                            if (step == 1) {
                                if (firstPin.length < pinLen) {
                                    val next = firstPin + digit
                                    firstPin = next
                                    if (next.length == pinLen) {
                                        step = 2
                                        secondPin = ""
                                    }
                                }
                            } else {
                                if (secondPin.length < pinLen) {
                                    val next = secondPin + digit
                                    secondPin = next
                                    if (next.length == pinLen) {
                                        if (next == firstPin) {
                                            onConfirmCredential(next, selectedMode)
                                            onDismiss()
                                        } else {
                                            errorPulse++
                                            errorMsg = "PINs did not match — re-enter confirmation"
                                            secondPin = ""
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = {
                            if (step == 1 && firstPin.isNotEmpty()) {
                                firstPin = firstPin.dropLast(1)
                            } else if (step == 2 && secondPin.isNotEmpty()) {
                                secondPin = secondPin.dropLast(1)
                            }
                        },
                        onClear = {
                            if (step == 1) firstPin = "" else secondPin = ""
                            errorMsg = null
                        }
                    )

                    if (step == 2) {
                        TextButton(
                            onClick = {
                                step = 1
                                firstPin = ""
                                secondPin = ""
                                errorMsg = null
                            }
                        ) {
                            Text("Start Over")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selectedMode == AppLockAuthType.PASSWORD) {
                Button(
                    onClick = { submitCustomPassword() },
                    enabled = passwordInput.isNotBlank() && confirmPasswordInput.isNotBlank(),
                    modifier = Modifier.testTag("save_password_lock_btn")
                ) {
                    Text("Save Password")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemoveAppLockDialog(
    authType: AppLockAuthType = AppLockAuthType.PIN_4,
    pinLength: Int = 4,
    lockoutRemainingSeconds: Int,
    cooldownEnabled: Boolean,
    onDismiss: () -> Unit,
    onVerifyAndRemove: (String, (PinVerifyOutcome) -> Unit) -> Unit
) {
    val resolvedPinLength = if (authType == AppLockAuthType.PIN_6 || pinLength == 6) 6 else 4
    var pinInput by remember(authType, resolvedPinLength) { mutableStateOf("") }
    var passwordInput by remember(authType) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }

    val isLockedOut = cooldownEnabled && lockoutRemainingSeconds > 0
    val inputEnabled = !isLockedOut && !isVerifying

    fun submitSecret(secret: String, isPasswordMode: Boolean) {
        if (!inputEnabled) return
        if (isPasswordMode && secret.isBlank()) {
            errorMsg = "Enter your current password"
            return
        }
        isVerifying = true
        onVerifyAndRemove(secret) { outcome ->
            isVerifying = false
            if (outcome.success) {
                onDismiss()
            } else {
                if (isPasswordMode) passwordInput = "" else pinInput = ""
                errorPulse++
                val label = if (isPasswordMode) "password" else "PIN"
                errorMsg = when {
                    outcome.lockoutSeconds > 0 ->
                        "Locked for ${outcome.lockoutSeconds}s"
                    cooldownEnabled && outcome.remainingBeforeCooldown > 0 ->
                        "Incorrect $label (${outcome.remainingBeforeCooldown} left)"
                    else -> "Incorrect $label"
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Disable Built-in App Lock") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (authType == AppLockAuthType.PASSWORD) {
                        "Confirm your current security password to disable vault protection."
                    } else {
                        "Confirm your current $resolvedPinLength-digit PIN to disable vault protection."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (authType != AppLockAuthType.PASSWORD) {
                    PinDotsRow(
                        enteredLength = pinInput.length,
                        pinLength = resolvedPinLength,
                        errorPulse = errorPulse
                    )
                }
                if (isLockedOut) {
                    Text(
                        text = "Cooldown active — retry in ${lockoutRemainingSeconds}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                } else if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                if (authType == AppLockAuthType.PASSWORD) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMsg = null
                        },
                        enabled = inputEnabled,
                        singleLine = true,
                        label = { Text("Current Password") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitSecret(passwordInput, isPasswordMode = true) }
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remove_lock_password_input")
                    )
                } else {
                    NumericPinPad(
                        enabled = inputEnabled,
                        compact = true,
                        onDigit = { digit ->
                            if (pinInput.length < resolvedPinLength) {
                                errorMsg = null
                                val updated = pinInput + digit
                                pinInput = updated
                                if (updated.length == resolvedPinLength) {
                                    submitSecret(updated, isPasswordMode = false)
                                }
                            }
                        },
                        onBackspace = {
                            if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                        },
                        onClear = {
                            pinInput = ""
                            errorMsg = null
                        }
                    )
                }
            }
        },
        confirmButton = {
            if (authType == AppLockAuthType.PASSWORD) {
                Button(
                    onClick = { submitSecret(passwordInput, isPasswordMode = true) },
                    enabled = inputEnabled && passwordInput.isNotBlank(),
                    modifier = Modifier.testTag("remove_lock_password_btn")
                ) {
                    Text(if (isVerifying) "Checking..." else "Disable Lock")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MonographPublishDialog(
    entry: ArchiveEntryEntity,
    onDismiss: () -> Unit,
    onPublish: (passwordEnabled: Boolean, password: String, selfDestructMode: MonographSelfDestructMode) -> Unit
) {
    var passwordEnabled by remember(entry.id) {
        mutableStateOf(!entry.monographPasswordHash.isNullOrBlank())
    }
    var customPassword by remember { mutableStateOf("") }
    var selfDestructEnabled by remember(entry.id) {
        mutableStateOf(
            MonographSelfDestructMode.fromName(entry.monographSelfDestructMode) != MonographSelfDestructMode.NONE
        )
    }
    var selectedMode by remember(entry.id) {
        val current = MonographSelfDestructMode.fromName(entry.monographSelfDestructMode)
        mutableStateOf(if (current == MonographSelfDestructMode.NONE) MonographSelfDestructMode.AFTER_VIEW else current)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                if (entry.monographUrl.isNullOrBlank()) "Publish as Monograph"
                else "Monograph Publish Settings"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Configure privacy and expiration rules before publishing \"${entry.title}\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Password Protection", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Require a custom password to open this Monograph.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = passwordEnabled,
                        onCheckedChange = {
                            passwordEnabled = it
                            errorMsg = null
                        },
                        modifier = Modifier.testTag("monograph_password_switch")
                    )
                }

                if (passwordEnabled) {
                    OutlinedTextField(
                        value = customPassword,
                        onValueChange = {
                            customPassword = it
                            errorMsg = null
                        },
                        label = {
                            Text(
                                if (!entry.monographPasswordHash.isNullOrBlank()) {
                                    "New password (leave blank to keep existing)"
                                } else {
                                    "Set custom password"
                                }
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monograph_password_input")
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Self-Destruct", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Automatically expire and unpublish after viewing or set duration.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = selfDestructEnabled,
                        onCheckedChange = { selfDestructEnabled = it },
                        modifier = Modifier.testTag("monograph_self_destruct_switch")
                    )
                }

                if (selfDestructEnabled) {
                    val modes = listOf(
                        MonographSelfDestructMode.AFTER_VIEW,
                        MonographSelfDestructMode.ONE_HOUR,
                        MonographSelfDestructMode.TWENTY_FOUR_HOURS,
                        MonographSelfDestructMode.SEVEN_DAYS
                    )
                    modes.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedMode = mode }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode }
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hasExistingHash = !entry.monographPasswordHash.isNullOrBlank()
                    if (passwordEnabled && customPassword.isBlank() && !hasExistingHash) {
                        errorMsg = "Enter a password to protect this Monograph"
                        return@Button
                    }
                    val resolvedMode = if (selfDestructEnabled) selectedMode else MonographSelfDestructMode.NONE
                    onPublish(passwordEnabled, customPassword, resolvedMode)
                    onDismiss()
                },
                modifier = Modifier.testTag("monograph_confirm_publish_btn")
            ) {
                Text(if (entry.monographUrl.isNullOrBlank()) "Publish" else "Save Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MonographPreviewDialog(
    entry: ArchiveEntryEntity,
    onVerifyPassword: (String) -> Boolean,
    onCheckExpired: () -> Unit,
    onDismiss: () -> Unit
) {
    val requiresPassword = !entry.monographPasswordHash.isNullOrBlank()
    var unlocked by remember(entry.id) { mutableStateOf(!requiresPassword) }
    var candidate by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val destructMode = MonographSelfDestructMode.fromName(entry.monographSelfDestructMode)

    AlertDialog(
        onDismissRequest = {
            if (unlocked) onCheckExpired()
            onDismiss()
        },
        icon = { Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(entry.title, fontWeight = FontWeight.Bold) },
        text = {
            if (!unlocked) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This Monograph is password-protected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = candidate,
                        onValueChange = {
                            candidate = it
                            errorMsg = null
                        },
                        label = { Text("Enter Monograph Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monograph_preview_password_input")
                    )
                    Button(
                        onClick = {
                            if (onVerifyPassword(candidate)) {
                                unlocked = true
                            } else {
                                errorMsg = "Incorrect Monograph password"
                            }
                        },
                        enabled = candidate.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Monograph")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!entry.monographUrl.isNullOrBlank()) {
                        Text(
                            text = entry.monographUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (destructMode == MonographSelfDestructMode.AFTER_VIEW) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Self-destruct active: Closing this preview will unpublish this Monograph.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    Text(
                        text = entry.content.ifBlank { entry.ocrExtractedText.ifBlank { entry.url ?: "(Empty entry)" } },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (unlocked) onCheckExpired()
                    onDismiss()
                }
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun MonographSignInPromptDialog(
    currentSignedInEmail: String? = null,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val credentialManager = remember(context) { androidx.credentials.CredentialManager.create(context) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                text = if (currentSignedInEmail.isNullOrBlank()) "Connect Google Account" else "Verify Monograph Account",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (currentSignedInEmail.isNullOrBlank()) {
                        "Sign in with Google to publish, update, or unpublish Monographs on the cloud so anyone with the link can view them."
                    } else {
                        "Currently signed in as $currentSignedInEmail. Re-authenticate or switch to the original publisher Google account to sync this Monograph."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!inlineError.isNullOrBlank()) {
                    Text(
                        text = inlineError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                GoogleSignInButton(
                    onAuthSuccess = {
                        inlineError = null
                        onAuthSuccess()
                    },
                    onAuthError = { msg ->
                        inlineError = msg
                        onAuthError(msg)
                    },
                    onAuthCancelled = {
                        inlineError = "Google Sign-In was cancelled. Try again when ready."
                    },
                    label = if (currentSignedInEmail.isNullOrBlank()) "Sign in with Google" else "Continue / Switch Google Account",
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "monograph_sign_in_btn"
                )
                if (!currentSignedInEmail.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            signOutFromGoogle(credentialManager, scope) {
                                inlineError = "Signed out. Tap above to choose another Google account."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monograph_switch_sign_out_btn")
                    ) {
                        Text("Sign Out Current Account")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MonographUpdatePasswordDialog(
    onConfirmPassword: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Encrypt Cloud Update", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter this Monograph's password so OmniSave can encrypt the updated cloud snapshot before uploading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Monograph Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("monograph_reencrypt_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPassword(password) },
                enabled = password.isNotBlank(),
                modifier = Modifier.testTag("monograph_reencrypt_confirm_btn")
            ) {
                Text("Encrypt & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemoteMonographPreviewDialog(
    previewState: RemoteMonographPreviewState,
    onDismiss: (consumeAfterView: Boolean) -> Unit
) {
    val monograph = previewState.monograph
    var unlocked by remember(monograph?.slug) {
        mutableStateOf(monograph != null && !monograph.passwordProtected)
    }
    var decryptedContent by remember(monograph?.slug) {
        mutableStateOf(monograph?.content.orEmpty())
    }
    var decryptedTags by remember(monograph?.slug) {
        mutableStateOf(monograph?.tags.orEmpty())
    }
    var decryptedExternalUrl by remember(monograph?.slug) {
        mutableStateOf(monograph?.externalUrl)
    }
    var candidate by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { onDismiss(unlocked) },
        icon = { Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                text = monograph?.title ?: "Loading Monograph...",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            when {
                previewState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                monograph == null -> {
                    Text(
                        text = previewState.errorMessage ?: "Monograph is unavailable or has expired.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                !unlocked -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "This shared Monograph is password-protected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = candidate,
                            onValueChange = {
                                candidate = it
                                errorMsg = null
                            },
                            label = { Text("Enter Monograph Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            isError = errorMsg != null,
                            supportingText = errorMsg?.let { msg -> { Text(msg) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_monograph_password_input")
                        )
                        Button(
                            onClick = {
                                val cipher = monograph.encryptedPayload
                                val salt = monograph.encryptionSalt
                                val iv = monograph.encryptionIv
                                if (cipher.isNullOrBlank() || salt.isNullOrBlank() || iv.isNullOrBlank()) {
                                    errorMsg = "Encrypted payload is missing"
                                    return@Button
                                }
                                runCatching {
                                    MonographCryptoHelper.decrypt(candidate, cipher, salt, iv)
                                }.onSuccess { decoded ->
                                    decryptedContent = decoded.content
                                    decryptedTags = decoded.tags
                                    decryptedExternalUrl = decoded.externalUrl ?: monograph.externalUrl
                                    unlocked = true
                                    errorMsg = null
                                }.onFailure {
                                    errorMsg = "Incorrect Monograph password"
                                }
                            },
                            enabled = candidate.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Decrypt & Read")
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (monograph.selfDestructMode == MonographSelfDestructMode.AFTER_VIEW.name) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Timer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Self-destruct active: Closing this preview will expire the link.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                        if (decryptedTags.isNotEmpty()) {
                            Text(
                                text = decryptedTags.joinToString("  ") { "#$it" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = decryptedContent.ifBlank { decryptedExternalUrl ?: "(Empty Monograph)" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(unlocked) }) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ReminderPickerDialog(
    currentReminderAt: Long?,
    onDismiss: () -> Unit,
    onSetReminder: (Long?) -> Unit
) {
    val formatter = remember { SimpleDateFormat("EEE, MMM d • HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Schedule Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentReminderAt != null) {
                    Text(
                        text = "Current reminder: ${formatter.format(Date(currentReminderAt))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val now = System.currentTimeMillis()
                val laterToday = now + 3 * 3_600_000L
                val tomorrowMorning = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                }.timeInMillis
                val nextWeek = now + 7L * 86_400_000L

                OutlinedButton(
                    onClick = {
                        onSetReminder(laterToday)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("In 3 Hours (${formatter.format(Date(laterToday))})")
                }
                OutlinedButton(
                    onClick = {
                        onSetReminder(tomorrowMorning)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tomorrow 9:00 AM")
                }
                OutlinedButton(
                    onClick = {
                        onSetReminder(nextWeek)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("In 7 Days")
                }
                if (currentReminderAt != null) {
                    TextButton(
                        onClick = {
                            onSetReminder(null)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Reminder", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
