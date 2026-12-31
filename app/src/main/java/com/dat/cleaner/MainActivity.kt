package com.dat.cleaner

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.storage.StorageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.dat.cleaner.ui.AppScreen
import com.dat.cleaner.ui.Blue

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Color.White, surface = Color.White)) {
                AppScreen(
                    model = model,
                    onGrantAccess = { open(this, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                    onOpenStorage = { open(this, Intent(StorageManager.ACTION_MANAGE_STORAGE)) },
                    onOpenApp = { packageName ->
                        open(
                            this,
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null),
                            ),
                        )
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.onReturn()
    }

    private fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "This device does not offer that screen.", Toast.LENGTH_LONG).show()
        }
    }
}
