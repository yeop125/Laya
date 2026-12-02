package com.music.laya.ios

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.music.laya.data.settings.IosCustomization
import com.music.laya.data.settings.IosPlaybackMode
import com.music.laya.ui.onboarding.OnboardingTitle
import com.music.laya.ui.onboarding.OnboardingPillButton
import com.music.laya.ui.screens.SegmentedControl
import com.music.laya.sharedui.resources.Res
import com.music.laya.sharedui.resources.ic_logo
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.delay
import platform.Foundation.NSUserDefaults

/** How the app reaches YouTube on first run: directly, through a WireGuard profile, or through a proxy server. */
private enum class FirstRunRoute { Direct, WireGuard, Server }

private val SERVER_KINDS = listOf("http", "https", "socks5")

/**
 * The welcome's connection step, set up here rather than in the separate WireGuard screen: pick the route, import
 * the profile or enter the server, choose what goes through it, and reopen the app to apply. Shares the welcome's
 * mesh, typography and capsules.
 */
@Composable
internal fun ColumnScope.IosProxyWelcome(
    /** On the welcome: go on by itself once a launch has the connection running. Off when opened from settings. */
    autoContinue: Boolean = true,
    onContinue: () -> Unit,
) {
    val native = IosNative.host
    val latestContinue by rememberUpdatedState(onContinue)
    val finish = {
        NSUserDefaults.standardUserDefaults.setBool(true, "ios_proxy_welcome_done")
        latestContinue()
    }
    LaunchedEffect(autoContinue) {
        // A connection set up here applies on the next launch; once that launch has it running, go on by itself.
        while (autoContinue) {
            if (native?.proxyConfiguredReady() == true) { finish(); break }
            delay(500)
        }
    }

    val savedKind = remember { native?.proxyKind() ?: "wireguard" }
    var wireGuard by remember { mutableStateOf(native?.wireGuardSummary()) }
    val server = remember { native?.proxyServer().orEmpty() }
    var serverKind by remember { mutableStateOf(savedKind.takeIf { it in SERVER_KINDS } ?: "http") }
    var host by remember { mutableStateOf(server.getOrElse(0) { "" }) }
    var port by remember { mutableStateOf(server.getOrElse(1) { "" }) }
    var user by remember { mutableStateOf(server.getOrElse(2) { "" }) }
    var password by remember { mutableStateOf("") }
    // Everything through the connection unless lists only was chosen before.
    // 0 everything, 1 lists only, 2 no proxy. Everything unless lists only was chosen before.
    var scope by remember { mutableIntStateOf(if (native?.savedProxyMode() == IosAppProxyMode.ListsOnly) 1 else 0) }
    val listsOnly = scope == 1
    val route = if (scope == 2) FirstRunRoute.Direct else FirstRunRoute.WireGuard
    var problem by remember { mutableStateOf<String?>(null) }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(56.dp))
        Image(painterResource(Res.drawable.ic_logo), null, Modifier.size(23.dp, 30.dp))
        Spacer(Modifier.height(24.dp))
        OnboardingTitle(iosText("먼저 연결을 설정하세요", "Set up your connection first"))
        Spacer(Modifier.height(12.dp))
        Text(
            iosText(
                "한국에서는 YouTube Music 목록이 막혀 있어요. 다른 나라를 거치는 WireGuard나 프록시를 쓰면 홈과 보관함이 열려요.",
                "YouTube Music's lists are blocked in some regions. A WireGuard profile or a proxy in another country opens Home and your library.",
            ),
            style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.78f),
        )
        Spacer(Modifier.height(24.dp))

        Text(iosText("프록시 사용 범위", "Use the proxy for"), style = MaterialTheme.typography.titleSmall, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceButton(iosText("전체", "Everything"), selected = scope == 0, Modifier.weight(1f)) { scope = 0; problem = null }
            ChoiceButton(iosText("목록만", "Lists only"), selected = scope == 1, Modifier.weight(1f)) { scope = 1; problem = null }
            ChoiceButton(iosText("사용 안 함", "None"), selected = scope == 2, Modifier.weight(1f)) { scope = 2; problem = null }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when (scope) {
                1 -> iosText("홈·검색·보관함 목록만 프록시로 받고, 음악은 직접 받아요. 재생이 빨라요.",
                    "Home, search and library go through it; music comes direct, so playback stays fast.")
                2 -> iosText("프록시 없이 바로 연결해요.", "Connects without a proxy.")
                else -> iosText("음악을 포함한 모든 요청이 프록시를 거쳐요.", "Everything, music included, goes through it.")
            },
            style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f),
        )

        // The profile folds away when no proxy is chosen and the sign-in note unfolds in its place.
        androidx.compose.animation.AnimatedVisibility(
            visible = route == FirstRunRoute.Direct,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) { Column { SetupCard {
                Text(iosText("외부 VPN으로 로그인하세요", "Sign in through a VPN app"), style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(
                    iosText(
                        "한국에서는 YouTube Music 목록이 막혀 있어서, 로그인할 때는 휴대폰의 VPN 앱을 다른 나라로 켜 두세요. 나중에 설정 › 음원과 연결에서 프록시를 켤 수 있어요.",
                        "Where YouTube Music's lists are blocked, turn on a VPN app set to another country while you sign in. You can turn the proxy on later in Settings › Sources & connection.",
                    ),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f),
                )
            } } }
        androidx.compose.animation.AnimatedVisibility(
            visible = route == FirstRunRoute.WireGuard,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) { Column { SetupCard {
                Text(iosText("WireGuard 프로필", "WireGuard profile"), style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(
                    wireGuard ?: iosText("아직 가져온 프로필이 없어요. 표준 .conf 파일을 가져오세요.", "No profile yet. Import a standard .conf file."),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetupButton(iosText("파일에서 가져오기", "From a file"), Modifier.weight(1f)) {
                        native?.pickWireGuardFile { error ->
                            problem = error
                            if (error == null) wireGuard = native.wireGuardSummary()
                        }
                    }
                    SetupButton(iosText("클립보드에서", "From clipboard"), Modifier.weight(1f)) {
                        val error = native?.importWireGuardFromClipboard()
                        problem = error
                        if (error == null) wireGuard = native?.wireGuardSummary()
                    }
                }
            } } }
        if (route == FirstRunRoute.Server) SetupCard {
                SegmentedControl(
                    options = listOf("HTTP", "HTTPS", "SOCKS5"),
                    selectedIndex = SERVER_KINDS.indexOf(serverKind).coerceAtLeast(0),
                    onSelect = { serverKind = SERVER_KINDS[it] },
                )
                SetupField(host, { host = it }, iosText("서버 주소", "Server"), KeyboardType.Uri)
                SetupField(port, { port = it.filter(Char::isDigit) }, iosText("포트", "Port"), KeyboardType.Number)
                SetupField(user, { user = it }, iosText("사용자 이름 (선택)", "User name (optional)"), KeyboardType.Ascii)
                SetupField(
                    password, { password = it },
                    if (native?.proxyPasswordSaved() == true) iosText("비밀번호 (저장됨, 비우면 유지)", "Password (saved; leave empty to keep)")
                    else iosText("비밀번호 (선택)", "Password (optional)"),
                    KeyboardType.Password, secret = true,
                )
            }

        problem?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF6B6B))
        }
        Spacer(Modifier.height(16.dp))
    }

    OnboardingPillButton(
        if (route == FirstRunRoute.Direct) iosText("계속", "Continue") else iosText("적용하고 앱 다시 열기", "Apply and reopen"),
        {
            problem = null
            applyFirstRun(
                route, native, wireGuard != null, serverKind, host, port, user, password, listsOnly,
                onProblem = { problem = it }, onDone = finish,
            )
        },
        primary = true,
    )
    Spacer(Modifier.height(4.dp))
    Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { native?.showProxy() }) {
            Text(iosText("자세한 설정", "More options"), color = Color.White.copy(alpha = 0.7f))
        }
        TextButton(onClick = { IosCustomization.setLanguage("ko"); native?.applyLanguage("ko") }) { Text("한국어", color = Color.White) }
        TextButton(onClick = { IosCustomization.setLanguage("en"); native?.applyLanguage("en") }) { Text("English", color = Color.White) }
    }
    Spacer(Modifier.height(16.dp))
}

