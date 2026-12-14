package ru.nyxsed.combobreaker.feature.deckcoach.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

/** A part of a long page that can be jumped to: its heading and the list item it starts with. */
data class CoachChapter(val titleRes: Int, val itemIndex: Int)

/** Counts the items put into a list, so that a chapter knows where it starts. */
class ChapterListScope(
    private val list: LazyListScope,
    private val chapters: MutableList<CoachChapter>,
) : LazyListScope by list {
    private var count = 0

    init {
        chapters.clear()
    }

    /** The next item is the first one of this chapter. */
    fun chapter(titleRes: Int) {
        chapters += CoachChapter(titleRes, count)
    }

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        count++
        list.item(key, contentType, content)
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        this.count += count
        list.items(count, key, contentType, itemContent)
    }
}

/**
 * The chapter being read: the last one that has reached the top. At the very end of the list the
 * last chapters cannot get there, so the last one is taken. `-1` above the first chapter.
 */
fun currentChapter(chapters: List<CoachChapter>, firstVisibleItem: Int, isAtEnd: Boolean): Int =
    if (isAtEnd) chapters.lastIndex else chapters.indexOfLast { it.itemIndex <= firstVisibleItem }

/** Shows the chapter selector when the list is flung fast. */
class ChapterSelectorState(private val minVelocity: Float) : NestedScrollConnection {
    var isVisible by mutableStateOf(false)
        internal set

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (abs(available.y) >= minVelocity) isVisible = true
        return Velocity.Zero
    }
}

@Composable
fun rememberChapterSelectorState(): ChapterSelectorState {
    val minVelocity = with(LocalDensity.current) { FastFling.toPx() }
    return remember(minVelocity) { ChapterSelectorState(minVelocity) }
}

/**
 * Scrolls the report with a swipe that started on the selector: the selector takes what it needs
 * for itself and lets the rest through, so the page does not freeze under the finger. Nested
 * scroll deltas point with the finger, while the list's raw delta points with the content, hence
 * the minus sign.
 */
private class ReportScrollForwarder(
    private val listState: LazyListState,
    private val density: Density,
) : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val scrolled = listState.dispatchRawDelta(-available.y)
        return Offset(0f, -scrolled)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (abs(available.y) > 1f) {
            var lastValue = 0f
            AnimationState(initialValue = 0f, initialVelocity = -available.y).animateDecay(
                splineBasedDecay(density),
            ) {
                val delta = value - lastValue
                lastValue = value
                if (abs(delta - listState.dispatchRawDelta(delta)) > 0.5f) cancelAnimation()
            }
        }
        return available
    }
}

@Composable
private fun rememberReportScrollForwarder(listState: LazyListState): ReportScrollForwarder {
    val density = LocalDensity.current
    return remember(listState, density) { ReportScrollForwarder(listState, density) }
}

/** A small translucent list of chapters, gone after a short pause in scrolling. */
@Composable
fun ChapterSelector(
    state: ChapterSelectorState,
    chapters: List<CoachChapter>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val panelScroll = rememberScrollState()
    val forwarder = rememberReportScrollForwarder(listState)
    val isBusy = listState.isScrollInProgress || panelScroll.isScrollInProgress
    LaunchedEffect(state.isVisible, isBusy) {
        if (state.isVisible && !isBusy) {
            delay(HideAfterMillis)
            state.isVisible = false
        }
    }
    AnimatedVisibility(state.isVisible, modifier, enter = fadeIn(), exit = fadeOut()) {
        val current = currentChapter(chapters, listState.firstVisibleItemIndex, !listState.canScrollForward)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .nestedScroll(forwarder)
                .testTag(CoachReportTestTags.CHAPTERS),
        ) {
            Column(
                Modifier
                    .widthIn(max = 140.dp)
                    .width(IntrinsicSize.Max)
                    .heightIn(max = 480.dp)
                    .verticalScroll(panelScroll)
                    .padding(vertical = Spacing.xs),
            ) {
                chapters.forEachIndexed { index, chapter ->
                    Text(
                        stringResource(chapter.titleRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (index == current) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                state.isVisible = false
                                scope.launch { listState.scrollToItem(chapter.itemIndex) }
                            }
                            .padding(horizontal = Spacing.m, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Speed of a fling, per second, from which the reader is taken to be looking for a place. */
private val FastFling = 5_000.dp

private const val HideAfterMillis = 1_200L
