package com.music.laya.ios

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.laya.ui.screens.SettingsGroup
import com.music.laya.ui.screens.SettingsRow
import com.music.laya.ui.screens.RowDivider
import com.music.laya.data.settings.AppSettings
import com.music.laya.data.settings.IosCustomization as Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import platform.WebKit.WKWebsiteDataStore

enum class IosCatalogProxyChange { Unchanged, RestartRequired, NeedsSetup }
enum class IosAppProxyMode { Off, ListsOnly, AllTraffic }

/** Native capabilities supplied before the first Kotlin view or request is created. */
interface IosCustomizationNative {
    fun outputSymbol(): String
    /** Transparent SF Symbol PNG encoded as base64; drawn by Compose, never as a separate UIKit layer. */
    fun outputSymbolPng(): String?
    fun proxyConfiguredReady(): Boolean
    fun proxyReady(): Boolean
    fun savedProxyMode(): IosAppProxyMode
    /** Off, lists only or all traffic, as one choice: it used to be two switches, and turning one off turned off both. */
    fun setYouTubeProxyMode(mode: IosAppProxyMode): IosCatalogProxyChange
    fun proxyRoutingDiagnostics(): String
    fun regularYouTubeLibraryDirect(): Boolean
    fun showProxy()
    /** The saved proxy settings differ from the ones this launch runs with: only reopening the app applies them. */
    fun proxyRestartPending(): Boolean
    /** Once, after the app closed itself at launch three times in a row with the proxy on and it was switched off. */
    fun takeProxyCrashNotice(): Boolean
    /** Closes the app, for a change that only takes effect on the next launch. */
    fun quitApp()
    /** The saved connection kind: wireguard, http, https or socks5. */
    fun proxyKind(): String
    /** The saved proxy server: host, port, user name (never the password). */
    fun proxyServer(): List<String>
    fun proxyPasswordSaved(): Boolean
    /** The imported WireGuard profile's endpoint and addresses, or null without one. */
    fun wireGuardSummary(): String?
    /** Null when the clipboard's profile was imported (and WireGuard selected), else why not. */
    fun importWireGuardFromClipboard(): String?
    /** Shows a file picker for a .conf; [done] gets null when it was imported, else why not. */
    fun pickWireGuardFile(done: (String?) -> Unit)
    /** Saves an http, https or socks5 server as the connection; null when saved, else why not. */
    fun saveProxyServer(kind: String, host: String, port: String, username: String, password: String?): String?
    fun configureBrowser(store: WKWebsiteDataStore): Boolean
    fun applyLanguage(language: String)
    fun setCarScreenOn(enabled: Boolean)
    /** The Now Playing to app association's state, appended to Copy log (#27). */
    fun nowPlayingDiagnostics(): String
}

object IosNative {
    var host: IosCustomizationNative? = null
}

@Composable
internal fun iosText(ko: String, en: String): String {
    val language by Prefs.language.collectAsState()
    return if (language == "ko") ko else en
}

@Composable
internal fun IosLanguagePicker(onDismiss: () -> Unit) {
    // Most labels follow at once; the rest (and the system's own strings) only after the app is opened again.
    var changed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (changed) {
        AlertDialog(onDismissRequest = onDismiss,
            title = { Text(iosText("앱 재시작 필요", "Restart required")) },
            text = { Text(iosText("일부 화면은 앱을 다시 열어야 바뀐 언어로 보여요.", "Some screens switch language only after the app is reopened.")) },
            confirmButton = { TextButton(onClick = { IosNative.host?.quitApp() }) { Text(iosText("앱 종료", "Quit app")) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(iosText("나중에", "Later")) } },
        )
        return
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(iosText("앱 언어", "App language")) },
        text = { Column {
            listOf("ko" to "한국어", "en" to "English").forEach { (tag, name) ->
                TextButton(onClick = {
                    val before = Prefs.language.value
                    Prefs.setLanguage(tag)
                    IosNative.host?.applyLanguage(tag)
                    if (tag != before) changed = true else onDismiss()
                }) { Text(name) }
            }
        } }, confirmButton = {})
}

