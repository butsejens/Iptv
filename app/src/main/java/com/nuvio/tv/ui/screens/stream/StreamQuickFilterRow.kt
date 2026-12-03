package com.nuvio.tv.ui.screens.stream

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.streams.StreamQuickFilter
import com.nuvio.tv.ui.components.SourceStatusFilterChip
import com.nuvio.tv.ui.theme.NuvioTheme

@StringRes
private fun StreamQuickFilter.label(): Int = when (this) {
    StreamQuickFilter.UHD -> R.string.stream_quick_filter_uhd
    StreamQuickFilter.FULL_HD -> R.string.stream_quick_filter_full_hd
    StreamQuickFilter.HDR -> R.string.stream_quick_filter_hdr
    StreamQuickFilter.DUTCH_AUDIO -> R.string.stream_quick_filter_dutch_audio
    StreamQuickFilter.DUTCH_SUBS -> R.string.stream_quick_filter_dutch_subs
    StreamQuickFilter.CACHED -> R.string.stream_quick_filter_cached
}

/** One row of on/off chips (4K, NL-audio, In cache…); several can be on at once. */
@Composable
internal fun StreamQuickFilterRow(
    filters: List<StreamQuickFilter>,
    active: Set<StreamQuickFilter>,
    onToggle: (StreamQuickFilter) -> Unit,
    firstChipFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
        contentPadding = PaddingValues(horizontal = NuvioTheme.spacing.xs)
    ) {
        items(filters, key = { it.name }) { filter ->
            SourceStatusFilterChip(
                name = stringResource(filter.label()),
                isSelected = filter in active,
                onClick = { onToggle(filter) },
                modifier = if (filter == filters.first()) Modifier.focusRequester(firstChipFocusRequester) else Modifier
            )
        }
    }
}
