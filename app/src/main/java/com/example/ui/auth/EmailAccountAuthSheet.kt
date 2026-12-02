package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.AccountNotFoundAuthException
import com.example.auth.EmailAccountRepository
import com.example.auth.EmailAccountSession
import com.example.ui.components.ProvideSafeTextToolbar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailAccountAuthSheet(
    language: String,
    initialMode: String = "LOGIN", // LOGIN | SIGNUP
    onAuthSuccess: (EmailAccountSession, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isBn = language == "BN"

    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showQuickCreateOffer by remember { mutableStateOf(false) }

    fun submitAuth(forceSignUp: Boolean = false) {
        if (isSubmitting) return
        val targetMode = if (forceSignUp) "SIGNUP" else mode
        val trimmedEmail = email.trim()
        if (trimmedEmail.isBlank()) {
            errorMessage = if (isBn) "জিমেইল / ইমেইল অ্যাড্রেস লিখুন।" else "Please enter an email address."
            showQuickCreateOffer = false
            return
        }
        if (password.length < 6) {
            errorMessage = if (isBn) "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।" else "Password must be at least 6 characters."
            showQuickCreateOffer = false
            return
        }
        val effectiveConfirm = if (forceSignUp) password else confirmPassword
        val effectiveName = displayName.ifBlank { trimmedEmail.substringBefore("@") }
        if (targetMode == "SIGNUP" && password != effectiveConfirm) {
            errorMessage = if (isBn) "দুটি পাসওয়ার্ড এক নয়। আবার যাচাই করুন।" else "Passwords do not match."
            showQuickCreateOffer = false
            return
        }

        keyboardController?.hide()
        isSubmitting = true
        errorMessage = null
        showQuickCreateOffer = false
        scope.launch {
            val res = if (targetMode == "SIGNUP") {
                EmailAccountRepository.createAccount(
                    context = context,
                    displayName = effectiveName,
                    email = trimmedEmail,
                    password = password
                )
            } else {
                EmailAccountRepository.loginWithEmail(
                    context = context,
                    email = trimmedEmail,
                    password = password
                )
            }
            isSubmitting = false
            res.onSuccess { session ->
                onAuthSuccess(session, targetMode == "SIGNUP")
            }.onFailure { err ->
                showQuickCreateOffer = (targetMode == "LOGIN" && err is AccountNotFoundAuthException)
                errorMessage = err.localizedMessage ?: err.message ?: "অ্যাকাউন্ট প্রক্রিয়া সম্পন্ন হয়নি।"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ProvideSafeTextToolbar {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AlternateEmail,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isBn) "জিমেইল ও পাসওয়ার্ড অ্যাকাউন্ট" else "Gmail & Password Account",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = if (isBn) "নতুন অ্যাকাউন্ট তৈরি করুন অথবা লগইন করুন" else "Create a new account or sign in securely",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("email_auth_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = if (isBn) "বন্ধ করুন" else "Close"
                    )
                }
            }

            // Login vs Sign Up Mode Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = mode == "LOGIN",
                    onClick = {
                        mode = "LOGIN"
                        errorMessage = null
                        showQuickCreateOffer = false
                    },
                    label = {
                        Text(
                            text = if (isBn) "🔑 লগইন করুন" else "🔑 Sign In",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("email_auth_tab_login")
                )
                FilterChip(
                    selected = mode == "SIGNUP",
                    onClick = {
                        mode = "SIGNUP"
                        errorMessage = null
                        showQuickCreateOffer = false
                    },
                    label = {
                        Text(
                            text = if (isBn) "✨ অ্যাকাউন্ট তৈরি" else "✨ Create Account",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("email_auth_tab_signup")
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_auth_error_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (showQuickCreateOffer && email.trim().isNotBlank() && password.length >= 6) {
                            Button(
                                onClick = {
                                    if (displayName.isBlank()) {
                                        displayName = email.trim().substringBefore("@")
                                    }
                                    confirmPassword = password
                                    mode = "SIGNUP"
                                    submitAuth(forceSignUp = true)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("email_auth_quick_create_btn")
                            ) {
                                Text(
                                    text = if (isBn) "✨ এই জিমেইল ও পাসওয়ার্ড দিয়ে অ্যাকাউন্ট তৈরি ও লগইন" else "✨ Create & Sign In with this Email & Password",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (mode == "SIGNUP") {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = {
                                displayName = it
                                errorMessage = null
                                showQuickCreateOffer = false
                            },
                            label = { Text(if (isBn) "আপনার পুরো নাম" else "Full Name") },
                            placeholder = { Text(if (isBn) "যেমন: রাকিব হাসান" else "e.g. Rakib Hasan") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_auth_name_input")
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                            showQuickCreateOffer = false
                        },
                        label = { Text(if (isBn) "জিমেইল / ইমেইল অ্যাড্রেস" else "Gmail / Email Address") },
                        placeholder = { Text("example@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_auth_email_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                            showQuickCreateOffer = false
                        },
                        label = { Text(if (isBn) "পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর)" else "Password (min 6 characters)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (mode == "SIGNUP") ImeAction.Next else ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            onDone = { submitAuth(false) }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_auth_password_input")
                    )

                    if (mode == "SIGNUP") {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                errorMessage = null
                            },
                            label = { Text(if (isBn) "পাসওয়ার্ড নিশ্চিত করুন" else "Confirm Password") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                                    Icon(
                                        imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showConfirmPassword) "Hide confirm password" else "Show confirm password"
                                    )
                                }
                            },
                            visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitAuth(false) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_auth_confirm_password_input")
                        )
                    }
                }
            }

            Button(
                onClick = { submitAuth(false) },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("email_auth_submit_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(if (isBn) "অপেক্ষা করুন..." else "Please wait...")
                } else {
                    Text(
                        text = if (mode == "SIGNUP") {
                            if (isBn) "✨ নতুন অ্যাকাউন্ট তৈরি করুন" else "✨ Create Account"
                        } else {
                            if (isBn) "🔑 লগইন করুন" else "🔑 Sign In"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = {
                        mode = if (mode == "LOGIN") "SIGNUP" else "LOGIN"
                        errorMessage = null
                        showQuickCreateOffer = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (mode == "LOGIN") {
                            if (isBn) "নতুন ইউজার? জিমেইল দিয়ে অ্যাকাউন্ট তৈরি করুন" else "New here? Create an account with Gmail"
                        } else {
                            if (isBn) "আগেই অ্যাকাউন্ট আছে? লগইন করুন" else "Already have an account? Sign in"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        }
    }
}