@Composable
internal fun IosCustomizationScreen(bottom: androidx.compose.ui.unit.Dp) {
    @Composable fun switch(checked: Boolean, onChange: (Boolean) -> Unit) {
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = MaterialTheme.colorScheme.primary,
        ))
    }
    @Composable fun toggle(ko: String, en: String, key: String, flow: MutableStateFlow<Boolean>) {
        val checked by flow.collectAsState()
        val change: (Boolean) -> Unit = {
            Prefs.set(key, flow, it)
            if (key == "keep_car_screen_on") IosNative.host?.setCarScreenOn(it)
        }
        SettingsRow(title = iosText(ko, en), onClick = { change(!checked) }, trailing = { switch(checked, change) })
    }
    @Composable fun font(ko: String, en: String, sizeKey: String, size: MutableStateFlow<Int>, weightKey: String, weight: MutableStateFlow<Int>) {
        val s by size.collectAsState(); val w by weight.collectAsState()
        SettingsGroup(header = iosText(ko, en)) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text(iosText("크기", "Size") + " · $s", style = MaterialTheme.typography.bodyLarge)
                Slider(s.toFloat(), { Prefs.set(sizeKey, size, it.toInt()) }, valueRange = 18f..52f, steps = 33)
                Text(iosText("굵기", "Weight") + " · $w", style = MaterialTheme.typography.bodyLarge)
                Slider(w.toFloat(), { Prefs.set(weightKey, weight, ((it / 100).toInt() * 100).coerceIn(100, 900)) }, valueRange = 100f..900f, steps = 7)
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 62.dp, bottom = bottom + 24.dp)) {
        SettingsGroup(header = iosText("플레이어", "Player")) {
            toggle("함께 듣기 버튼 숨기기", "Hide Listen Together button", "hide_party", Prefs.hideParty)
            RowDivider()
            toggle("비디오 버튼 숨기기", "Hide video button", "hide_video", Prefs.hideVideo)
            RowDivider()
            toggle("곡 선택 시 전체 플레이어 열기", "Open full player when choosing a song", "open_player", Prefs.openPlayer)
        }
        SettingsGroup(header = iosText("다운로드", "Downloads"), footer = iosText(
            "기존 좋아요 곡과 새로 좋아요한 곡을 다운로드합니다. 좋아요를 취소해도 파일은 유지합니다.",
            "Downloads existing and new liked songs. Unliking keeps downloaded files.")) {
            toggle("좋아요 곡 자동 다운로드", "Download liked songs", "download_likes", Prefs.downloadLikes)
        }
        StorageGroup()
        SettingsGroup(header = "CarPlay") {
            toggle("연결 중 화면 켜짐 유지", "Keep iPhone awake while connected", "keep_car_screen_on", Prefs.keepCarScreenOn)
        }
        SettingsGroup(header = iosText("가사", "Lyrics")) {
            toggle("가사 출처·변경 버튼 표시", "Show lyrics source & change button", "show_lyrics_provider", Prefs.showLyricsProvider)
            RowDivider()
            val blur by AppSettings.lyricsBlur.collectAsState()
            SettingsRow(title = iosText("가사 흐림 효과", "Lyrics blur"), onClick = { AppSettings.setLyricsBlur(!blur) }, trailing = { switch(blur, AppSettings::setLyricsBlur) })
            RowDivider()
            toggle("한글·영문 폰트 개별 설정", "Separate Korean and Latin fonts", "separate_fonts", Prefs.separateFonts)
        }
        val separate by Prefs.separateFonts.collectAsState()
        if (separate) {
            font("한글", "Korean", "korean_size", Prefs.koreanSize, "korean_weight", Prefs.koreanWeight)
            font("영문 및 기타 언어", "Latin & other languages", "latin_size", Prefs.latinSize, "latin_weight", Prefs.latinWeight)
        } else font("전체 가사", "All lyrics", "font_size", Prefs.fontSize, "font_weight", Prefs.fontWeight)
        SettingsGroup(header = iosText("미리보기", "Preview")) {
            val ks by (if (separate) Prefs.koreanSize else Prefs.fontSize).collectAsState()
            val kw by (if (separate) Prefs.koreanWeight else Prefs.fontWeight).collectAsState()
            val ls by (if (separate) Prefs.latinSize else Prefs.fontSize).collectAsState()
            val lw by (if (separate) Prefs.latinWeight else Prefs.fontWeight).collectAsState()
            Column(Modifier.padding(24.dp)) {
                Text("지금 이 순간을 기억해", fontSize = ks.sp, fontWeight = FontWeight(kw), lineHeight = (ks * 1.24f).sp)
                Spacer(Modifier.height(12.dp))
                Text("Remember this moment", fontSize = ls.sp, fontWeight = FontWeight(lw), lineHeight = (ls * 1.24f).sp)
            }
        }
    }
}

