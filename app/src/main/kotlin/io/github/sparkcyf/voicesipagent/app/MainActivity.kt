package io.github.sparkcyf.voicesipagent.app

import android.os.Bundle
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import io.github.sparkcyf.voicesipagent.pjsua2.SipTransport
import io.github.sparkcyf.voicesipagent.pjsua2.SrtpPolicy
import io.github.sparkcyf.voicesipagent.pjsua2.TlsCertificates
import io.github.sparkcyf.voicesipagent.privileged.HealthKeys
import io.github.sparkcyf.voicesipagent.privileged.AudioMethod
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.CallAudioStatus
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector
import io.github.sparkcyf.voicesipagent.telephony.DefaultSim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : DialerRoleActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val runtime = GatewayRuntime.get(this)
        val editor = ViewModelProvider(this)[SipSettingsDraft::class.java]
        editor.syncSaved(runtime.settings, runtime.pendingSettingsFlow.value)
        GatewayService.start(this)
        setContent {
            GatewayTheme {
                val message by roleMessage.collectAsState()
                var about by rememberSaveable { mutableStateOf(false) }
                var tab by rememberSaveable { mutableStateOf(MainTab.STATUS) }
                // Hoisted so each tab keeps its position across tab switches and About.
                val scrolls = MainTab.entries.map { rememberScrollState() }
                if (about) AboutScreen { about = false }
                else Scaffold(topBar = { MainTopBar() }, bottomBar = { MainBottomBar(tab) { tab = it } }) { pad ->
                    Screen(runtime, editor, tab, { about = true }, Modifier.padding(pad), scrolls[tab.ordinal],
                        ::requestDialer, ::switchDialer, ::chooseDialerInSettings, ::cancelDialerChange,
                        ::setTakeoverFromUi, message)
                }
            }
        }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector) {
    STATUS("Status", Icons.Filled.Home),
    SETTINGS("Settings", Icons.Filled.Settings),
    LOG("Log", Icons.AutoMirrored.Filled.List),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar() {
    TopAppBar(title = { Text("Voice SIP Agent") })
}

@Composable
private fun MainBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    NavigationBar {
        MainTab.entries.forEach { t ->
            NavigationBarItem(selected = t == selected, onClick = { onSelect(t) },
                icon = { Icon(t.icon, contentDescription = null) }, label = { Text(t.label) })
        }
    }
}

