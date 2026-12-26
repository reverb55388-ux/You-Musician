package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.network.spotify.SpotifyAuthManager
import com.example.ui.YouMusicianRoot
import com.example.ui.YouMusicianViewModel
import com.example.ui.theme.YouMusicianTheme

class MainActivity : ComponentActivity() {

    private val viewModel: YouMusicianViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthRedirect(intent)
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            YouMusicianTheme(themeMode = uiState.preferences.themeMode) {
                YouMusicianRoot(uiState = uiState, viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthRedirect(intent)
    }

    private fun handleOAuthRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == SpotifyAuthManager.REDIRECT_SCHEME &&
            data.host == SpotifyAuthManager.REDIRECT_HOST
        ) {
            viewModel.handleSpotifyRedirect(data)
        }
    }

    fun enterVideoPictureInPicture(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }.getOrDefault(false)
        }
        return false
    }
}
