/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Navigation graph with animated tab switching. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import com.github.kirillmorti.bilimclass.presentation.settings.BellsScreen
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.github.kirillmorti.bilimclass.presentation.schedule.TimetableScreen
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
import com.github.kirillmorti.bilimclass.presentation.books.OkulykScreen
import com.github.kirillmorti.bilimclass.presentation.books.PdfReaderScreen
import com.github.kirillmorti.bilimclass.presentation.office.ChatsScreen
import com.github.kirillmorti.bilimclass.presentation.office.GradesReportScreen
import com.github.kirillmorti.bilimclass.presentation.office.HomeworkListScreen
import com.github.kirillmorti.bilimclass.presentation.office.NewsScreen
import com.github.kirillmorti.bilimclass.presentation.office.SchoolScreen
import com.github.kirillmorti.bilimclass.presentation.office.SessionsScreen
import com.github.kirillmorti.bilimclass.presentation.site.SiteScreen

internal data class Tab(val route: String, val titleRes: Int, val icon: ImageVector)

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
    // Вкладка узнаётся по своему маршруту, а не по текущему: иначе отступы прыгают во время перехода.
    val owner = LocalLifecycleOwner.current as? NavBackStackEntry
    val isTab = tabs.any { it.route == owner?.destination?.route }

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
            // Само меню одно на все вкладки и лежит поверх NavHost; здесь только место под него.
            if (isTab) Spacer(Modifier.navigationBarsPadding().height(NavBarSpace))
        },
    ) { padding -> content(padding) }
}

@Composable
fun AppNavHost(factory: ViewModelProvider.Factory, session: SessionInfo) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    // Пока меню уезжает, оно должно помнить последнюю вкладку.
    var lastTab by remember { mutableStateOf("home") }
    val onTab = tabs.any { it.route == route }
    if (onTab && route != null) SideEffect { lastTab = route }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppRoutes(navController, factory, session)
        AnimatedVisibility(
            visible = onTab,
            enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(220)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ShapeNavBar(
                tabs = tabs,
                current = if (onTab) route else lastTab,
                onSelect = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo("home") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
    }
}

private val tabRoutes = tabs.map { it.route }.toSet()

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs(): Boolean =
    initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

/** Вкладки сменяются на месте, чтобы двигалась только фигура в меню. */
private val tabEnter = fadeIn(tween(210, delayMillis = 60)) + scaleIn(tween(240, delayMillis = 60), initialScale = 0.985f)
private val tabExit = fadeOut(tween(90))

@Composable
private fun AppRoutes(navController: NavHostController, factory: ViewModelProvider.Factory, session: SessionInfo) {
    NavHost(
        navController = navController,
        startDestination = if (session.loggedIn) "home" else "auth",
        enterTransition = {
            if (betweenTabs()) tabEnter else fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 6 }
        },
        exitTransition = {
            if (betweenTabs()) tabExit else fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 6 }
        },
        popEnterTransition = {
            if (betweenTabs()) tabEnter else fadeIn(tween(220)) + slideInHorizontally(tween(220)) { -it / 6 }
        },
        popExitTransition = {
            if (betweenTabs()) tabExit else fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 6 }
        },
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
                    onOpenRoute = { navController.navigate(it) },
                    onRelogin = {
                        // Иначе страница входа сразу отдаст тот же просроченный токен.
                        WebStorage.getInstance().deleteAllData()
                        CookieManager.getInstance().removeAllCookies {
                            navController.navigate("auth") { popUpTo("home") { inclusive = true } }
                        }
                    },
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
                ScheduleScreen(
                    factory = factory,
                    onOpenTimetable = { navController.navigate("timetable") },
                    onOpenBells = { navController.navigate("bells") },
                    modifier = Modifier.padding(padding),
                )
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
                    onOpenBooks = { navController.navigate("okulyk") },
                    onOpenRoute = { navController.navigate(it) },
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
                    onDownload = { navController.navigate("okulyk") },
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
        composable("bells") {
            AppScaffold(navController, R.string.bells_title) { BellsScreen(Modifier.padding(it)) }
        }
        composable("timetable") {
            AppScaffold(navController, R.string.timetable_title) { TimetableScreen(Modifier.padding(it)) }
        }
        composable("okulyk") {
            AppScaffold(navController, R.string.okulyk_title) { padding ->
                OkulykScreen(
                    onOpenBook = { id -> navController.navigate("pdf_reader/$id") },
                    onOpenBrowser = { navController.navigate("books") },
                    modifier = Modifier.padding(padding),
                )
            }
        }
        val openSite = { navController.navigate("site") }
        composable("site") {
            AppScaffold(navController, R.string.office_site) { padding -> SiteScreen(Modifier.padding(padding)) }
        }
        composable("office_grades") {
            AppScaffold(navController, R.string.office_grades) { GradesReportScreen(openSite, Modifier.padding(it)) }
        }
        composable("office_homework") {
            AppScaffold(navController, R.string.office_homework) { HomeworkListScreen(openSite, Modifier.padding(it)) }
        }
        composable("office_chats") {
            AppScaffold(navController, R.string.office_chats) { ChatsScreen(openSite, Modifier.padding(it)) }
        }
        composable("office_school") {
            AppScaffold(navController, R.string.office_school) { SchoolScreen(openSite, Modifier.padding(it)) }
        }
        composable("office_sessions") {
            AppScaffold(navController, R.string.office_sessions) { SessionsScreen(openSite, Modifier.padding(it)) }
        }
        composable("office_news") {
            AppScaffold(navController, R.string.office_news) { NewsScreen(openSite, Modifier.padding(it)) }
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
                    onOpenBells = { navController.navigate("bells") },
                    modifier = Modifier.padding(padding),
                    onLoggedOut = {
                        navController.navigate("auth") { popUpTo("home") { inclusive = true } }
                    },
                )
            }
        }
    }
}