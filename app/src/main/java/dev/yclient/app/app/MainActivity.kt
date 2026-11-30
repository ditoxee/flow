package dev.yclient.app.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.core.domain.EArtistSource
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.ui.theme.YClientTheme
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.settings.AndroidUpdateBanner

/** Главный экран доступен без аккаунта Яндекс Музыки. */
class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as YClientApplication).graph
        requestNotificationPermission()
        setContent {
            val settings by graph.settings.collectAsStateWithLifecycle()
            YClientTheme(settings.themeMode) {
                CompositionLocalProvider(LocalAppGraph provides graph) {
                    RootContent()
                }
            }
        }
    }

    // Без разрешения на Android 13+ уведомление плеера не показывается, но музыка играет.
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun RootContent() {
    val graph = LocalAppGraph.current
    val session by graph.session.state.collectAsStateWithLifecycle()
    LaunchedEffect(graph) { graph.checkAndroidUpdate() }
    Box(modifier = Modifier.fillMaxSize().background(YColors.Surface)) {
        if (session != SessionState.Loading) MainScaffold(
            onOpenArtist = { navigator, track ->
                val source = if (YouTubeTrackId.isYouTube(track.id)) EArtistSource.YOUTUBE else EArtistSource.YANDEX
                val name = track.artist.substringBefore(',').trim()
                if (name.isNotEmpty()) navigator.navigate(AppRoute.artist(SArtist(source, "", name, track.coverUrl)))
            },
        )
        AndroidUpdateBanner(Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
}
