/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Общая обвязка экранов, которые читают данные сервера без кэша.
 */
package com.github.kirillmorti.bilimclass.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.BilimClassApp
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.di.AppContainer
import kotlinx.coroutines.CancellationException

@Composable
fun rememberContainer(): AppContainer {
    val context = LocalContext.current
    return remember(context) { (context.applicationContext as BilimClassApp).container }
}

private sealed interface Remote<out T> {
    data object Loading : Remote<Nothing>
    data class Ready<T>(val value: T) : Remote<T>
    data class Failed(val message: Int?) : Remote<Nothing>
}

/** Подсказка для кодов, при которых повтор бесполезен. */
private fun hintFor(message: String): Int? = when {
    "HTTP 403" in message -> R.string.remote_blocked
    "HTTP 426" in message || "HTTP 401" in message -> R.string.session_expired_text
    else -> null
}

@Composable
fun <T> RemoteContent(
    key: Any?,
    load: suspend () -> T,
    onOpenSite: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var state by remember(key) { mutableStateOf<Remote<T>>(Remote.Loading) }
    LaunchedEffect(key, attempt) {
        state = Remote.Loading
        state = try {
            Remote.Ready(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Remote.Failed(hintFor(e.message.orEmpty()))
        }
    }
    Box(modifier.fillMaxSize()) {
        when (val current = state) {
            Remote.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is Remote.Ready -> content(current.value)
            is Remote.Failed -> Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.remote_error), style = MaterialTheme.typography.titleLarge)
                current.message?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.remote_retry)) }
                    Button(onClick = onOpenSite) { Text(stringResource(R.string.remote_open_site)) }
                }
            }
        }
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
    )
}
