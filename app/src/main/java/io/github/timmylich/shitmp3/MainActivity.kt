package io.github.timmylich.shitmp3

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.lib.AUDIO_PERMISSION
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.lib.scanFolder
import io.github.timmylich.shitmp3.media.Playback
import io.github.timmylich.shitmp3.ui.AppBackground
import io.github.timmylich.shitmp3.ui.AppTheme
import io.github.timmylich.shitmp3.ui.DonationPrompt
import io.github.timmylich.shitmp3.ui.EditScreen
import io.github.timmylich.shitmp3.ui.Glass
import io.github.timmylich.shitmp3.ui.Overlay
import io.github.timmylich.shitmp3.ui.PlaylistAddScreen
import io.github.timmylich.shitmp3.ui.QueueSheet
import io.github.timmylich.shitmp3.ui.MenuLayer
import io.github.timmylich.shitmp3.ui.AlertLayer
import io.github.timmylich.shitmp3.ui.LibraryScreen
import io.github.timmylich.shitmp3.ui.LocalBottomPad
import io.github.timmylich.shitmp3.ui.MiniPlayer
import io.github.timmylich.shitmp3.ui.Nav
import io.github.timmylich.shitmp3.ui.OnlineScreen
import io.github.timmylich.shitmp3.ui.PlayerSheet
import io.github.timmylich.shitmp3.ui.PlaylistScreen
import io.github.timmylich.shitmp3.ui.PlaylistsScreen
import io.github.timmylich.shitmp3.ui.Route
import io.github.timmylich.shitmp3.ui.SettingsScreen
import io.github.timmylich.shitmp3.ui.Shared
import io.github.timmylich.shitmp3.ui.SupportScreen
import io.github.timmylich.shitmp3.ui.TabBar
import kotlinx.coroutines.launch

class App : Application() {
  val loaded = com.google.common.util.concurrent.SettableFuture.create<Unit>()

  override fun onCreate() {
    super.onCreate()
    appScope.launch {
      Store.load(this@App)
      I18n.lang = I18n.resolve(Store.data.settings.language)
      loaded.set(Unit)
    }
  }
}

private val TABS get() = listOf(
  tr("Библиотека") to Icons.Rounded.LibraryMusic,
  tr("Плейлисты") to Icons.AutoMirrored.Rounded.QueueMusic,
  tr("Онлайн") to Icons.Rounded.CloudDownload,
  tr("Настройки") to Icons.Rounded.Settings,
)

/** What the main area shows; [depth] tells push from pop for the transition. Tabs themselves live in a pager. */
private data class Screen(val route: Route?, val depth: Int)

/** The four tabs side by side: swipe sideways to switch, the tab bar scrolls the pager too. */
@Composable
private fun TabsPager() {
  val pager = rememberPagerState(initialPage = Nav.tab) { TABS.size }
  LaunchedEffect(Nav.tab) { if (pager.currentPage != Nav.tab) pager.animateScrollToPage(Nav.tab) }
  LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { Nav.tab = it } }
  HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
    when (page) {
      0 -> LibraryScreen()
      1 -> PlaylistsScreen()
      2 -> OnlineScreen()
      else -> SettingsScreen()
    }
  }
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) handleShare(intent)
    setContent {
      if (!Store.ready) return@setContent
      AppTheme {
        val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { rescan() }
        LaunchedEffect(Unit) {
          Store.touchUsage()
          perms.launch(listOfNotNull(AUDIO_PERMISSION, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null).toTypedArray())
        }
        BackHandler(Nav.stack.isNotEmpty()) { Nav.pop() }
        val haze = remember { HazeState() }
        var barPx by remember { mutableIntStateOf(0) }
        val barH = with(LocalDensity.current) { barPx.toDp() }
        // Overlays (player, dialogs) live outside any Scaffold, so set white content colour for everything.
        CompositionLocalProvider(LocalContentColor provides Color.White, LocalBottomPad provides barH) {
          Box(Modifier.fillMaxSize()) {
           Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
              AppBackground()
              AnimatedContent(
                Screen(Nav.stack.lastOrNull(), Nav.stack.size),
                Modifier.fillMaxSize().statusBarsPadding(),
                transitionSpec = {
                  when {
                    targetState.depth > initialState.depth -> (slideInHorizontally(tween(320)) { it } + fadeIn()) togetherWith (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut())
                    targetState.depth < initialState.depth -> (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally(tween(320)) { it } + fadeOut())
                    else -> (fadeIn(tween(220, 60)) + scaleIn(tween(220, 60), initialScale = 0.96f)) togetherWith fadeOut(tween(100))
                  }
                },
                label = "screen",
              ) { sc ->
                when (val r = sc.route) {
                  is Route.Edit -> EditScreen(r.id)
                  is Route.PlaylistView -> PlaylistScreen(r.id)
                  Route.Support -> SupportScreen()
                  is Route.PlaylistAdd -> PlaylistAddScreen(r.id)
                  is Route.Group -> io.github.timmylich.shitmp3.ui.GroupScreen(r.kind, r.name)
                  is Route.Smart -> io.github.timmylich.shitmp3.ui.SmartScreen(r.kind)
                  null -> TabsPager()
                }
              }
            }
            // Floating glass mini player over a frosted tab bar, both blurring the content behind, as on iOS.
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barPx = it.height }) {
              MiniPlayer(haze)
              Column(Modifier.fillMaxWidth().hazeEffect(haze, Glass)) {
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.12f)))
                TabBar(TABS, if (Nav.stack.isEmpty()) Nav.tab else -1) { Nav.stack.clear(); Nav.tab = it }
              }
            }
            Box(Modifier.fillMaxSize().hazeSource(haze, zIndex = 1f)) {
              PlayerSheet()
              QueueSheet()
            }
            MenuLayer(haze)
            AlertLayer(haze)
           }
            Overlay.content?.invoke()
            DonationPrompt()
          }
        }
      }
    }
  }

  override fun onDestroy() {
    Overlay.hide()
    if (!isChangingConfigurations) Playback.disconnect()
    super.onDestroy()
  }

  override fun onResume() {
    super.onResume()
    Playback.connect(this)
    rescan()
  }

  private fun rescan() {
    if (Store.ready) appScope.launch { scanFolder(applicationContext) }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleShare(intent)
  }

  /** A link shared from YouTube / VK / SoundCloud opens the downloader with it. */
  private fun handleShare(intent: Intent?) {
    if (intent?.action != Intent.ACTION_SEND) return
    val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
    Shared.text = Regex("""https?://\S+""").find(text)?.value ?: text
    Nav.stack.clear()
    Nav.player = false
    Nav.tab = 2
  }
}
