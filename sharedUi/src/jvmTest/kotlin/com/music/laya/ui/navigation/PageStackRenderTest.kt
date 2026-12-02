package com.music.laya.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PageStackRenderTest {
    private data class Page(val key: String, val tab: Int, val title: String = key)

    @Test fun interruptedLibrarySettingsSearchTransitionsRenderTheRequestedPage() {
        var pages by mutableStateOf(listOf(Page("Library", 3)))
        val scene = ImageComposeScene(400, 800, Density(1f)) {
            val saved = rememberSaveableStateHolder()
            val gesture = remember { PageBackGesture() }
            MaterialTheme {
                PageStack(pages, { it.key }, { it.tab }, 4, false, gesture, false, {}) { page ->
                    saved.SaveableStateProvider(page.key) { Text(page.title) }
                }
            }
        }
        var time = 0L
        fun frames(count: Int) = repeat(count) { time += 33_333_333L; scene.render(time).close() }
        fun texts(node: SemanticsNode): List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)
        fun visibleText() = scene.semanticsOwners.flatMap { texts(it.rootSemanticsNode) }.toSet()
        try {
            frames(40)
            repeat(5) {
                pages = listOf(Page("Library", 3), Page("Settings", 3))
                frames(4) // Retarget before the push spring finishes.
                pages = listOf(Page("Search", 4))
                frames(40)
                assertEquals(setOf("Search"), visibleText())
                pages = listOf(Page("Library", 3))
                frames(40)
                assertEquals(setOf("Library"), visibleText())
            }
            pages = listOf(Page("Library", 3), Page("Settings", 3))
            frames(40)
            assertEquals(setOf("Settings"), visibleText())
            pages = listOf(Page("Library", 3), Page("Settings", 3, "Updated settings"))
            frames(5)
            assertEquals(setOf("Updated settings"), visibleText())
        } finally { scene.close() }
    }
}
