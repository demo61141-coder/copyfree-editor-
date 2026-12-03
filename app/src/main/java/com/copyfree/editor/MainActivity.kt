package com.copyfree.editor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.copyfree.editor.model.EditorViewModel
import com.copyfree.editor.ui.AutoEditScreen
import com.copyfree.editor.ui.HomeScreen
import com.copyfree.editor.ui.ManualEditorScreen
import com.copyfree.editor.ui.theme.CopyFreeTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* অনুমতি না দিলে সংশ্লিষ্ট বোতামে জানানো হয় */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPermissionsIfNeeded()
        setContent {
            CopyFreeTheme {
                val vm: EditorViewModel = viewModel()
                val toast by vm.toast.collectAsState()
                toast?.let {
                    Toast.makeText(this, it, Toast.LENGTH_SHORT).show()
                    vm.toastShown()
                }
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            onAuto = { nav.navigate("auto") },
                            onManual = { nav.navigate("manual") },
                        )
                    }
                    composable("auto") { AutoEditScreen(vm) { nav.popBackStack() } }
                    composable("manual") { ManualEditorScreen(vm) { nav.popBackStack() } }
                }
            }
        }
    }

    private fun requestPermissionsIfNeeded() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.READ_MEDIA_VIDEO
            perms += Manifest.permission.READ_MEDIA_AUDIO
            perms += Manifest.permission.READ_MEDIA_IMAGES
            perms += Manifest.permission.POST_NOTIFICATIONS
        } else {
            perms += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }
}
