package com.dcm.jarvis

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.navigation.JarvisApp
import com.dcm.jarvis.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (intent?.getBooleanExtra(EXTRA_TURN_SCREEN_ON, false) == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setTurnScreenOn(true)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setContent {
            JarvisTheme {
                val state by viewModel.state.collectAsState()
                JarvisApp(viewModel = viewModel, state = state)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as JarvisApplication).container.engine.refreshConnectivity()
    }

    companion object {
        const val EXTRA_TURN_SCREEN_ON = "com.dcm.jarvis.extra.TURN_SCREEN_ON"
    }
}
