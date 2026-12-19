package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LockType
import com.example.data.SecuritySettings
import com.example.security.BiometricStatus
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDark
import com.example.ui.theme.RoyalBlueLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun LockScreen(
    security: SecuritySettings,
    biometricStatus: BiometricStatus,
    onVerifySecret: (String, (Boolean, Long) -> Unit) -> Unit,
    onRequestBiometric: () -> Unit
) {
    val canUseBiometric = security.biometricEnabled && biometricStatus == BiometricStatus.AVAILABLE
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutUntil by remember(security.lockoutUntilMillis) {
        mutableLongStateOf(security.lockoutUntilMillis)
    }
    var remainingSeconds by remember { mutableLongStateOf(0L) }
    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    // Countdown timer if locked out after repeated wrong attempts
    LaunchedEffect(lockoutUntil) {
        while (lockoutUntil > System.currentTimeMillis()) {
            remainingSeconds = ((lockoutUntil - System.currentTimeMillis()) / 1000L) + 1L
            delay(500L)
        }
        remainingSeconds = 0L
    }

    // Automatically trigger fingerprint prompt once when lock screen appears
    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric && lockoutUntil <= System.currentTimeMillis()) {
            delay(250L)
            onRequestBiometric()
        }
    }

    suspend fun triggerShake() {
        repeat(3) {
            shakeOffset.animateTo(14f, tween(45))
            shakeOffset.animateTo(-14f, tween(45))
        }
        shakeOffset.animateTo(0f, tween(45))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(RoyalBlueLight, RoyalBlue, RoyalBlueDark)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 420.dp)
                .align(Alignment.Center)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header branding
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PureWhite.copy(alpha = 0.16f),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    color = PureWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (security.lockType == LockType.PIN) {
                        "Ingresa tu PIN para continuar"
                    } else {
                        "Ingresa tu contraseña para continuar"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = PureWhite.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
            }

            if (security.lockType == LockType.PIN) {
                var pinInput by remember { mutableStateOf("") }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // PIN dots indicator
                    Row(
                        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dotsCount = maxOf(4, pinInput.length)
                        repeat(dotsCount.coerceAtMost(6)) { index ->
                            val filled = index < pinInput.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) PureWhite else Color.Transparent)
                                    .border(2.dp, PureWhite.copy(alpha = if (filled) 1f else 0.55f), CircleShape)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val statusText = when {
                        remainingSeconds > 0 -> "Demasiados intentos. Espera ${remainingSeconds}s"
                        errorMessage != null -> errorMessage!!
                        else -> " "
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (remainingSeconds > 0 || errorMessage != null) Color(0xFFFFD5D1) else Color.Transparent,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Custom PIN Keypad
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        rows.forEach { rowDigits ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                rowDigits.forEach { digit ->
                                    PinKeyButton(
                                        label = digit,
                                        enabled = remainingSeconds == 0L,
                                        onClick = {
                                            if (pinInput.length < 6) {
                                                errorMessage = null
                                                pinInput += digit
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Bottom row: Fingerprint | 0 | Backspace
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canUseBiometric) {
                                IconButton(
                                    onClick = onRequestBiometric,
                                    enabled = remainingSeconds == 0L,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .testTag("lock_fingerprint_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fingerprint,
                                        contentDescription = stringResource(R.string.cd_fingerprint),
                                        tint = PureWhite,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.size(72.dp))
                            }

                            PinKeyButton(
                                label = "0",
                                enabled = remainingSeconds == 0L,
                                onClick = {
                                    if (pinInput.length < 6) {
                                        errorMessage = null
                                        pinInput += "0"
                                    }
                                }
                            )

                            IconButton(
                                onClick = {
                                    if (pinInput.isNotEmpty()) {
                                        pinInput = pinInput.dropLast(1)
                                        errorMessage = null
                                    }
                                },
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("pin_backspace_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = stringResource(R.string.cd_backspace),
                                    tint = PureWhite,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Button(
                        onClick = {
                            if (pinInput.length >= 4 && remainingSeconds == 0L) {
                                onVerifySecret(pinInput) { ok, until ->
                                    if (!ok) {
                                        pinInput = ""
                                        lockoutUntil = until
                                        errorMessage = if (until > System.currentTimeMillis()) {
                                            "Bloqueado temporalmente"
                                        } else {
                                            "PIN incorrecto"
                                        }
                                        scope.launch { triggerShake() }
                                    }
                                }
                            }
                        },
                        enabled = pinInput.length >= 4 && remainingSeconds == 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("unlock_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = RoyalBlue,
                            disabledContainerColor = PureWhite.copy(alpha = 0.35f),
                            disabledContentColor = PureWhite.copy(alpha = 0.7f)
                        )
                    ) {
                        Text(
                            text = "DESBLOQUEAR",
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
            } else {
                // Password mode
                var passwordInput by remember { mutableStateOf("") }
                var showPassword by remember { mutableStateOf(false) }

                fun submitPassword() {
                    if (passwordInput.isEmpty() || remainingSeconds > 0L) return
                    onVerifySecret(passwordInput) { ok, until ->
                        if (!ok) {
                            passwordInput = ""
                            lockoutUntil = until
                            errorMessage = if (until > System.currentTimeMillis()) {
                                "Bloqueado temporalmente"
                            } else {
                                "Contraseña incorrecta"
                            }
                            scope.launch { triggerShake() }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMessage = null
                        },
                        label = { Text("Contraseña", color = PureWhite.copy(alpha = 0.85f)) },
                        singleLine = true,
                        enabled = remainingSeconds == 0L,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitPassword() }),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = stringResource(R.string.cd_toggle_password),
                                    tint = PureWhite
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PureWhite,
                            unfocusedBorderColor = PureWhite.copy(alpha = 0.6f),
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            cursorColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_unlock_input")
                    )

                    if (remainingSeconds > 0 || errorMessage != null) {
                        Text(
                            text = if (remainingSeconds > 0) {
                                "Demasiados intentos. Espera ${remainingSeconds}s"
                            } else {
                                errorMessage.orEmpty()
                            },
                            color = Color(0xFFFFD5D1),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Button(
                        onClick = { submitPassword() },
                        enabled = passwordInput.isNotEmpty() && remainingSeconds == 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("unlock_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = RoyalBlue
                        )
                    ) {
                        Text(
                            text = "DESBLOQUEAR",
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        )
                    }

                    if (canUseBiometric) {
                        OutlinedButton(
                            onClick = onRequestBiometric,
                            enabled = remainingSeconds == 0L,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("lock_fingerprint_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, PureWhite.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fingerprint,
                                contentDescription = stringResource(R.string.cd_fingerprint),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Usar huella dactilar",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("pin_key_$label"),
        shape = CircleShape,
        color = PureWhite.copy(alpha = if (enabled) 0.14f else 0.06f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                color = PureWhite.copy(alpha = if (enabled) 1f else 0.45f)
            )
        }
    }
}
