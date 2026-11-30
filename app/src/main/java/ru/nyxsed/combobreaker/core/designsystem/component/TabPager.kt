package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.drop

/**
 * The pages under a [ThemedTabRow]: a swipe to the left or right opens the neighboring tab.
 *
 * The chosen tab belongs to the caller. A tab chosen in the row opens at once, without running
 * through the pages between: a page is composed only when it is seen.
 */
@Composable
fun TabPager(
    selectedIndex: Int,
    pageCount: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable PagerScope.(Int) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = selectedIndex) { pageCount }
    val currentOnSelected by rememberUpdatedState(onSelected)
    LaunchedEffect(selectedIndex) {
        if (pagerState.currentPage != selectedIndex) pagerState.scrollToPage(selectedIndex)
    }
    LaunchedEffect(pagerState) {
        // The first value is where the pager starts, not a choice of the user.
        snapshotFlow { pagerState.settledPage }.drop(1).collect { currentOnSelected(it) }
    }
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        // A short or empty page stays at the top instead of moving to the middle.
        verticalAlignment = Alignment.Top,
        pageContent = page,
    )
}
