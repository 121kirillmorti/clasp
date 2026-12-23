/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Вкладка «Ещё»: профиль, инструменты, настройки, экспорт и сброс данных.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.more

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Language
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.github.kirillmorti.bilimclass.AppMetadata
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeSettings
import com.github.kirillmorti.bilimclass.core.util.findActivity
import com.github.kirillmorti.bilimclass.core.util.saveLanguage
import com.github.kirillmorti.bilimclass.core.util.savedLanguage
import com.github.kirillmorti.bilimclass.data.local.profile.GrowthPlanStore
import com.github.kirillmorti.bilimclass.data.local.profile.LocalProfile
import com.github.kirillmorti.bilimclass.data.local.profile.LocalProfileStore
import com.github.kirillmorti.bilimclass.data.local.profile.ReminderStore
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.repository.SettingsRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LogoutUseCase
import com.github.kirillmorti.bilimclass.notifications.LessonReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private data class OfficeEntry(val route: String, val icon: ImageVector, val title: Int, val hint: Int)

private val officeEntries = listOf(
    OfficeEntry("office_grades", Icons.Rounded.WorkspacePremium, R.string.office_grades, R.string.office_grades_hint),
    OfficeEntry("office_homework", Icons.Rounded.Checklist, R.string.office_homework, R.string.office_homework_hint),
    OfficeEntry("office_chats", Icons.Rounded.Forum, R.string.office_chats, R.string.office_chats_hint),
    OfficeEntry("office_school", Icons.Rounded.Groups, R.string.office_school, R.string.office_school_hint),
    OfficeEntry("office_sessions", Icons.Rounded.Devices, R.string.office_sessions, R.string.office_sessions_hint),
    OfficeEntry("office_news", Icons.Rounded.Newspaper, R.string.office_news, R.string.office_news_hint),
    OfficeEntry("site", Icons.Rounded.Language, R.string.office_site, R.string.office_site_hint),
)

data class MoreUiState(
    val profile: LocalProfile = LocalProfile(),
    val theme: ThemeSettings = ThemeSettings(),
    val remindersEnabled: Boolean = false,
    val permissionAsked: Boolean = false,
)

