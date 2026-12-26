package com.musicbox.app.car.screens

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.annotation.OptIn
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.R
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.media.MediaPlaybackManager
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import com.musicbox.app.AppContainer
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.car.CarButtons
import com.musicbox.app.car.runCarMediaSession
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The screens of MusicBox in Android Auto, made of its templates. They exist to have a button on each song. */
class CarScreensService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(this).addAllowedHosts(R.array.hosts_allowlist_sample).build()
        }

    override fun onCreateSession(sessionInfo: SessionInfo): Session = CarSession()
}

private class CarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        val container = (carContext.applicationContext as MusicBoxApplication).container
        lifecycleScope.launch {
            container.player.connectSession()
            showInPlayer(container)
        }
        val home = HomeScreen(carContext, container)
        if (intent.action != SHOW_PLAYER && !container.player.state.value.isPlaying) return home
        carContext.getCarService(ScreenManager::class.java).push(home)
        return PlayerScreen(carContext, container)
    }

    /** The player screen shows what a media session says. */
    @OptIn(UnstableApi::class)
    private suspend fun showInPlayer(container: AppContainer) = runCarMediaSession(
        context = carContext.applicationContext,
        container = container,
        player = container.carPlayer,
        buttons = container.player.state.map(CarButtons::forState),
        onReady = { carContext.getCarService(MediaPlaybackManager::class.java).registerMediaPlaybackToken(it) },
    )

    /** The small player of Android Auto was touched. */
    override fun onNewIntent(intent: Intent) {
        if (intent.action == SHOW_PLAYER) carContext.showPlayer()
    }

    private companion object {
        const val SHOW_PLAYER = "androidx.car.app.media.action.SHOW_MEDIA_PLAYBACK"
    }
}

internal fun CarContext.showPlayer() {
    val screens = getCarService(ScreenManager::class.java)
    if (screens.top !is PlayerScreen) screens.push(PlayerScreen(this, (applicationContext as MusicBoxApplication).container))
}
