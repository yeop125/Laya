package com.music.laya.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

val LocalPageSettled = compositionLocalOf { true }

/** Shared by the system's predictive back and the in-app edge swipe. */
@Stable
class PageBackGesture {
    var progress by mutableFloatStateOf(0f)
        private set
    var active by mutableStateOf(false)
        private set
    var committed by mutableStateOf(false)
        private set

    fun dragTo(value: Float) {
        active = true
        committed = false
        progress = value.coerceIn(0f, 1f)
    }

    fun commit() { committed = true; active = false }

    suspend fun cancel() {
        committed = false
        Animatable(progress).animateTo(0f, spring(dampingRatio = 1f, stiffness = 600f)) {
            progress = value
        }
        reset()
    }

    internal fun reset() { progress = 0f; active = false; committed = false }
}

internal enum class PageMotion { Push, Pop, Slide, Rise, Drop }

internal fun pageMotion(oldKeys: List<String>, newKeys: List<String>, oldTab: Int, newTab: Int, searchTab: Int): PageMotion =
    when {
        oldTab != newTab -> when (searchTab) {
            newTab -> PageMotion.Rise
            oldTab -> PageMotion.Drop
            else -> PageMotion.Slide
        }
        newKeys.last() in oldKeys -> PageMotion.Pop
        else -> PageMotion.Push
    }

private data class PageChange<T>(val from: T, val to: T, val under: T?, val motion: PageMotion, val direction: Float)

/**
 * The iOS beta's page motion, using the same spring, parallax and dimming amounts.
 * Both pages keep their identity while moving: each page (including its chrome) is
 * opaque, and the first frame already starts offscreen. Only the top two pages draw.
 */
@Composable
fun <T> PageStack(
    pages: List<T>,
    keyOf: (T) -> String,
    tabOf: (T) -> Int,
    searchTab: Int,
    reduceMotion: Boolean,
    gesture: PageBackGesture,
    canSwipeBack: Boolean,
    onBack: () -> Unit,
    onSettled: () -> Unit = {},
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit = {
        Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background))
    },
    content: @Composable BoxScope.(T) -> Unit,
) {
    require(pages.isNotEmpty())
    val scope = rememberCoroutineScope()
    val currentBack by rememberUpdatedState(onBack)
    val settled by rememberUpdatedState(onSettled)
    var shown by remember { mutableStateOf(pages) }
    var change by remember { mutableStateOf<PageChange<T>?>(null) }
    val fraction = remember { Animatable(1f) }
    val keys = pages.map(keyOf)
    val oldKeys = shown.map(keyOf)
    val pending = keys.last() != oldKeys.last()
    fun transition(): PageChange<T> {
        val oldTab = tabOf(shown.first())
        val newTab = tabOf(pages.first())
        val motion = pageMotion(oldKeys, keys, oldTab, newTab, searchTab)
        return PageChange(shown.last(), pages.last(), pages.getOrNull(pages.lastIndex - 1), motion,
            if (newTab > oldTab) 1f else -1f)
    }
    val pendingChange = if (pending) transition() else null
    SideEffect { if (!pending && change == null) shown = pages }
    LaunchedEffect(keys, reduceMotion) {
        if (!pending) {
            // Live data can change without changing the page (e.g. an album finishes loading).
            change = null
            shown = pages
            settled()
            return@LaunchedEffect
        }
        val next = pendingChange!!
        val start = if (next.motion == PageMotion.Pop && gesture.committed) gesture.progress else 0f
        fraction.snapTo(start)
        change = next
        shown = pages
        gesture.reset()
        if (!reduceMotion) fraction.animateTo(1f, spring(dampingRatio = 1f, stiffness = 500f))
        change = null
        settled()
    }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    // Keep destination content in the normal composition. A measurement-only
    // subcomposition must not own the reusable saved-state page subtree.
    Box(modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        val width = viewport.width.toFloat().coerceAtLeast(1f)
        val height = viewport.height.toFloat().coerceAtLeast(1f)
        val activeChange = if (reduceMotion) null else pendingChange ?: change
        val f = if (pendingChange != null) {
            if (pendingChange.motion == PageMotion.Pop && gesture.committed) gesture.progress else 0f
        } else fraction.value
        // (page, x, y, dim). Back reveals the actual previous page, including its saved scroll.
        val layers: List<Pair<T, Triple<Float, Float, Float>>> = when {
            activeChange != null -> with(activeChange) {
                when (motion) {
                    PageMotion.Push -> listOfNotNull(
                        under?.let { it to Triple(-width * .3f * f, 0f, .25f * f) },
                        to to Triple(width * (1f - f), 0f, 0f),
                    )
                    PageMotion.Pop -> listOf(to to Triple(-width * .3f * (1f - f), 0f, .25f * (1f - f)),
                        from to Triple(width * f, 0f, 0f))
                    PageMotion.Slide -> listOf(from to Triple(-direction * width * f, 0f, 0f),
                        to to Triple(direction * width * (1f - f), 0f, 0f))
                    PageMotion.Rise -> listOf(from to Triple(0f, 0f, .3f * f),
                        to to Triple(0f, height * (1f - f), 0f))
                    PageMotion.Drop -> listOf(to to Triple(0f, 0f, .3f * (1f - f)),
                        from to Triple(0f, height * f, 0f))
                }
            }
            gesture.active && pages.size > 1 && !reduceMotion -> listOf(
                pages[pages.lastIndex - 1] to Triple(-width * .3f * (1f - gesture.progress), 0f, .25f * (1f - gesture.progress)),
                pages.last() to Triple(width * gesture.progress, 0f, 0f),
            )
            else -> listOf(pages.last() to Triple(0f, 0f, 0f))
        }
        for ((page, placement) in layers) key(keyOf(page)) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationX = placement.first
                translationY = placement.second
            }) {
                background()
                CompositionLocalProvider(LocalPageSettled provides (activeChange == null && !gesture.active)) {
                    content(page)
                }
                if (placement.third > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = placement.third)))
            }
        }
        if (canSwipeBack && pages.size > 1 && activeChange == null && !reduceMotion) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(20.dp)
                .pointerInput(keys.last(), width) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragCancel = { scope.launch { gesture.cancel() } },
                        onDragEnd = {
                            if (dragged > 72.dp.toPx()) {
                                gesture.commit()
                                currentBack()
                            } else scope.launch { gesture.cancel() }
                        },
                    ) { event, amount ->
                        event.consume()
                        dragged = (dragged + amount).coerceIn(0f, width)
                        gesture.dragTo(dragged / width)
                    }
                })
        }
    }
}
