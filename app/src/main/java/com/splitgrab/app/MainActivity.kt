package com.splitgrab.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.splitgrab.app.ui.navigation.SplitGrabNavHost
import com.splitgrab.app.ui.theme.SplitGrabTheme

class MainActivity : ComponentActivity() {

    private var incomingSharedImages by mutableStateOf<Pair<Long, List<Uri>>?>(null)
    private var shareSequence = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)

        val container = (application as SplitGrabApp).container
        setContent {
            SplitGrabTheme {
                SplitGrabNavHost(
                    container = container,
                    sharedImages = incomingSharedImages,
                    onConsumeSharedImages = { incomingSharedImages = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.type?.startsWith("image/") != true) return

        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val list: List<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty().take(AppContainer.MAX_SCREENSHOTS)
            }

            else -> emptyList()
        }

        if (uris.isNotEmpty()) {
            shareSequence += 1L
            incomingSharedImages = shareSequence to uris
        }
    }
}