@Composable
private fun Screen(rt: GatewayRuntime, editor: SipSettingsDraft, tab: MainTab, onAbout: () -> Unit,
    modifier: Modifier, scroll: ScrollState, requestDialer: () -> Unit, switchDialer: () -> Unit,
    chooseDialer: () -> Unit, cancelDialer: () -> Unit, setTakeover: (Boolean) -> Unit, roleMessage: String) {
    val h by rt.health.collectAsState()
    val callAudio by rt.callAudioStatus.collectAsState()
    val directMuteIncompatible by rt.directMuteIncompatible.collectAsState()
    val pendingSettings by rt.pendingSettingsFlow.collectAsState()
    val log by AppLog.tail.collectAsState()
    Column(
        modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val cur by rt.settingsFlow.collectAsState()
        when (tab) {
            MainTab.STATUS -> {
                Section("Takeover") {
                    Toggle("Take over calls", cur.takeover, setTakeover) {
                        when {
                            h.takeoverOffPending -> "Turning off after the current call"
                            h.takeoverOnPending -> "Turning on after current calls end"
                            h.dialerChangeRunning -> "Changing the default dialer"
                            h.dialerChangePending -> if (h.dialerChangeAcquire) "Waiting to become the default dialer" else "Waiting to restore your previous dialer"
                            cur.takeover -> if (h.cellularReady && !h.loopbackTest) "Ready to bridge calls to the PBX" else h.readinessDetail
                            h.holdsDialer && cur.keepDefaultDialer -> "Gateway off; this app remains the default phone app"
                            h.holdsDialer -> "Gateway off; dialer restoration needs attention"
                            else -> "Gateway off; calls stay with your dialer"
                        }
                    }
                    if (h.takeover || h.holdsDialer) {
                        Check("Call access", h.callAccessReady,
                            if (h.effectiveCallAccess == CallAccess.DIALER) {
                                if (h.holdsDialer) "This app is the default dialer" else "Default dialer selection required"
                            } else if (Build.VERSION.SDK_INT == 30) "Alongside-dialer access is unavailable on Android 11"
                            else "Alongside your current dialer")
                    }
                    if (h.holdsDialer || h.effectiveCallAccess == CallAccess.DIALER) {
                        Text(when {
                            !h.holdsDialer -> "Enable takeover to make this app the default phone app."
                            cur.keepDefaultDialer -> "This app stays the default when takeover is off."
                            else -> "Turning takeover off tries to restore your previous phone app."
                        }, style = MaterialTheme.typography.bodySmall)
                    }
                    if (h.effectiveCallAccess == CallAccess.DIALER && !h.holdsDialer) {
                        if (cur.takeover && !h.dialerChangePending) {
                            Button(onClick = { setTakeover(true) }, enabled = h.dialerRoleAvailable && !h.dialerChangeRunning) { Text("Enable takeover") }
                        }
                        if (!h.dialerRoleAvailable) Text("Default dialer selection is unavailable on this device.")
                    }
                    if (roleMessage.isNotEmpty()) Text(roleMessage)
                    if (h.holdsDialer || h.dialerChangeFailed) {
                        if (h.holdsDialer && cur.takeover && h.shizuku == ShizukuConnector.State.CONNECTED) {
                            OutlinedButton(onClick = switchDialer, enabled = !h.dialerChangeRunning) { Text("Restore previous dialer") }
                        }
                        OutlinedButton(onClick = chooseDialer, enabled = !h.dialerChangeRunning) { Text("Choose dialer in Settings") }
                    }
                    if (h.dialerChangePending) OutlinedButton(onClick = cancelDialer) { Text("Cancel dialer change") }
                    Toggle("Mute call audio on this phone", cur.muteEarpiece, { rt.setMuteEarpiece(it) }) {
                        val unavailable = h.privileged != null &&
                            (h.privileged?.get(HealthKeys.LOCAL_SUPPRESSION) != true || !h.audioReady)
                        if (cur.muteEarpiece && unavailable)
                            "Playback muting cannot be attempted with the current setup. The phone microphone remains muted during gateway calls. Changes apply to the next call."
                        else if (cur.muteEarpiece && directMuteIncompatible)
                            "Muting stopped direct telephony audio on this phone, so it is skipped when that method is used. Turn this off and on again to retest."
                        else
                            "When enabled, attempts to silence the earpiece or speaker. The phone microphone remains muted during gateway calls. Changes apply to the next call."
                    }
                    SimInboundToggles(cur.inboundExcludedSlots, h) { slot, on -> rt.setSimInbound(slot, on) }
                    DefaultSimChoice(cur.defaultSimSlot, h) { rt.setDefaultSimSlot(it) }
                    if (h.settingsPending && pendingSettings?.hasSameSipSettings(cur) != false) {
                        Text("Changes pending until calls end", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Section("Health") {
                    val p = h.privileged
                    val actionsEnabled = h.gatewayRunning && cur.takeover && !h.dialerChangeRunning
                    Text(when {
                        h.takeover -> h.readinessDetail
                        h.takeoverOnPending -> "Health checks will start after current calls end."
                        else -> "Health checks are paused while takeover is off."
                    }, style = MaterialTheme.typography.bodySmall)
                    Check("Shizuku", h.shizuku == ShizukuConnector.State.CONNECTED,
                        if (h.takeover) "${h.shizuku} ${h.shizukuDetail}" else "Stopped while takeover is off")
                    Check("Call audio access", h.audioReady)
                    Check("Doze allowlisted", p?.get(HealthKeys.DOZE_ALLOWLISTED) == true)
                    Check("SIP registration", h.sip.ready,
                        if (h.takeover) h.sip.detail else "Stopped while takeover is off")
                    Text("SIM slots: " + h.sims.joinToString { "${it.slot} ${it.carrier}" }.ifEmpty { "none" },
                        style = MaterialTheme.typography.bodySmall)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (h.shizuku == ShizukuConnector.State.PERMISSION_REQUIRED || h.shizuku == ShizukuConnector.State.PERMISSION_DENIED) {
                            Button(onClick = { rt.shizuku.requestPermission() }, enabled = actionsEnabled) { Text("Grant Shizuku") }
                        }
                        OutlinedButton(onClick = { rt.runSetup() },
                            enabled = actionsEnabled && h.shizuku == ShizukuConnector.State.CONNECTED) { Text("Re-run setup") }
                        OutlinedButton(onClick = { rt.restartSip() },
                            enabled = actionsEnabled && cur.sipConfigured) { Text("Reconnect SIP") }
                    }
                }
                Section("Call") {
                    Text(h.calls.summary)
                    Text(h.session ?: "No active session")
                    if (callAudio.active) {
                        Text("Current audio method: ${if (callAudio.available) callAudio.backendLabel else "status unavailable"}")
                        Text("Local playback (Android): " + when {
                            !callAudio.available -> "mute state unavailable"
                            !callAudio.muteRequested -> "muting not requested"
                            callAudio.outputMute == CallAudioStatus.APPLIED -> "mute request applied"
                            callAudio.outputMute == CallAudioStatus.PRESERVED -> "existing mute preserved"
                            callAudio.outputMute == CallAudioStatus.NOT_APPLIED -> "mute request not applied"
                            callAudio.outputMute == CallAudioStatus.UNSUPPORTED -> "muting unsupported with this audio method"
                            else -> "mute state unknown"
                        })
                        if (callAudio.available && callAudio.recoveryDetail.isNotEmpty()) {
                            Text("Audio recovered: ${callAudio.recoveryDetail}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Next call: playback muting ${if (cur.muteEarpiece) "requested" else "off"}.",
                            style = MaterialTheme.typography.bodySmall)
                    } else if (h.calls.owned > 0 || h.session != null) {
                        Text("Call audio is not open.")
                    }
                    if (callAudio.restorationPending) {
                        Text("Local call playback restoration is unconfirmed. Sound may remain muted.",
                            color = MaterialTheme.colorScheme.error)
                        if (callAudio.ownsOutputChange && h.shizuku == ShizukuConnector.State.CONNECTED) {
                            OutlinedButton(onClick = { rt.retryAudioRestoration() },
                                enabled = !callAudio.active && h.calls.count == 0 && h.session == null) {
                                Text("Retry restoring playback")
                            }
                        } else {
                            Text("If call sound stays muted, raise the call volume during a normal phone call.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Toggle("Echo incoming calls (test)", h.loopbackTest, { rt.setLoopbackTest(it) }) {
                        "While the gateway is on, answers incoming cellular calls and echoes the caller's audio instead of connecting the PBX. Changes apply after the current call ends."
                    }
                    if (h.loopbackTest) {
                        Text("Echo test enabled", style = MaterialTheme.typography.titleSmall)
                        Button(onClick = { rt.setLoopbackTest(false) }) { Text("Disable echo test") }
                    }
                }
            }
            MainTab.SETTINGS -> {
                SettingsSection(rt, editor)
                ConfigFileSection(rt)
                var advanced by rememberSaveable { mutableStateOf(false) }
                OutlinedButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced settings" else "Advanced settings") }
                if (advanced) {
                    Section("Platform integration") {
                        val preferredCallAccess = pendingSettings?.callAccess ?: cur.callAccess
                        Choice("Call access", listOf(CallAccess.AUTO, CallAccess.COMPANION, CallAccess.DIALER), preferredCallAccess,
                            { when (it) { CallAccess.AUTO -> "Automatic"; CallAccess.COMPANION -> "Alongside dialer"; else -> "Default dialer" } },
                            enabled = { it != CallAccess.COMPANION || Build.VERSION.SDK_INT >= 31 }) {
                            rt.applySettings { current -> current.copy(callAccess = it) }
                        }
                        val callAccessHint = when (preferredCallAccess) {
                            CallAccess.AUTO -> if (Build.VERSION.SDK_INT < 31)
                                "Android 11 requires this app as the default phone app."
                            else "Works alongside your phone app unless this app is the default."
                            CallAccess.COMPANION -> when {
                                Build.VERSION.SDK_INT < 31 -> "Requires Android 12 or later."
                                h.holdsDialer -> "Restore your usual phone app to use this mode."
                                else -> "Keeps your current phone app."
                            }
                            else -> if (h.holdsDialer) null
                                else "Enable takeover or tap Make default phone app to switch."
                        }
                        if (callAccessHint != null) Text(callAccessHint, style = MaterialTheme.typography.bodySmall)
                        if (preferredCallAccess != cur.callAccess) {
                            Text("Applies after current calls end.", style = MaterialTheme.typography.bodySmall)
                        }
                        val dialerControlsEnabled = h.effectiveCallAccess == CallAccess.DIALER && !h.dialerChangeRunning
                        Toggle("Keep this app as the default phone app when gateway is off", cur.keepDefaultDialer,
                            { rt.setKeepDefaultDialer(it) }, enabled = dialerControlsEnabled) {
                            "When disabled, turning takeover off tries to restore your previous phone app."
                        }
                        if (!h.holdsDialer && h.dialerRoleAvailable) {
                            OutlinedButton(onClick = requestDialer, enabled = dialerControlsEnabled) { Text("Make default phone app") }
                        }
                        OutlinedButton(onClick = chooseDialer) { Text("Choose dialer in Settings") }
                        Text("Manual dialer selection leaves takeover unchanged. Selecting Default dialer above applies to the next switch-on.",
                            style = MaterialTheme.typography.bodySmall)
                        val preferredAudioMethod = pendingSettings?.audioMethod ?: cur.audioMethod
                        Choice("Cellular audio", listOf(AudioMethod.AUTO, AudioMethod.LEGACY, AudioMethod.OFFICIAL), preferredAudioMethod,
                            { when (it) { AudioMethod.AUTO -> "Automatic"; AudioMethod.LEGACY -> "Direct telephony"; else -> "Cellular redirection" } },
                            enabled = { it != AudioMethod.OFFICIAL || Build.VERSION.SDK_INT >= 33 }) {
                            rt.applySettings { current -> current.copy(audioMethod = it) }
                        }
                        Text(when (preferredAudioMethod) {
                            AudioMethod.AUTO -> "Prefers cellular call redirection; falls back to direct telephony during setup."
                            AudioMethod.LEGACY -> "Uses direct cellular audio capture and playback, without redirection fallback."
                            else -> "Uses cellular call redirection only. Requires Android 13+ and privileged access."
                        } + " Changes apply to the next call.", style = MaterialTheme.typography.bodySmall)
                        if (preferredAudioMethod != cur.audioMethod) {
                            Text("Applies after current calls end.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Card(onClick = onAbout, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("About", style = MaterialTheme.typography.titleMedium)
                        Text("Version, source code and license", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            MainTab.LOG -> {
                Section("Log") {
                    Text(log.takeLast(60).reversed().joinToString("\n"), fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp, lineHeight = 14.sp)
                }
                Section("Diagnostics") {
                    Text("Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}")
                    Text("requestedCallAccess=${cur.callAccess} effective=${h.effectiveCallAccess} audio=${cur.audioMethod}")
                    if (callAudio.backend.isNotEmpty()) Text("Last reported audio method: ${callAudio.backendLabel}")
                    if (callAudio.muteDetail.isNotEmpty()) Text("Playback mute: ${callAudio.muteDetail}")
                    if (callAudio.restoreDetail.isNotEmpty()) Text("Playback restoration: ${callAudio.restoreDetail}")
                    Text(h.privileged?.entries?.joinToString("\n") { "${it.key}=${it.value}" } ?: "Waiting for helper")
                    Text(h.privilegedDetail)
                    Text(h.lastSetupLog)
                    Text("Audio access and frame counters do not verify remote delivery. Verify both directions on this device.")
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(rt: GatewayRuntime, editor: SipSettingsDraft) = with(editor) {
    val cur by rt.settingsFlow.collectAsState()
    val pending by rt.pendingSettingsFlow.collectAsState()
    val health by rt.health.collectAsState()
    LaunchedEffect(cur, pending) { syncSaved(cur, pending) }
    val builtin = stack == SipStack.BUILTIN
    val unsaved = hasUnsavedChanges(cur, pending)
    val sipPending = pending?.hasSameSipSettings(cur) == false
    val portValidationError = portError
    Section("Settings") {
        Choice("SIP stack", SipStack.entries, stack, { if (it == SipStack.BUILTIN) "${it.id} (deprecated)" else it.id }) {
            stack = it
            // The built-in stack is UDP only.
            if (it == SipStack.BUILTIN) {
                if (port == transport.defaultPort.toString()) port = SipTransport.UDP.defaultPort.toString()
                transport = SipTransport.UDP
            }
        }
        Choice("Transport", SipTransport.entries, transport, { it.id }, enabled = { !builtin || it == SipTransport.UDP }) {
            // Follow the default port when it was still the previous transport's default.
            if (port == transport.defaultPort.toString()) port = it.defaultPort.toString()
            transport = it
        }
        Choice("SRTP (TLS only)", SrtpPolicy.entries, srtp, { it.id }, enabled = { !builtin && transport == SipTransport.TLS }) {
            srtp = it
        }
        TlsCertificateSettings(editor, enabled = !builtin && transport == SipTransport.TLS)
        Field("PBX host", server) { server = it }
        Field("PBX port", port, KeyboardType.Number, error = portValidationError) { port = it }
        Field("SIP domain (empty = PBX host)", domain) { domain = it }
        Field("Extension / user", user) { user = it }
        OutlinedTextField(
            value = password, onValueChange = { password = it }, label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Field("Cellular inbound -> SIP target (blank = username)", target) { target = it }
        Field("Allowed dial-out prefixes (comma separated, empty = any)", prefixes) { prefixes = it }
        if (unsaved) Text("Unsaved changes", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary)
        if (sipPending) Text("Changes pending until calls end", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { rt.applySettings(settingsUpdate()) }, enabled = portValidationError == null) { Text("Save & apply") }
        if (health.calls.count > 0 || health.session != null) {
            if (!sipPending) Text("Saved changes apply after the current call ends.", style = MaterialTheme.typography.bodySmall)
        } else if (!cur.takeover) {
            Text("Saved SIP settings are used when takeover is next enabled.", style = MaterialTheme.typography.bodySmall)
        }
        Toggle("Unregister while the phone cannot take calls", cur.holdSipWhenNotReady,
            { rt.setHoldSipWhenNotReady(it) }) {
            "At startup, waits for the phone to be ready before registering with the PBX. " +
                "Later problems get ${GatewayRuntime.SIP_HOLD_GRACE_MS / 1000} s to recover before unregistering so the PBX can fail over. " +
                "Registration changes wait for calls to end; registers again as soon as the phone is ready."
        }
        Toggle("pjsip debug log", cur.sipDebugLog, { rt.setSipDebugLog(it) }) {
            "Info-level logs with masked numbers"
        }
    }
}

/** Edits the draft only; Save & apply restarts pjsua2 when the certificate policy changes. */
@Composable
private fun TlsCertificateSettings(editor: SipSettingsDraft, enabled: Boolean) = with(editor) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { TlsCertificates.normalize(TlsCertificates.read(it)) }
                }
            }.fold({ tlsCa = it; message = "" }, { message = "Import failed: ${it.message ?: it.javaClass.simpleName}" })
        }
    }
    val dim = if (enabled) 1f else 0.38f
    Toggle("Verify TLS certificate", tlsVerify, { tlsVerify = it }, enabled = enabled) {
        if (tlsVerify) "Checks the certificate chain, expiry and host name."
        else "Any certificate is accepted, including expired, self-signed and wrong-host ones."
    }
    if (enabled && !tlsVerify) {
        Text("Insecure: anyone on the network path can impersonate the PBX, read and change SIP signalling " +
            "and read the SRTP keys. Use only for testing or on a trusted network.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    Text("Trusted certificates (TLS)", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
    val certs = remember(tlsCa) { runCatching { TlsCertificates.certificates(tlsCa) }.getOrDefault(emptyList()) }
    if (tlsCa.isEmpty()) {
        Text("Android system CAs", color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
    } else {
        Text("Only these, instead of the system CAs:", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
        certs.forEach {
            Text(TlsCertificates.describe(it), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = enabled) { Text("Import certificate") }
        if (tlsCa.isNotEmpty()) OutlinedButton(onClick = { tlsCa = "" }, enabled = enabled) { Text("Use system CAs") }
    }
    Text("A private CA, or the PBX's own self-signed certificate (PEM or DER). The host name must still match " +
        "unless verification is off.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ConfigFileSection(rt: GatewayRuntime) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<Pair<ConfigFile.Import, List<String>>?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = ConfigFile.export(rt.savedSettings(), ConfigFile.exportedBy(context))
        scope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "w")!!.use { it.write(text.toByteArray()) } }
            }.fold({ "Settings exported." }, { "Export failed: ${it.message ?: it.javaClass.simpleName}" })
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use { ConfigFile.parse(ConfigFile.read(it)) } }
            }.fold({ import ->
                val current = rt.savedSettings()
                val changes = ConfigFile.changes(current, import.applyTo(current))
                if (changes.isEmpty()) message = "The file matches the current settings." else preview = import to changes
            }, { message = "Import failed: ${it.message ?: it.javaClass.simpleName}" })
        }
    }
    preview?.let { (import, changes) ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Import settings?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${changes.size} of the ${import.keys.size} settings in the file ${if (changes.size == 1) "differs" else "differ"}:")
                    changes.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 15.sp) }
                    Text("Takeover stays as it is. Changes wait for current calls to end.",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    rt.applySettings(import::applyTo)
                    message = "Imported ${changes.size} changed setting${if (changes.size == 1) "" else "s"}."
                    preview = null
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
        )
    }
    Section("Configuration file") {
        Text("Export saves every setting except the takeover switch as JSON, including the SIP password in plain text. " +
            "Import changes only the settings present in the file.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exporter.launch(ConfigFile.DEFAULT_NAME) }) { Text("Export to file") }
            OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                Text("Import from file")
            }
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SimInboundToggles(excluded: Set<Int>, h: HealthState, onChange: (Int, Boolean) -> Unit) {
    // Excluded slots stay listed while their SIM is inactive, so they can be switched back on.
    val slots = (h.sims.map { it.slot } + excluded).distinct().sorted()
    slots.forEach { slot ->
        val carrier = h.sims.firstOrNull { it.slot == slot }?.carrier ?: "no active SIM"
        Toggle("Take over incoming calls on SIM $slot", slot !in excluded, { onChange(slot, it) }) {
            if (slot in excluded) "$carrier: calls ring on this phone as usual" else "$carrier: calls are bridged to the PBX"
        }
    }
}

@Composable
private fun DefaultSimChoice(selected: Int, h: HealthState, onSelect: (Int) -> Unit) {
    val slots = (h.sims.map { it.slot } + listOfNotNull(selected.takeIf { it >= 0 })).distinct().sorted()
    Choice("SIM for PBX calls without X-VSA-SIMSLOT", listOf(DefaultSim.SYSTEM) + slots + DefaultSim.REFUSE, selected,
        { when (it) { DefaultSim.SYSTEM -> "System"; DefaultSim.REFUSE -> "Refuse"; else -> "SIM $it" } }, onSelect = onSelect)
    val carrier = h.sims.firstOrNull { it.slot == selected }?.carrier
    Text(when (selected) {
        DefaultSim.SYSTEM -> "Follows Android's default SIM for calls (now: " +
            (h.systemSimSlot?.let { s -> "SIM $s ${h.sims.firstOrNull { it.slot == s }?.carrier.orEmpty()}".trim() } ?: "ask every time") + ")."
        DefaultSim.REFUSE -> "The PBX must choose the SIM with X-VSA-SIMSLOT."
        else -> "Always SIM $selected${carrier?.let { " ($it)" } ?: ""}; refused if that slot has no active SIM."
    } + " Applies to the next call.", style = MaterialTheme.typography.bodySmall)
    h.simWarning?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(
    label: String,
    options: List<T>,
    selected: T,
    name: (T) -> String,
    enabled: (T) -> Boolean = { true },
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            options.forEachIndexed { i, opt ->
                SegmentedButton(
                    modifier = Modifier.fillMaxHeight(),
                    selected = opt == selected,
                    onClick = { onSelect(opt) },
                    enabled = enabled(opt),
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(name(opt)) }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit,
    enabled: Boolean = true, detail: () -> String) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = color)
            Text(detail(), style = MaterialTheme.typography.bodySmall, color = color)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text,
    error: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type), modifier = Modifier.fillMaxWidth(),
        isError = error != null,
        supportingText = if (error != null) { { Text(error) } } else null,
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Check(label: String, ok: Boolean, detail: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "●" else "○", color = if (ok) Color(0xFF2E7D32) else Color(0xFFC62828))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}
