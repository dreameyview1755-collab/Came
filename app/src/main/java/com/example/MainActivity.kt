package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppScreen
import com.example.ui.CameraViewModel
import com.example.ui.components.PermissionGateView
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SharpScanTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: CameraViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        Locale.setDefault(Locale.ENGLISH)
        val config = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val camGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.setPermissions(camGranted, micGranted)

        setContent {
            SharpScanTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                val permLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val cam = results[Manifest.permission.CAMERA] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    val mic = results[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    viewModel.setPermissions(cam, mic)
                }

                LaunchedEffect(Unit) {
                    if (!state.hasCameraPermission) {
                        permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    }
                }

                if (!state.hasCameraPermission) {
                    PermissionGateView(
                        onRequestPermission = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        },
                        onOpenSettings = {
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", packageName, null)
                                }
                            )
                        }
                    )
                } else {
                    when (state.screen) {
                        AppScreen.CAMERA -> CameraScreen(state = state, viewModel = viewModel)
                        AppScreen.SETTINGS -> SettingsScreen(state = state, viewModel = viewModel)
                        AppScreen.GALLERY -> GalleryScreen(state = state, viewModel = viewModel)
                        AppScreen.DIAGNOSTICS -> DiagnosticsScreen(state = state, viewModel = viewModel)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onLifecycleResume()
    }

    override fun onPause() {
        viewModel.onLifecyclePause()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.screen == AppScreen.CAMERA && state.hasCameraPermission && state.settings.volumeShutter) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                viewModel.onShutterPressed()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
