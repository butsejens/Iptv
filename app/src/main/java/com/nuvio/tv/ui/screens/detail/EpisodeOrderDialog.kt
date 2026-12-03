package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.episodeorder.EpisodeOrderOption
import com.nuvio.tv.core.episodeorder.EpisodeOrders
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch

/** "tt…" or "tmdb:…" for a series TMDB can look up; null for movies, other catalogs, or no TMDB key. */
internal fun episodeOrderKey(meta: Meta): String? {
    if (!EpisodeOrders.isAvailable) return null
    if (meta.apiType != "series" && meta.apiType != "tv") return null
    return meta.imdbId?.takeIf { it.startsWith("tt") }
        ?: meta.id.takeIf { it.startsWith("tt") }
        ?: meta.id.takeIf { it.startsWith("tmdb:") }
}

@Composable
internal fun EpisodeOrderDialog(seriesKey: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chosen by EpisodeOrders.chosen(context).collectAsState()
    val current = chosen[seriesKey]
    val options by produceState<List<EpisodeOrderOption>?>(null, seriesKey) { value = EpisodeOrders.options(seriesKey) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    fun pick(option: EpisodeOrderOption?) {
        if (busy) return
        if (option == null) {
            EpisodeOrders.clear(context, seriesKey)
            onDismiss()
            return
        }
        busy = true
        failed = false
        scope.launch {
            val saved = EpisodeOrders.choose(context, seriesKey, option)
            busy = false
            if (saved) onDismiss() else failed = true
        }
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.episode_order_title),
        subtitle = stringResource(R.string.episode_order_subtitle),
        width = 460.dp
    ) {
        val loaded = options
        LaunchedEffect(loaded != null) { if (loaded != null) focusRequester.requestFocusAfterFrames() }
        if (loaded == null) {
            Text(stringResource(R.string.episode_order_loading))
            return@NuvioDialog
        }
        // Focus starts on the order in use, so OK by accident changes nothing.
        val currentListed = current != null && loaded.any { it.groupId == current.groupId }
        OrderButton(
            label = stringResource(R.string.episode_order_default),
            selected = current == null,
            enabled = !busy,
            modifier = if (!currentListed) Modifier.focusRequester(focusRequester) else Modifier,
            onClick = { pick(null) }
        )
        loaded.forEach { option ->
            val selected = current?.groupId == option.groupId
            OrderButton(
                label = option.name + " · " + stringResource(R.string.episode_order_count, option.episodeCount),
                selected = selected,
                enabled = !busy,
                modifier = if (selected) Modifier.focusRequester(focusRequester) else Modifier,
                onClick = { pick(option) }
            )
        }
        if (loaded.isEmpty()) Text(stringResource(R.string.episode_order_none))
        if (failed) Text(stringResource(R.string.episode_order_failed), color = NuvioTheme.colors.Error)
    }
}

@Composable
private fun OrderButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        colors = ButtonDefaults.colors(
            containerColor = if (selected) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.BackgroundCard,
            contentColor = if (selected) NuvioTheme.colors.BackgroundCard else NuvioTheme.colors.TextPrimary
        )
    ) {
        Text((if (selected) "✓  " else "") + label)
    }
}
