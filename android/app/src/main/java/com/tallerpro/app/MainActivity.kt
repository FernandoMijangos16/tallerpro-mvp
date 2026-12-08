package com.tallerpro.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.tallerpro.app.data.push.EXTRA_ROUTE
import com.tallerpro.app.presentation.navigation.RootScreen
import com.tallerpro.app.presentation.navigation.RootViewModel
import com.tallerpro.app.presentation.theme.TallerProTheme
import dagger.hilt.android.AndroidEntryPoint

/** Única Activity. No tiene lógica: entrega la ruta de la notificación (si la hay) y pinta la raíz. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val root: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) root.onNotificationRoute(intent.getStringExtra(EXTRA_ROUTE))
        setContent { TallerProTheme { RootScreen(root) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        root.onNotificationRoute(intent.getStringExtra(EXTRA_ROUTE))
    }
}
