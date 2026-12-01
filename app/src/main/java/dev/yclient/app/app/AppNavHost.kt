package dev.yclient.app.app

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import dev.yclient.app.ui.album.AlbumScreen
import dev.yclient.app.ui.home.HomeScreen
import dev.yclient.app.ui.hotlist.HotlistScreen
import dev.yclient.app.ui.library.LibraryScreen
import dev.yclient.app.ui.library.PlaylistsScreen
import dev.yclient.app.ui.library.PlaylistScreen
import dev.yclient.app.ui.library.RecentScreen
import dev.yclient.app.ui.login.LoginScreen
import dev.yclient.app.ui.artist.ArtistScreen
import dev.yclient.app.core.domain.EArtistSource
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.ui.search.SearchScreen
import dev.yclient.app.ui.search.SearchSource
import dev.yclient.app.ui.search.SourceResultsScreen
import dev.yclient.app.ui.settings.SettingsScreen

/** Граф навигации главного экрана. */
@Composable
fun AppNavHost(navController: NavHostController) {
    val openAlbum: (String) -> Unit = { albumId ->
        if (albumId.isNotBlank()) navController.navigate(AppRoute.album(albumId))
    }
    NavHost(
        navController = navController,
        startDestination = AppRoute.HOME,
        enterTransition = NavTransitions.enter,
        exitTransition = NavTransitions.exit,
        popEnterTransition = NavTransitions.popEnter,
        popExitTransition = NavTransitions.popExit,
    ) {
        composable(AppRoute.HOME) {
            HomeScreen(
                onOpenSettings = { navController.navigate(AppRoute.SETTINGS) },
                onOpenAlbum = openAlbum,
                onOpenAccount = { navController.navigate(AppRoute.ACCOUNT) },
            )
        }
        composable(AppRoute.SEARCH) {
            SearchScreen(
                onOpenAlbum = openAlbum,
                onOpenSource = { source, query -> navController.navigate(AppRoute.searchSource(source.name, query)) },
                onOpenArtist = { navController.navigate(AppRoute.artist(it)) },
            )
        }
        composable(
            route = AppRoute.SEARCH_SOURCE,
            arguments =
                listOf(
                    navArgument(AppRoute.SOURCE_ARG) { type = NavType.StringType },
                    navArgument(AppRoute.QUERY_ARG) { type = NavType.StringType; defaultValue = "" },
                ),
        ) { entry ->
            val source = SearchSource.entries.firstOrNull { it.name == entry.arguments?.getString(AppRoute.SOURCE_ARG) } ?: SearchSource.YANDEX
            SourceResultsScreen(
                source = source,
                query = entry.arguments?.getString(AppRoute.QUERY_ARG).orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenAlbum = openAlbum,
            )
        }
        composable(AppRoute.LIBRARY) {
            LibraryScreen(
                onOpenAlbum = openAlbum,
                onOpenPlaylists = { navController.navigate(AppRoute.PLAYLISTS) },
                onOpenRecent = { navController.navigate(AppRoute.RECENT) },
            )
        }
        composable(AppRoute.PLAYLISTS) {
            PlaylistsScreen(
                onBack = { navController.popBackStack() },
                onOpenPlaylist = { navController.navigate(AppRoute.playlist(it)) },
                onOpenAccount = { navController.navigate(AppRoute.SETTINGS) },
            )
        }
        composable(AppRoute.RECENT) {
            RecentScreen(onBack = { navController.popBackStack() }, onOpenAlbum = openAlbum)
        }
        composable(
            AppRoute.PLAYLIST,
            arguments = listOf(navArgument(AppRoute.PLAYLIST_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            PlaylistScreen(
                playlistId = entry.arguments?.getString(AppRoute.PLAYLIST_ID_ARG).orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenAlbum = openAlbum,
            )
        }
        composable(AppRoute.HOTLIST) { HotlistScreen(onOpenAlbum = openAlbum) }
        composable(AppRoute.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAccount = { navController.navigate(AppRoute.ACCOUNT) },
            )
        }
        composable(AppRoute.ACCOUNT) { LoginScreen(onBack = { navController.popBackStack() }) }
        composable(
            route = AppRoute.ARTIST,
            arguments = listOf(
                navArgument(AppRoute.ARTIST_SOURCE_ARG) { type = NavType.StringType },
                navArgument(AppRoute.ARTIST_ID_ARG) { type = NavType.StringType; defaultValue = "" },
                navArgument(AppRoute.ARTIST_NAME_ARG) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val source = EArtistSource.entries.find { it.name == entry.arguments?.getString(AppRoute.ARTIST_SOURCE_ARG) }
                ?: return@composable
            val reference = SArtist(
                source,
                entry.arguments?.getString(AppRoute.ARTIST_ID_ARG).orEmpty(),
                entry.arguments?.getString(AppRoute.ARTIST_NAME_ARG).orEmpty(),
                null,
            )
            ArtistScreen(reference, onBack = { navController.popBackStack() }, onOpenAlbum = openAlbum)
        }
        composable(
            route = AppRoute.ALBUM,
            arguments = listOf(navArgument(AppRoute.ALBUM_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            AlbumScreen(
                albumId = entry.arguments?.getString(AppRoute.ALBUM_ID_ARG).orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenSearch = { navController.navigate(AppRoute.SEARCH) },
                onOpenAlbum = openAlbum,
            )
        }
    }
}
