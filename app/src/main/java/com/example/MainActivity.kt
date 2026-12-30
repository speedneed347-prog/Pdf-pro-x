package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.IncomingIntentPayload
import com.example.ui.SmartPdfApp
import com.example.ui.theme.SmartPdfProTheme
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

private class LocalizedContextWrapper(
    base: Context,
    private val localized: Context
) : ContextWrapper(base) {
    override fun getResources(): Resources = localized.resources
    override fun getAssets(): AssetManager = localized.assets
}

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer
    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = (application as SmartPdfApplication).container
        mainViewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(container)
        )[MainViewModel::class.java]

        parseIncomingIntent(intent)

        setContent {
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            val isBengali = prefs.languageCode == "bn"
            val baseContext = LocalContext.current
            val localizedConfigContext = remember(baseContext, prefs.languageCode) {
                val locale = Locale.forLanguageTag(prefs.languageCode)
                val cfg = Configuration(baseContext.resources.configuration)
                cfg.setLocale(locale)
                baseContext.createConfigurationContext(cfg)
            }
            val wrappedContext = remember(baseContext, localizedConfigContext) {
                LocalizedContextWrapper(baseContext, localizedConfigContext)
            }

            CompositionLocalProvider(
                LocalContext provides wrappedContext,
                LocalConfiguration provides localizedConfigContext.resources.configuration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity
            ) {
                SmartPdfProTheme(
                    themeMode = prefs.themeMode,
                    isBengali = isBengali
                ) {
                    SmartPdfApp(
                        container = container,
                        mainViewModel = mainViewModel,
                        onReturnPickerResult = { uri ->
                            val resultIntent = Intent().apply {
                                data = uri
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            setResult(Activity.RESULT_OK, resultIntent)
                            finish()
                        },
                        onFinishPicker = { finish() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingIntent(intent)
    }

    private fun parseIncomingIntent(intent: Intent?) {
        intent ?: return
        val action = intent.action ?: return
        val type = intent.type.orEmpty()

        when (action) {
            Intent.ACTION_GET_CONTENT -> {
                mainViewModel.setPendingIntent(IncomingIntentPayload(isPickerMode = true))
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) {
                    mainViewModel.setPendingIntent(IncomingIntentPayload(pdfUri = uri))
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = getParcelableUri(intent, Intent.EXTRA_STREAM)
                if (streamUri != null) {
                    if (type.startsWith("image/")) {
                        mainViewModel.setPendingIntent(IncomingIntentPayload(imageUris = listOf(streamUri)))
                    } else {
                        mainViewModel.setPendingIntent(IncomingIntentPayload(pdfUri = streamUri))
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = getParcelableUriList(intent, Intent.EXTRA_STREAM)
                if (uris.isNotEmpty()) {
                    mainViewModel.setPendingIntent(IncomingIntentPayload(imageUris = uris))
                }
            }
        }
    }

    private fun getParcelableUri(intent: Intent, key: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }
    }

    private fun getParcelableUriList(intent: Intent, key: String): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }
    }
}
