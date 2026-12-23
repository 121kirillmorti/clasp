/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Настройки → время уроков по номерам.
 */
package com.github.kirillmorti.bilimclass.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.presentation.common.InfoCard
import com.github.kirillmorti.bilimclass.presentation.common.TimeDialog
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer
import java.time.LocalTime
import kotlin.math.roundToInt

private const val MAX_LESSONS = 14
private const val BREAK_MINUTES = 10L

@Composable
fun BellsScreen(modifier: Modifier = Modifier) {
    val store = rememberContainer().bells
    val settings by store.settings.collectAsState()
    var editing by remember { mutableStateOf<Int?>(null) }
    val numbers = settings.starts.keys.sorted()

    /** Подсказка для нового номера: конец предыдущего урока плюс перемена. */
    fun suggested(number: Int): LocalTime = settings.starts[number]
        ?: settings.starts[number - 1]?.plusMinutes(settings.lessonMinutes + BREAK_MINUTES)
        ?: LocalTime.of(8, 0)

    editing?.let { number ->
        TimeDialog(
            title = stringResource(R.string.bells_number, number),
            initial = suggested(number),
            onPicked = {
                store.setStart(number, it)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                stringResource(R.string.bells_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(numbers, key = { it }) { number ->
            InfoCard(
                Modifier.animateItem().clip(MaterialTheme.shapes.extraLarge).clickable { editing = number },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.bells_number, number),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    val start = settings.starts.getValue(number)
                    Text(
                        "${formatTime(start)} – ${formatTime(start.plusMinutes(settings.lessonMinutes.toLong()))}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    IconButton(onClick = { store.remove(number) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.bells_remove, number))
                    }
                }
            }
        }
        item {
            val next = (1..MAX_LESSONS).firstOrNull { it !in settings.starts }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { editing = next }, enabled = next != null) { Text(stringResource(R.string.bells_add)) }
                if (numbers.isNotEmpty()) {
                    TextButton(onClick = store::reset) { Text(stringResource(R.string.bells_reset)) }
                }
            }
        }
        item {
            InfoCard {
                Text(
                    stringResource(R.string.bells_length, settings.lessonMinutes),
                    style = MaterialTheme.typography.titleMedium,
                )
                Slider(
                    value = settings.lessonMinutes.toFloat(),
                    onValueChange = { store.setLessonMinutes((it / 5).roundToInt() * 5) },
                    valueRange = 20f..90f,
                    steps = 13,
                )
            }
        }
    }
}
