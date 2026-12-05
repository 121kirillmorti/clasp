/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Navigation graph with animated tab switching. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.kirillmorti.bilimclass.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import com.github.kirillmorti.bilimclass.presentation.about.AboutScreen
import com.github.kirillmorti.bilimclass.presentation.analytics.AnalyticsScreen
import com.github.kirillmorti.bilimclass.presentation.auth.AuthScreen
import com.github.kirillmorti.bilimclass.presentation.growth.GrowthScreen
import com.github.kirillmorti.bilimclass.presentation.home.HomeScreen
import com.github.kirillmorti.bilimclass.presentation.more.MoreScreen
import com.github.kirillmorti.bilimclass.presentation.schedule.ScheduleScreen
import com.github.kirillmorti.bilimclass.presentation.settings.SettingsScreen
import com.github.kirillmorti.bilimclass.presentation.subjectdetail.SubjectDetailScreen
import com.github.kirillmorti.bilimclass.presentation.subjects.SubjectsScreen
import com.github.kirillmorti.bilimclass.presentation.ocr.OcrScreen
import com.github.kirillmorti.bilimclass.presentation.ocr.OCR_SOURCE_PDF
import com.github.kirillmorti.bilimclass.presentation.books.BooksScreen
import com.github.kirillmorti.bilimclass.presentation.books.BooksLibraryScreen
import com.github.kirillmorti.bilimclass.presentation.books.PdfReaderScreen

