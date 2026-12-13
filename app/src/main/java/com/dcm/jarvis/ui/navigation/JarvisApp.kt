package com.dcm.jarvis.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dcm.jarvis.domain.assistant.AssistantUiState
import com.dcm.jarvis.domain.assistant.UiEvent
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.screens.CameraScreen
import com.dcm.jarvis.ui.screens.ChatScreen
import com.dcm.jarvis.ui.screens.HomeScreen
import com.dcm.jarvis.ui.screens.LocationScreen
import com.dcm.jarvis.ui.screens.PermissionsScreen
import com.dcm.jarvis.ui.screens.SettingsScreen
import com.dcm.jarvis.ui.screens.SideRail
import com.dcm.jarvis.ui.screens.SplashScreen
import com.dcm.jarvis.ui.screens.VoiceScreen
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Spacing

object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val CHAT = "chat"
    const val CAMERA = "camera"
    const val LOCATION = "location"
    const val VOICE = "voice"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"
}

@Composable
fun JarvisApp(viewModel: JarvisViewModel, state: AssistantUiState) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.OpenRoute -> nav.navigate(event.route)
                is UiEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(JarvisPalette.Background)
    ) {
        NavHost(navController = nav, startDestination = Routes.SPLASH) {
            composable(Routes.SPLASH) {
                SplashScreen(viewModel) {
                    nav.navigate(Routes.HOME) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            }
            composable(Routes.HOME) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(viewModel) { route -> nav.handle(route, viewModel) }
                    SideRail(
                        activeRoute = "listen",
                        onNavigate = { nav.handle(it, viewModel) },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    )
                }
            }
            composable(Routes.CHAT) { ChatScreen(viewModel) { nav.popBackStack() } }
            composable(Routes.CAMERA) {
                CameraScreen(
                    vm = viewModel,
                    onBack = { nav.popBackStack() },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) }
                )
            }
            composable(Routes.LOCATION) { LocationScreen(viewModel) { nav.popBackStack() } }
            composable(Routes.VOICE) { VoiceScreen(viewModel) { nav.popBackStack() } }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { nav.popBackStack() },
                    onOpenVoice = { nav.navigate(Routes.VOICE) },
                    onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) }
                )
            }
            composable(Routes.PERMISSIONS) { PermissionsScreen(viewModel) { nav.popBackStack() } }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(Spacing.md)
        )

        state.pending?.let { pending ->
            AlertDialog(
                onDismissRequest = { viewModel.confirm(false) },
                containerColor = JarvisPalette.Surface,
                titleContentColor = JarvisPalette.TextPrimary,
                textContentColor = JarvisPalette.TextSecondary,
                title = { Text("Confirmar acción", style = MaterialTheme.typography.headlineMedium) },
                text = { Text(pending.description, style = MaterialTheme.typography.bodyLarge) },
                confirmButton = {
                    TextButton(onClick = { viewModel.confirm(true) }) {
                        Text("Confirmar", color = JarvisPalette.Accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.confirm(false) }) {
                        Text("Cancelar", color = JarvisPalette.TextSecondary)
                    }
                }
            )
        }
    }
}

private fun NavHostController.handle(route: String, vm: JarvisViewModel) {
    when (route) {
        "listen" -> vm.listen()
        else -> navigate(route)
    }
}
