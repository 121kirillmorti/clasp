/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Authorization screen + AuthViewModel. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.presentation.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.AppMetadata
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LoginUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val login: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false,
)

sealed interface AuthEvent {
    data class LoginChanged(val value: String) : AuthEvent
    data class PasswordChanged(val value: String) : AuthEvent
    data object Submit : AuthEvent
    data object ErrorDismissed : AuthEvent
}

class AuthViewModel(
    private val loginUseCase: LoginUseCase,
    repo: BilimClassRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(AuthUiState(loggedIn = repo.session().loggedIn))
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    fun onEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.LoginChanged -> _ui.update { it.copy(login = event.value, error = null) }
            is AuthEvent.PasswordChanged -> _ui.update { it.copy(password = event.value, error = null) }
            AuthEvent.ErrorDismissed -> _ui.update { it.copy(error = null) }
            AuthEvent.Submit -> submit()
        }
    }

    private fun submit() {
        val current = _ui.value
        if (current.login.isBlank() || current.password.isBlank()) {
            _ui.update { it.copy(error = "Введите логин и пароль") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, error = null) }
            loginUseCase(current.login, current.password)
                .onSuccess { _ui.update { it.copy(loading = false, loggedIn = true) } }
                .onFailure { error ->
                    _ui.update {
                        it.copy(loading = false, error = error.message ?: "Ошибка сети — проверьте соединение")
                    }
                }
        }
    }
}

@Composable
fun AuthScreen(factory: ViewModelProvider.Factory, onSuccess: () -> Unit) {
    val vm: AuthViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(state.loggedIn) {
        if (state.loggedIn) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onSuccess()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = androidx.compose.ui.res.painterResource(id = com.github.kirillmorti.bilimclass.R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .clip(appShape(ExpressiveShapes.Cookie))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Spacer(Modifier.height(16.dp))
        Text("BilimClass", style = MaterialTheme.typography.displayLarge)
        Text("неофициальный клиент", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

        Spacer(Modifier.height(32.dp))
        OutlinedTextField(
            value = state.login,
            onValueChange = { vm.onEvent(AuthEvent.LoginChanged(it)) },
            label = { Text("Логин") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.password,
            onValueChange = { vm.onEvent(AuthEvent.PasswordChanged(it)) },
            label = { Text("Пароль") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        state.error?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { vm.onEvent(AuthEvent.Submit) },
            enabled = !state.loading,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (state.loading) CircularProgressIndicator() else Text("Войти")
        }

        Spacer(Modifier.height(32.dp))
        Text(
            AppMetadata.DISCLAIMER,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            AppMetadata.DEVELOPER_CREDIT_LINE,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