/** Saves what the step chose and applies it: on now, or after quitting when the running launch differs. */
private fun applyFirstRun(
    route: FirstRunRoute,
    native: IosCustomizationNative?,
    hasProfile: Boolean,
    serverKind: String,
    host: String,
    port: String,
    user: String,
    password: String,
    listsOnly: Boolean,
    onProblem: (String) -> Unit,
    onDone: () -> Unit,
) {
    val ko = IosCustomization.language.value == "ko"
    if (native == null) return onDone()
    if (route == FirstRunRoute.Direct) {
        if (native.setYouTubeProxyMode(IosAppProxyMode.Off) == IosCatalogProxyChange.RestartRequired) native.quitApp() else onDone()
        return
    }
    if (route == FirstRunRoute.Server) {
        native.saveProxyServer(serverKind, host.trim(), port.trim(), user.trim(), password.ifEmpty { null })?.let {
            return onProblem(it.ifBlank { if (ko) "서버 정보를 확인해 주세요." else "Check the server details." })
        }
    } else if (!hasProfile) {
        return onProblem(if (ko) "먼저 WireGuard 프로필을 가져오세요." else "Import a WireGuard profile first.")
    }
    // Lists only leaves the music to a direct connection, where YouTube Music blocks songs in some regions: play
    // through regular YouTube and the lossless sources instead.
    if (listsOnly) IosCustomization.setPlaybackMode(IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS)
    when (native.setYouTubeProxyMode(if (listsOnly) IosAppProxyMode.ListsOnly else IosAppProxyMode.AllTraffic)) {
        IosCatalogProxyChange.NeedsSetup -> onProblem(
            if (ko) "연결을 켤 수 없어요. 프로필이나 서버 정보를 확인해 주세요 (iOS 17 이상 필요)."
            else "Couldn't turn the connection on. Check the profile or server (requires iOS 17).",
        )
        IosCatalogProxyChange.RestartRequired -> native.quitApp()
        else -> onDone()
    }
}

