/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Smart radar: all SOR lessons + pending homework sorted by date.
 */
package com.github.kirillmorti.bilimclass.presentation.radar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.domain.model.RadarItem
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveRadarUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SetHomeworkDoneUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RadarViewModel(
    observeRadar: ObserveRadarUseCase,
    private val setHomeworkDone: SetHomeworkDoneUseCase,
) : ViewModel() {
    data class UiState(val items: List<RadarItem> = emptyList(), val done: Map<String, Boolean> = emptyMap())

    val ui: StateFlow<UiState> = observeRadar()
        .map { UiState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun toggle(uuid: String, done: Boolean) {
        viewModelScope.launch { setHomeworkDone(uuid, done) }
    }
}

@Composable
fun RadarScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: RadarViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle(
                "Радар СОР и дедлайнов",
                "Всё, что type == \"sor\" или ждёт выполнения домашки, отсортировано по дате.",
            )
        }
        items(state.items, key = { "${it.lesson.scheduleUuid}-${it.reason}" }) { item ->
            RadarRow(item, onToggle = { vm.toggle(item.lesson.scheduleUuid, it) })
        }
    }
}

@Composable
private fun RadarRow(item: RadarItem, onToggle: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = appShape(ExpressiveShapes.SoftBurst),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(formatDate(item.dueDate), style = MaterialTheme.typography.labelLarge)
                Text(item.lesson.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${formatTime(item.lesson.timeStart)} · ${item.lesson.theme.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(6.dp))
                ExpressiveCapsule(item.reason.name, true, {})
            }
            if (item.reason != RadarItem.Reason.SOR) {
                Checkbox(
                    checked = false,
                    onCheckedChange = { checked ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggle(checked)
                    },
                )
            }
        }
    }
}
