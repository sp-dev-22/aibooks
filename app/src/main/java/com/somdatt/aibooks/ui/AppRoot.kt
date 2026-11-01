package com.somdatt.aibooks.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.somdatt.aibooks.R
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.home.HomeScreen
import com.somdatt.aibooks.ui.library.LibraryScreen
import com.somdatt.aibooks.ui.nav.Routes
import com.somdatt.aibooks.ui.reader.ReaderScreen
import com.somdatt.aibooks.ui.settings.SettingsScreen
import com.somdatt.aibooks.ui.studio.ChapterEditorScreen
import com.somdatt.aibooks.ui.studio.StudioScreen

private data class Tab(val route: String, val labelRes: Int, val icon: ImageVector)

@Composable
fun AppRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route

    val tabs = listOf(
        Tab(Routes.HOME, R.string.tab_home, Icons.Filled.AutoAwesome),
        Tab(Routes.LIBRARY, R.string.tab_library, Icons.Filled.CollectionsBookmark),
        Tab(Routes.SETTINGS, R.string.tab_settings, Icons.Filled.Settings),
    )
    val showBar = tabs.any { it.route == route }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                if (route != tab.route) {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.HOME) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    container = container,
                    onOpenBook = { navController.navigate(Routes.reader(it)) },
                    onOpenChat = { navController.navigate(Routes.studio(it)) },
                    onNewBook = { navController.navigate(Routes.studio(it)) },
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    container = container,
                    onOpenBook = { navController.navigate(Routes.reader(it)) },
                    onOpenChat = { navController.navigate(Routes.studio(it)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(container)
            }
            composable(
                route = Routes.STUDIO,
                arguments = listOf(navArgument("bookId") { type = NavType.LongType }),
            ) { entry ->
                val bookId = entry.arguments?.getLong("bookId") ?: 0L
                StudioScreen(
                    container = container,
                    bookId = bookId,
                    onBack = { navController.popBackStack() },
                    onEditChapter = { navController.navigate(Routes.editor(bookId)) },
                )
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(
                    navArgument("bookId") { type = NavType.LongType },
                    navArgument("chapterId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { entry ->
                val bookId = entry.arguments?.getLong("bookId") ?: 0L
                val chapterId = entry.arguments?.getLong("chapterId") ?: -1L
                ChapterEditorScreen(
                    container = container,
                    bookId = bookId,
                    chapterId = chapterId.takeIf { it > 0L },
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.READER,
                arguments = listOf(navArgument("bookId") { type = NavType.LongType }),
            ) { entry ->
                val bookId = entry.arguments?.getLong("bookId") ?: 0L
                ReaderScreen(
                    container = container,
                    bookId = bookId,
                    onBack = { navController.popBackStack() },
                    onEditChapter = { chapterId ->
                        navController.navigate(Routes.editor(bookId, chapterId))
                    },
                )
            }
        }
    }
}