/** A frosted card on the welcome's mesh, as the settings cards sit on their page. */
@Composable
private fun SetupCard(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.10f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** One of a pair of choices, drawn as the profile's import capsules: white when chosen. */
@Composable
private fun ChoiceButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
            contentColor = if (selected) Color.Black else Color.White,
        ),
    ) { Text(label, maxLines = 1) }
}

@Composable
private fun SetupButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
    ) { Text(label, maxLines = 1) }
}

@Composable
private fun SetupField(value: String, onChange: (String) -> Unit, label: String, type: KeyboardType, secret: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
            focusedLabelColor = Color.White, unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
            cursorColor = Color.White,
        ),
    )
}

/**
 * From the sign-in gate: a short sheet with one action, importing a WireGuard .conf. Once imported the connection is
 * switched on (keeping a saved scope, everything otherwise) and the same button applies it by reopening the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IosWireGuardImportSheet(onDismiss: () -> Unit) {
    val native = IosNative.host
    var imported by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val cannotEnable = iosText("연결을 켤 수 없어요 (iOS 17 이상 필요).", "Couldn't turn the connection on (requires iOS 17).")
    val importedLabel = iosText("가져왔어요", "Imported")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(iosText("WireGuard로 연결", "Connect with WireGuard"), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(
                imported ?: iosText(
                    "WireGuard .conf 파일을 가져오면 목록을 그 연결로 불러와요.",
                    "Import a WireGuard .conf file to load lists through it.",
                ),
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f),
            )
            problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF6B6B)) }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    problem = null
                    if (imported == null) {
                        native?.pickWireGuardFile { error ->
                            if (error != null) { problem = error; return@pickWireGuardFile }
                            val mode = native.savedProxyMode().takeUnless { it == IosAppProxyMode.Off } ?: IosAppProxyMode.AllTraffic
                            if (mode == IosAppProxyMode.ListsOnly) IosCustomization.setPlaybackMode(IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS)
                            when (native.setYouTubeProxyMode(mode)) {
                                IosCatalogProxyChange.NeedsSetup -> problem = cannotEnable
                                else -> imported = native.wireGuardSummary()?.let { "$importedLabel · $it" } ?: importedLabel
                            }
                        }
                    } else if (native?.proxyRestartPending() == true) {
                        native.quitApp()
                    } else onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                Text(
                    if (imported == null) iosText("WireGuard 파일 가져오기", "Import WireGuard file")
                    else iosText("적용하고 앱 다시 열기", "Apply and reopen"),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
