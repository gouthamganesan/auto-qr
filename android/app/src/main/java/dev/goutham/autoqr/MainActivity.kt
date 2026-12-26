package dev.goutham.autoqr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat

class MainActivity : ComponentActivity() {
    private val model by viewModels<QrViewModel>()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Languages.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        // Starting the activity again is what makes every word, and Urdu's right-to-left layout, switch over.
        setContent { AutoQrTheme { App(model) { model.speak(it); recreate() } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        // Only pictures handed over by another app, never a file path that could point back into this one.
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?.takeIf { it.scheme == "content" && it.authority != "$packageName.files" }?.let(model::read)
    }
}

@Composable
private fun App(model: QrViewModel, speak: (Language) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::read) }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        when (val screen = model.screen) {
            Screen.Language -> LanguageScreen(model, speak)
            Screen.Start -> if (model.hasSaved) ChoosePicture(model, pick) else Welcome(model, pick)
            is Screen.Confirm -> Confirm(model, screen.qr, pick)
            is Screen.Ready -> Ready(model, screen.qr)
        }
    }
}