private data class Tab(val route: String, val titleRes: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", R.string.tab_home, Icons.Rounded.Home),
    Tab("schedule", R.string.tab_schedule, Icons.Rounded.CalendarMonth),
    Tab("subjects", R.string.tab_subjects, Icons.Rounded.School),
    Tab("analytics", R.string.tab_analytics, Icons.Rounded.BarChart),
    Tab("growth", R.string.tab_growth, Icons.AutoMirrored.Rounded.TrendingUp),
    Tab("more", R.string.tab_more, Icons.Rounded.MoreHoriz),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScaffold(
    navController: NavHostController,
    titleRes: Int,
    showTopBar: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    var currentRoute by remember { mutableStateOf(navController.currentBackStackEntry?.destination?.route) }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val isTab = tabs.any { it.route == route }

    Scaffold(
        topBar = {
            if (showTopBar && !isTab) {
                TopAppBar(
                    title = { Text(stringResource(titleRes), fontWeight = FontWeight.Medium) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (isTab) {
                BilimNavBar(
                    tabs = tabs,
                    current = route,
                    onSelect = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding -> content(padding) }
}

@Composable
private fun BilimNavBar(
    tabs: List<Tab>,
    current: String?,
    onSelect: (Tab) -> Unit,
) {
    SurfaceNavBar {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(min = 72.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = current == tab.route
                val interaction = remember { MutableInteractionSource() }
                val iconTint = if (selected) MaterialTheme.colorScheme.onPrimary else ClaspColors.TextMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(interactionSource = interaction, indication = null) { onSelect(tab) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 64.dp)
                            .fillMaxWidth(0.85f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = stringResource(tab.titleRes),
                            tint = iconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(tab.titleRes),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (selected) MaterialTheme.colorScheme.primary else ClaspColors.TextMuted,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SurfaceNavBar(content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        content()
    }
}

@Composable
fun AppNavHost(factory: ViewModelProvider.Factory, session: SessionInfo) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = if (session.loggedIn) "home" else "auth",
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 6 } },
        exitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 6 } },
        popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { -it / 6 } },
        popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 6 } },
    ) {
        composable("auth") {
            AuthScreen(
                factory = factory,
                onSuccess = {
                    navController.navigate("home") { popUpTo("auth") { inclusive = true } }
                },
            )
        }
        composable("home") {
            AppScaffold(navController, R.string.tab_home) { padding ->
                HomeScreen(
                    factory = factory,
                    modifier = Modifier.padding(padding),
                    onOpenSchedule = {
                        navController.navigate("schedule") {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenGrowth = {
                        navController.navigate("growth") {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        }
        composable("schedule") {
            AppScaffold(navController, R.string.title_schedule) { padding ->
                ScheduleScreen(factory, Modifier.padding(padding))
            }
        }
        composable("subjects") {
            AppScaffold(navController, R.string.title_subjects) { padding ->
                SubjectsScreen(factory, onSubjectClick = { id -> navController.navigate("subject/$id") }, modifier = Modifier.padding(padding))
            }
        }
        composable("subject/{subjectId}") { backStack ->
            val id = backStack.arguments?.getString("subjectId").orEmpty()
            SubjectDetailScreen(factory = factory, subjectId = id, onBack = { navController.popBackStack() }, modifier = Modifier.fillMaxSize())
        }
        composable("analytics") {
            AppScaffold(navController, R.string.title_analytics) { padding ->
                AnalyticsScreen(factory, Modifier.padding(padding))
            }
        }
        composable("growth") {
            AppScaffold(navController, R.string.title_growth) { padding ->
                GrowthScreen(factory, Modifier.padding(padding))
            }
        }
        composable("more") {
            AppScaffold(navController, R.string.tab_more) { padding ->
                MoreScreen(
                    factory = factory,
                    modifier = Modifier.padding(padding),
                    onOpenOcr = { navController.navigate("ocr") },
                    onOpenBooks = { navController.navigate("books") },
                    onOpenLibrary = { navController.navigate("books_library") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenAbout = { navController.navigate("about") },
                    onLoggedOut = {
                        navController.navigate("auth") {
                            popUpTo("home") { inclusive = true }
                        }
                    },
                )
            }
        }
        composable("ocr") {
            AppScaffold(navController, R.string.title_ocr, showTopBar = true) { padding ->
                OcrScreen(modifier = Modifier.padding(padding))
            }
        }
        // PDF → OCR: страница отрендерена в файл кэша и распознаётся автоматически.
        composable(
            route = "ocr?path={path}&page={page}",
            arguments = listOf(
                navArgument("path") { type = NavType.StringType },
                navArgument("page") { type = NavType.IntType; defaultValue = 1 },
            ),
        ) { backStack ->
            val path = backStack.arguments?.getString("path")
            val page = backStack.arguments?.getInt("page") ?: 1
            AppScaffold(navController, R.string.title_ocr, showTopBar = true) { padding ->
                OcrScreen(
                    modifier = Modifier.padding(padding),
                    imagePath = path,
                    page = page,
                    source = OCR_SOURCE_PDF,
                )
            }
        }
        composable("books") {
            AppScaffold(navController, R.string.title_books, showTopBar = true) { padding ->
                BooksScreen(Modifier.padding(padding))
            }
        }
        composable("books_library") {
            AppScaffold(navController, R.string.title_books_library, showTopBar = true) { padding ->
                BooksLibraryScreen(
                    onOpenBook = { id -> navController.navigate("pdf_reader/$id") },
                    onDownload = { navController.navigate("books") },
                    onRecognizePhoto = { navController.navigate("ocr") },
                    modifier = Modifier.padding(padding),
                )
            }
        }
        composable("pdf_reader/{bookId}") { backStack ->
            val bookId = backStack.arguments?.getString("bookId").orEmpty()
            PdfReaderScreen(
                bookId = bookId,
                onBack = { navController.popBackStack() },
                onRecognize = { path, page ->
                    navController.navigate("ocr?path=${Uri.encode(path)}&page=$page")
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable("about") {
            AppScaffold(navController, R.string.title_about, showTopBar = true) { padding ->
                AboutScreen(Modifier.padding(padding))
            }
        }
        composable("settings") {
            AppScaffold(navController, R.string.title_settings, showTopBar = true) { padding ->
                SettingsScreen(
                    factory = factory,
                    modifier = Modifier.padding(padding),
                    onLoggedOut = {
                        navController.navigate("auth") { popUpTo("home") { inclusive = true } }
                    },
                )
            }
        }
    }
}