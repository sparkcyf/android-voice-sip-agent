package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler

internal const val REPO_URL = "https://github.com/sparkcyf/android-voice-sip-agent"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val version = remember { versionText(context) }
    val uriHandler = LocalUriHandler.current
    Scaffold(topBar = {
        TopAppBar(title = { Text("About") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            ListItem(headlineContent = { Text("Voice SIP Agent") }, supportingContent = { Text("Version $version") })
            ListItem(
                headlineContent = { Text("Source code") },
                supportingContent = {
                    Text(REPO_URL.removePrefix("https://"), color = MaterialTheme.colorScheme.primary)
                },
                // No browser installed: nothing to open, but never crash the gateway UI.
                modifier = Modifier.clickable { runCatching { uriHandler.openUri(REPO_URL) } },
            )
            ListItem(headlineContent = { Text("License") }, supportingContent = { Text("GNU GPL v2 or later") })
        }
    }
}

private fun versionText(context: Context): String {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    else @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
    val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    return "${info.versionName} (${info.longVersionCode})" + if (debug) " debug" else ""
}