private val nativeLabels = mapOf(
    "Audio Pipeline" to "오디오 처리 경로", "Track info" to "곡 정보", "Source" to "음원 출처",
    "Format" to "형식", "Bit depth" to "비트 깊이", "Sample rate" to "샘플레이트",
    "Bitrate" to "비트레이트", "Channels" to "채널", "Resampler" to "리샘플러",
    "I/O rate" to "입력/출력 샘플레이트", "Output device" to "출력 기기", "Device name" to "기기 이름",
    "Route" to "출력 경로", "I/O buffer" to "입력/출력 버퍼", "iPhone Speaker" to "iPhone 스피커",
    "Title" to "제목", "Artist" to "아티스트", "Album" to "앨범", "Release date" to "발매일",
    "Views" to "조회수", "Likes" to "좋아요", "Comments" to "댓글", "Turn off" to "끄기",
    "Mono" to "모노", "Stereo" to "스테레오",
)

@Composable
internal fun iosLabel(english: String): String {
    val language by Prefs.language.collectAsState()
    return if (language == "ko") nativeLabels[english] ?: english else english
}

/** Clear cache, and how often it clears itself (#27). Downloads are kept; see [IosCacheCleaner]. */
@Composable
private fun StorageGroup() {
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf<Long?>(null) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { size = IosCacheCleaner.sizeBytes() }
    val cleared = iosText("캐시를 지웠습니다", "Cache cleared")
    @Composable fun every(days: Int) = when (days) {
        1 -> iosText("매일", "Daily")
        7 -> iosText("매주", "Weekly")
        30 -> iosText("매월", "Monthly")
        else -> iosText("안 함", "Off")
    }
    SettingsGroup(header = iosText("저장 공간", "Storage"), footer = iosText(
        "이미지, 스트리밍 음원, 가사 번역 등 임시 파일을 지웁니다. 다운로드한 곡과 지금 재생 중인 곡은 지우지 않습니다.",
        "Clears images, streamed audio, lyrics translations and other temporary files. Downloaded songs and the song playing are kept.")) {
        SettingsRow(
            title = iosText("캐시 지우기", "Clear cache"),
            value = if (clearing) "…" else size?.let(::formatCacheSize),
            enabled = !clearing,
            onClick = {
                scope.launch {
                    clearing = true
                    runCatching { IosCacheCleaner.clear() }
                    size = IosCacheCleaner.sizeBytes()
                    clearing = false
                    IosPlayerHost.showMessage(cleared)
                }
            },
        )
        RowDivider()
        val days by Prefs.cacheAutoClearDays.collectAsState()
        var picking by remember { mutableStateOf(false) }
        Box {
            SettingsRow(title = iosText("자동으로 캐시 지우기", "Clear cache automatically"), value = every(days), onClick = { picking = true })
            DropdownMenu(expanded = picking, onDismissRequest = { picking = false }, modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)) {
                Prefs.CACHE_AUTO_CLEAR_DAYS.forEach { option ->
                    DropdownMenuItem(text = { Text(every(option)) }, onClick = { Prefs.setCacheAutoClearDays(option); picking = false })
                }
            }
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "${(bytes * 10 / (1L shl 30)) / 10.0} GB"
    bytes >= 1L shl 20 -> "${bytes / (1L shl 20)} MB"
    bytes >= 1L shl 10 -> "${bytes / (1L shl 10)} KB"
    else -> "$bytes B"
}