class MoreViewModel(
    private val context: Context,
    private val profileStore: LocalProfileStore,
    private val growthPlanStore: GrowthPlanStore,
    private val reminderStore: ReminderStore,
    private val settings: SettingsRepository,
    private val repository: BilimClassRepository,
    private val logoutUseCase: LogoutUseCase,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        MoreUiState(
            profile = profileStore.profile.value,
            theme = settings.observeTheme().value,
            remindersEnabled = reminderStore.enabled.value,
            permissionAsked = reminderStore.permissionAsked.value,
        ),
    )
    val ui: StateFlow<MoreUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            profileStore.profile.collect { profile -> _ui.update { it.copy(profile = profile) } }
        }
        viewModelScope.launch {
            settings.observeTheme().collect { theme -> _ui.update { it.copy(theme = theme) } }
        }
        viewModelScope.launch {
            reminderStore.enabled.collect { enabled -> _ui.update { it.copy(remindersEnabled = enabled) } }
        }
        viewModelScope.launch {
            reminderStore.permissionAsked.collect { asked -> _ui.update { it.copy(permissionAsked = asked) } }
        }
    }

    fun updateProfile(name: String, school: String, className: String) {
        profileStore.updateDetails(name = name, className = className, schoolNumber = school)
    }

    fun updateAvatar(uri: Uri?) = profileStore.setAvatar(uri)

    fun setReminders(enabled: Boolean) {
        reminderStore.setEnabled(enabled)
        LessonReminderWorker.setEnabled(context, enabled)
    }

    fun markPermissionAsked() = reminderStore.markPermissionAsked()

    /** Расписание в формате iCalendar. Экспорт запускается только по кнопке. */
    suspend fun buildIcs(): String = withContext(Dispatchers.IO) {
        val lessons = repository.observeLessons().first()
            .filter { it.date != null && it.timeStart != null }
            .sortedWith(compareBy({ it.date }, { it.timeStart }))
        val stamp = ZonedDateTime.now(ZoneOffset.UTC)
            .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
        val dateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        val builder = StringBuilder()
        builder.append("BEGIN:VCALENDAR\r\n")
        builder.append("VERSION:2.0\r\n")
        builder.append("PRODID:-//Clasp//Clasp unofficial BilimClass client//RU\r\n")
        builder.append("CALSCALE:GREGORIAN\r\n")
        builder.append("METHOD:PUBLISH\r\n")
        lessons.forEach { lesson ->
            val day = lesson.date ?: return@forEach
            val start = lesson.timeStart ?: return@forEach
            val end = lesson.timeEnd ?: start.plusMinutes(40)
            builder.append("BEGIN:VEVENT\r\n")
            builder.append("UID:")
                .append(lesson.scheduleUuid.ifBlank { "${day}-${start}".replace(":", "") })
                .append("@clasp\r\n")
            builder.append("DTSTAMP:").append(stamp).append("\r\n")
            builder.append("DTSTART:").append(day.atTime(start).format(dateTime)).append("\r\n")
            builder.append("DTEND:").append(day.atTime(end).format(dateTime)).append("\r\n")
            builder.append("SUMMARY:").append(icsEscape(lesson.title)).append("\r\n")
            lesson.cabinet?.takeIf { it.isNotBlank() }?.let {
                builder.append("LOCATION:").append(icsEscape(it)).append("\r\n")
            }
            lesson.homework?.takeIf { it.isNotBlank() }?.let {
                builder.append("DESCRIPTION:").append(icsEscape(it)).append("\r\n")
            }
            builder.append("END:VEVENT\r\n")
        }
        builder.append("END:VCALENDAR\r\n")
        builder.toString()
    }

    /** Полный локальный снимок данных: профиль, настройки, уроки, оценки. */
    suspend fun buildJson(): String = withContext(Dispatchers.IO) {
        val profile = profileStore.profile.value
        val theme = settings.observeTheme().value
        val lessons = repository.observeLessons().first()
            .sortedWith(compareBy({ it.date }, { it.timeStart }))
        val marks = repository.observeMarks().first()

        val root = JSONObject()
        root.put("app", AppMetadata.APP_NAME)
        root.put("version", AppMetadata.VERSION_NAME)
        root.put("unofficial", true)
        root.put("exported_at", LocalDateTime.now().toString())
        root.put(
            "profile",
            JSONObject().apply {
                put("name", profile.name)
                put("nickname", profile.nickname)
                put("school_number", profile.schoolNumber)
                put("class_name", profile.className)
            },
        )
        root.put(
            "settings",
            JSONObject().apply {
                put("theme_mode", theme.mode.name)
                put("amoled", theme.amoled)
                put("text_scale", theme.textScale.toDouble())
                put("shape_style", theme.shapeStyle.name)
                put("lesson_reminders", reminderStore.enabled.value)
            },
        )
        root.put(
            "lessons",
            JSONArray().apply {
                lessons.forEach { lesson ->
                    put(
                        JSONObject().apply {
                            put("uuid", lesson.scheduleUuid)
                            put("subject_id", lesson.subjectId ?: JSONObject.NULL)
                            put("title", lesson.title)
                            put("type", lesson.type.name)
                            put("date", lesson.date?.toString() ?: JSONObject.NULL)
                            put("time_start", lesson.timeStart?.toString() ?: JSONObject.NULL)
                            put("time_end", lesson.timeEnd?.toString() ?: JSONObject.NULL)
                            put("cabinet", lesson.cabinet ?: JSONObject.NULL)
                            put("teacher", lesson.teacher ?: JSONObject.NULL)
                            put("homework", lesson.homework ?: JSONObject.NULL)
                        },
                    )
                }
            },
        )
        root.put(
            "marks",
            JSONArray().apply {
                marks.forEach { mark ->
                    put(
                        JSONObject().apply {
                            put("schedule_uuid", mark.scheduleUuid ?: JSONObject.NULL)
                            put("subject_id", mark.subjectId ?: JSONObject.NULL)
                            put("attendance", mark.attendance.name)
                            put("regular", mark.regular.value ?: JSONObject.NULL)
                            put("sor", mark.sor.value ?: JSONObject.NULL)
                            put("soch", mark.soch.value ?: JSONObject.NULL)
                            put("po", mark.po.value ?: JSONObject.NULL)
                            put("comment", mark.effectiveComment() ?: JSONObject.NULL)
                        },
                    )
                }
            },
        )
        root.toString(2)
    }

    /** Сбрасывает только локальные данные: сессия входа остаётся. */
    suspend fun resetLocalData() {
        withContext(Dispatchers.IO) {
            repository.clearLocalData()
            profileStore.clear()
            growthPlanStore.clear()
            reminderStore.clear()
            LessonReminderWorker.setEnabled(context, false)
            context.getSharedPreferences("bilimclass_notified_lessons", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            File(context.filesDir, "books").listFiles()?.forEach { it.deleteRecursively() }
            context.cacheDir.listFiles()
                ?.filter { it.name.startsWith("ocr_") }
                ?.forEach { it.delete() }
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            logoutUseCase()
            onDone()
        }
    }

    private fun icsEscape(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")
}

@Composable
fun MoreScreen(
    factory: ViewModelProvider.Factory,
    modifier: Modifier = Modifier,
    onOpenOcr: () -> Unit = {},
    onOpenBooks: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onLoggedOut: () -> Unit = {},
) {
    val vm: MoreViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showEditProfile by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(vm::updateAvatar)
    }

    val icsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val written = runCatching {
                    writeText(context, uri, vm.buildIcs())
                }.isSuccess
                Toast.makeText(
                    context,
                    context.getString(if (written) R.string.more_export_success else R.string.more_export_error),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val written = runCatching {
                    writeText(context, uri, vm.buildJson())
                }.isSuccess
                Toast.makeText(
                    context,
                    context.getString(if (written) R.string.more_export_success else R.string.more_export_error),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.setReminders(true)
        } else {
            Toast.makeText(context, context.getString(R.string.more_permission_denied), Toast.LENGTH_LONG).show()
        }
    }

    fun toggleReminders(next: Boolean) {
        if (!next) {
            vm.setReminders(false)
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            if (state.permissionAsked) {
                Toast.makeText(
                    context,
                    context.getString(R.string.more_permission_denied),
                    Toast.LENGTH_LONG,
                ).show()
            } else {
                vm.markPermissionAsked()
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            vm.setReminders(true)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle(
                title = stringResource(R.string.more_title),
                subtitle = stringResource(R.string.app_subtitle),
            )
        }

        item {
            ProfileCard(
                profile = state.profile,
                onPickAvatar = { avatarLauncher.launch("image/*") },
                onEdit = { showEditProfile = true },
            )
        }

        item { MoreSectionHeader(stringResource(R.string.office_section)) }
        items(officeEntries, key = { it.route }) { entry ->
            MoreActionCard(
                icon = entry.icon,
                title = stringResource(entry.title),
                subtitle = stringResource(entry.hint),
                onClick = { onOpenRoute(entry.route) },
            )
        }

        item { MoreSectionHeader(stringResource(R.string.more_section_tools)) }
        item {
            MoreActionCard(
                icon = Icons.Rounded.PhotoCamera,
                title = stringResource(R.string.tools_ocr_title),
                subtitle = stringResource(R.string.tools_ocr_description),
                onClick = onOpenOcr,
            )
        }
        item {
            MoreActionCard(
                icon = Icons.Rounded.MenuBook,
                title = stringResource(R.string.tools_library_title),
                subtitle = stringResource(R.string.tools_library_description),
                onClick = onOpenLibrary,
            )
        }
        item {
            MoreActionCard(
                icon = Icons.Rounded.Download,
                title = stringResource(R.string.tools_books_title),
                subtitle = stringResource(R.string.tools_books_description),
                onClick = onOpenBooks,
            )
        }

        item { MoreSectionHeader(stringResource(R.string.more_section_settings)) }
        item {
            MoreActionCard(
                icon = Icons.Rounded.Palette,
                title = stringResource(R.string.title_settings),
                subtitle = stringResource(R.string.more_appearance_hint),
                onClick = onOpenSettings,
            )
        }
        item {
            LanguageCard(
                current = savedLanguage(context),
                onSelect = { lang ->
                    saveLanguage(context, lang)
                    context.findActivity()?.recreate()
                },
            )
        }
        item {
            MoreToggleCard(
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.more_notifications),
                subtitle = stringResource(R.string.more_notifications_hint),
                checked = state.remindersEnabled,
                onCheckedChange = { next -> toggleReminders(next) },
            )
        }
        item {
            MoreActionCard(
                icon = Icons.Rounded.CalendarMonth,
                title = stringResource(R.string.more_export_ics),
                subtitle = stringResource(R.string.more_export_ics_hint),
                onClick = { icsLauncher.launch("clasp-schedule.ics") },
            )
        }
        item {
            MoreActionCard(
                icon = Icons.Rounded.Description,
                title = stringResource(R.string.more_export_json),
                subtitle = stringResource(R.string.more_export_json_hint),
                onClick = { jsonLauncher.launch("clasp-data.json") },
            )
        }
        item {
            MoreActionCard(
                icon = Icons.Rounded.DeleteOutline,
                title = stringResource(R.string.more_reset),
                subtitle = stringResource(R.string.more_reset_hint),
                onClick = { showResetDialog = true },
                danger = true,
            )
        }

        item { MoreSectionHeader(stringResource(R.string.more_section_about)) }
        item {
            MoreActionCard(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.title_about),
                subtitle = stringResource(
                    R.string.about_version,
                    AppMetadata.VERSION_NAME,
                    AppMetadata.VERSION_CODE,
                ),
                onClick = onOpenAbout,
            )
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(AppMetadata.APP_NAME, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.developer_credit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    AppMetadata.DEVELOPER_GITHUB_URL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        item {
            OutlinedButton(
                onClick = { vm.logout(onLoggedOut) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.more_logout))
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }

    if (showEditProfile) {
        ProfileEditDialog(
            profile = state.profile,
            onDismiss = { showEditProfile = false },
            onSave = { name, school, className ->
                vm.updateProfile(name, school, className)
                showEditProfile = false
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.more_reset_title)) },
            text = { Text(stringResource(R.string.more_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        scope.launch {
                            vm.resetLocalData()
                            Toast.makeText(
                                context,
                                context.getString(R.string.more_reset_done),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.more_reset_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: LocalProfile,
    onPickAvatar: () -> Unit,
    onEdit: () -> Unit,
) {
    val schoolClass = when {
        profile.schoolNumber.isNotBlank() && profile.className.isNotBlank() ->
            stringResource(R.string.more_school_class_format, profile.schoolNumber, profile.className)
        profile.schoolNumber.isNotBlank() ->
            stringResource(R.string.more_school_only_format, profile.schoolNumber)
        profile.className.isNotBlank() ->
            stringResource(R.string.more_class_only_format, profile.className)
        else -> stringResource(R.string.more_school_class_unset)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(ClaspColors.PrimaryContainer)
                    .clickable(onClick = onPickAvatar),
                contentAlignment = Alignment.Center,
            ) {
                if (profile.avatarUri.isNullOrBlank()) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = stringResource(R.string.home_avatar_cd),
                        tint = ClaspColors.OnPrimaryContainer,
                    )
                } else {
                    AsyncImage(
                        model = profile.avatarUri,
                        contentDescription = stringResource(R.string.home_avatar_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = schoolClass,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.more_edit_profile),
                )
            }
        }
    }
}

@Composable
private fun MoreSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun MoreActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MoreToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun LanguageCard(current: String, onSelect: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpressiveCapsule(
                text = stringResource(R.string.lang_ru),
                selected = current == "ru",
                onClick = { onSelect("ru") },
            )
            ExpressiveCapsule(
                text = stringResource(R.string.lang_kk),
                selected = current == "kk",
                onClick = { onSelect("kk") },
            )
        }
    }
}

@Composable
private fun ProfileEditDialog(
    profile: LocalProfile,
    onDismiss: () -> Unit,
    onSave: (name: String, school: String, className: String) -> Unit,
) {
    var name by remember { mutableStateOf(profile.name) }
    var school by remember { mutableStateOf(profile.schoolNumber) }
    var className by remember { mutableStateOf(profile.className) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.more_edit_profile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.more_profile_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = school,
                    onValueChange = { school = it },
                    label = { Text(stringResource(R.string.more_profile_school)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text(stringResource(R.string.more_profile_class)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, school, className) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private suspend fun writeText(context: Context, uri: Uri, text: String) {
    withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("No output stream for $uri")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }
}
