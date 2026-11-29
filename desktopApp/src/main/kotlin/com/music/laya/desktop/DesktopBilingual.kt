package com.music.laya.desktop

/**
 * Korean for the English that Settings writes straight into the code, with no catalogue key. The
 * catalogued strings come from ko.xml and desktop-ko.xml through [DesktopStrings.bilingual].
 */
internal object DesktopBilingual {
    fun korean(english: String): String? = LITERALS[english]

    private val LITERALS = mapOf(
        "Add a source" to "소스 추가",
        "Clear image cache" to "이미지 캐시 지우기",
        "Clear song cache" to "곡 캐시 지우기",
        "Favorite" to "즐겨찾기",
        "Hides clips under 30 seconds, WAV files, voice notes, recordings and system sounds" to
            "30초 미만 클립, WAV 파일, 음성 메모, 녹음, 시스템 소리를 숨깁니다",
        "Local music folder" to "로컬 음악 폴더",
        "Shows a handwritten signature when Apple Music has no title logo" to
            "Apple Music에 제목 로고가 없을 때 손글씨 서명을 보여줍니다",
        "Sleep timer" to "취침 타이머",
        "A compatible module index also works and is stored as one." to
            "호환되는 모듈 인덱스도 사용할 수 있으며, 모듈 인덱스로 저장됩니다.",
        "Off" to "끔",
        "On" to "켬",
    )
}
