package ru.nyxsed.combobreaker.feature.deckcoach.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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

/** A small translucent list of chapters, gone after a pause in scrolling. */
@Composable
fun ChapterSelector(
    state: ChapterSelectorState,
    chapters: List<CoachChapter>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val panelScroll = rememberScrollState()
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
            modifier = Modifier.testTag(CoachReportTestTags.CHAPTERS),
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
private val FastFling = 1500.dp

private const val HideAfterMillis = 2_000L
