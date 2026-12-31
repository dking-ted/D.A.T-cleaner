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
import com.dat.cleaner.cleaning.ShizukuState
import com.dat.cleaner.notification.Notifier
import com.dat.cleaner.ui.AppScreen
import com.dat.cleaner.ui.Blue

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Color.White, surface = Color.White)) {
                AppScreen(
                    model = model,
                    onShizuku = { handleShizuku() },
                    onNotificationSettings = {
                        open(
                            this,
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                        )
                    },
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

    /** Tapping a high cache notification opens the Clear screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.getBooleanExtra(Notifier.EXTRA_OPEN_CLEAN, false)) model.setOpenClean(true)
    }

    private fun handleShizuku() {
        val app = "moe.shizuku.privileged.api"
        when (model.state.value.shizuku) {
            ShizukuState.NEEDS_PERMISSION -> model.requestShizuku()
            ShizukuState.NOT_INSTALLED ->
                open(this, Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            else -> packageManager.getLaunchIntentForPackage(app)?.let { open(this, it) }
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
