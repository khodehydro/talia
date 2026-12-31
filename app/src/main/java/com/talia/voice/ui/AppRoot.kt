package com.talia.voice.ui

import android.content.Intent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.intStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.RecordingBus
import com.talia.voice.R
import com.talia.voice.service.RecordService
import com.talia.voice.ui.library.LibraryScreen
import com.talia.voice.ui.models.ModelsScreen
import com.talia.voice.ui.record.RecordScreen
import kotlinx.coroutines.launch

private val TabBg = Color(0xFF1C1C1E)
private val TabActive = Color(0xFFF2F2F7)
private val TabActiveText = Color(0xFF000000)
private val TabIdleText = Color(0xFF98989F)

/**
 * Studio navigation: no bottom bar — a compact segmented tab sits at the top
 * and the pages live in a HorizontalPager, so swiping (with animation) moves
 * between them. Swiping away from the record page auto-pauses an ongoing
 * recording.
 */
@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val phase by RecordingBus.phase.collectAsStateWithLifecycle()

    val pagerState = rememberPagerState(initialPage = 0) { 3 }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != 0 && phase == RecordingBus.Phase.Recording) {
            ctx.startService(Intent(ctx, RecordService::class.java).setAction(RecordService.ACTION_PAUSE))
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        StudioTabs(selected = pagerState.currentPage) { page ->
            scope.launch { pagerState.animateScrollToPage(page) }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
            beyondViewportPageCount = 2, // keep the record screen alive while browsing
        ) { page ->
            when (page) {
                0 -> RecordScreen(
                    onGoTo = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
                    phase = phase,
                )
                1 -> LibraryScreen()
                else -> ModelsScreen()
            }
        }
    }
}

@Composable
private fun StudioTabs(selected: Int, onSelect: (Int) -> Unit) {
    val tabs: List<Pair<ImageVector, Int>> = listOf(
        Icons.Filled.GraphicEq to R.string.tab_record,
        Icons.Filled.LibraryMusic to R.string.tab_library,
        Icons.Filled.CloudDownload to R.string.tab_models,
    )
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val itemW = (widthPx / tabs.size).takeIf { it > 0 }
        ?.let { with(density) { it.toDp() } }
        ?: 0.dp
    val indicatorX by animateDpAsState(targetValue = itemW * selected, label = "tabIndicator")

    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(TabBg)
            .onSizeChanged { widthPx = it.width }
    ) {
        if (itemW > 0.dp) {
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(itemW)
                    .fillMaxHeight()
                    .padding(5.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(TabActive)
            )
        }
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, (icon, label) ->
                val active = i == selected
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(i) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        icon, contentDescription = null,
                        tint = if (active) TabActiveText else TabIdleText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        stringResource(label),
                        color = if (active) TabActiveText else TabIdleText,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
