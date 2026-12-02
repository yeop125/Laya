import AppIntents
import Foundation
import LayaKit

// Siri and Shortcuts playback (#25), as BitChord's PlayMusicIntents: "Play" carries on with what was playing, or
// plays the best match for words it is given; "Search and play" has Siri ask for the words. Both run in the
// background on the shared player (IosWidgets.playRequest), like the widget buttons.

/// "Play": resumes Laya, or plays the best match for [query] when one is given.
struct LayaPlayIntent: AudioPlaybackIntent {
    static var title = LocalizedStringResource("INTENT_PLAY", defaultValue: "Play")
    static var description = IntentDescription(LocalizedStringResource("INTENT_PLAY_DESCRIPTION", defaultValue: "Resume Laya, or play the best match for a search."))
    static var openAppWhenRun = false

    @Parameter(title: LocalizedStringResource("INTENT_QUERY", defaultValue: "Search"))
    var query: String?

    init() {}

    func perform() async throws -> some IntentResult {
        try await LayaPlayRunner.run(query)
        return .result()
    }
}

/// "Search and play": Siri asks what to play, then plays the best match.
struct LayaPlaySearchIntent: AudioPlaybackIntent {
    static var title = LocalizedStringResource("INTENT_SEARCH_PLAY", defaultValue: "Search and play")
    static var description = IntentDescription(LocalizedStringResource("INTENT_SEARCH_PLAY_DESCRIPTION", defaultValue: "Play the best match for a song, artist or album."))
    static var openAppWhenRun = false

    @Parameter(
        title: LocalizedStringResource("INTENT_QUERY", defaultValue: "Search"),
        requestValueDialog: IntentDialog(LocalizedStringResource("INTENT_QUERY_PROMPT", defaultValue: "What should Laya play?"))
    )
    var query: String

    init() {}

    func perform() async throws -> some IntentResult {
        try await LayaPlayRunner.run(query)
        return .result()
    }
}

enum LayaPlayRunner {
    @MainActor
    static func run(_ query: String?) async throws {
        let playing = await withCheckedContinuation { (done: CheckedContinuation<Bool, Never>) in
            IosWidgets.shared.playRequest(query: query) { done.resume(returning: $0.boolValue) }
        }
        // Without an error Siri and Shortcuts would report a run that played nothing as done.
        if !playing { throw LayaNothingPlayedError() }
    }
}

struct LayaNothingPlayedError: Error, CustomLocalizedStringResourceConvertible {
    var localizedStringResource: LocalizedStringResource {
        LocalizedStringResource("INTENT_NOTHING_PLAYED", defaultValue: "Nothing to play")
    }
}
