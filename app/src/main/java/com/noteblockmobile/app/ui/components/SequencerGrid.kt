package com.noteblockmobile.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.Song
import com.noteblockmobile.app.ui.theme.StudioColors

/**
 * Virtualized Note Block Studio step sequencer grid (Layers x Ticks).
 *
 * Uses `LazyColumn` for layer virtualization and viewport-windowed horizontal rendering
 * via `BoxWithConstraints` + `derivedStateOf` so only visible tick columns are composed.
 * This keeps scrolling and playback smooth even on large imported MIDI files.
 */
@Composable
fun SequencerGrid(
    song: Song,
    selectedLayerId: Int,
    playheadTick: Int,
    selectedTick: Int,
    showClickNumbers: Boolean,
    onSelectLayer: (Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleCell: (layerId: Int, tick: Int) -> Unit,
    onAddLayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()
    val cellWidth = 44.dp
    val cellHeight = 42.dp
    val headerWidth = 116.dp
    val totalTicks = maxOf(song.lengthTicks, song.actualLastTick + 4).coerceAtLeast(32)
    val density = LocalDensity.current
    val cellWidthPx = with(density) { cellWidth.toPx() }.coerceAtLeast(1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.BgDark)
    ) {
        val gridViewportWidthPx = with(density) { (maxWidth - headerWidth).coerceAtLeast(100.dp).toPx() }
        val totalGridWidth = cellWidth * totalTicks

        // Only compose visible tick columns (+2 overscan on each side)
        val visibleRange by remember(totalTicks, gridViewportWidthPx, cellWidthPx) {
            derivedStateOf {
                val first = (hScroll.value / cellWidthPx).toInt().coerceAtLeast(0)
                val visibleCount = (gridViewportWidthPx / cellWidthPx).toInt() + 4
                val start = (first - 2).coerceAtLeast(0)
                val end = (start + visibleCount).coerceAtMost(totalTicks)
                start until end
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Tick ruler row
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(headerWidth)
                        .height(26.dp)
                        .background(StudioColors.Surface)
                        .border(0.5.dp, StudioColors.Border),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "LAYERS (${song.layers.size})",
                        color = StudioColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .horizontalScroll(hScroll)
                ) {
                    Box(modifier = Modifier.width(totalGridWidth).height(26.dp)) {
                        val startOffset = cellWidth * visibleRange.first
                        Row(modifier = Modifier.padding(start = startOffset)) {
                            for (tick in visibleRange) {
                                val isPlayhead = tick == playheadTick
                                val isBeat = tick % 4 == 0
                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .height(26.dp)
                                        .background(
                                            when {
                                                isPlayhead -> StudioColors.Playhead.copy(alpha = 0.35f)
                                                isBeat -> StudioColors.SurfaceElevated
                                                else -> StudioColors.Surface
                                            }
                                        )
                                        .border(0.5.dp, StudioColors.Border),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isBeat || isPlayhead) "${tick + 1}" else "·",
                                        color = if (isPlayhead) StudioColors.Playhead else StudioColors.TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = if (isBeat || isPlayhead) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Virtualized layer rows
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(
                    items = song.layers,
                    key = { it.id }
                ) { layer ->
                    val isSelectedLayer = layer.id == selectedLayerId
                    val instColor = Color(layer.defaultInstrument.colorHex)

                    Row(modifier = Modifier.fillMaxWidth()) {
                        // Fixed left layer header
                        Row(
                            modifier = Modifier
                                .width(headerWidth)
                                .height(cellHeight)
                                .background(if (isSelectedLayer) StudioColors.SurfaceElevated else StudioColors.Surface)
                                .border(
                                    width = if (isSelectedLayer) 1.5.dp else 0.5.dp,
                                    color = if (isSelectedLayer) instColor else StudioColors.Border
                                )
                                .clickable { onSelectLayer(layer.id) }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = layer.name,
                                    color = if (layer.isMuted) StudioColors.TextSecondary else StudioColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = layer.defaultInstrument.shortName,
                                    color = instColor,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                            Icon(
                                imageVector = if (layer.isMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (layer.isMuted) "Unmute layer" else "Mute layer",
                                tint = if (layer.isMuted) StudioColors.Redstone else StudioColors.TextSecondary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable { onToggleMute(layer.id) }
                                    .padding(2.dp)
                            )
                        }

                        // Windowed horizontal cells for this layer
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cellHeight)
                                .horizontalScroll(hScroll)
                        ) {
                            Box(modifier = Modifier.width(totalGridWidth).height(cellHeight)) {
                                val startOffset = cellWidth * visibleRange.first
                                Row(modifier = Modifier.padding(start = startOffset)) {
                                    for (tick in visibleRange) {
                                        val note = layer.notes[tick]
                                        val isPlayhead = tick == playheadTick
                                        val isBeat = tick % 4 == 0
                                        val isSelectedCell = isSelectedLayer && tick == selectedTick

                                        val cellBg = when {
                                            note != null -> Color(note.instrument.colorHex).copy(
                                                alpha = if (layer.isMuted) 0.25f else 0.88f
                                            )
                                            isPlayhead -> StudioColors.Playhead.copy(alpha = 0.16f)
                                            isBeat -> Color(0xFF171C26)
                                            else -> StudioColors.BgDark
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .height(cellHeight)
                                                .background(cellBg)
                                                .border(
                                                    width = when {
                                                        isSelectedCell -> 1.5.dp
                                                        isPlayhead -> 1.dp
                                                        else -> 0.5.dp
                                                    },
                                                    color = when {
                                                        isSelectedCell -> StudioColors.Emerald
                                                        isPlayhead -> StudioColors.Playhead
                                                        else -> StudioColors.Border.copy(alpha = 0.65f)
                                                    }
                                                )
                                                .clickable { onToggleCell(layer.id, tick) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (note != null) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = if (showClickNumbers) "${note.key}" else NoteMath.noteNameForMcKey(note.key),
                                                        color = Color(0xFF090D14),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        lineHeight = 11.sp
                                                    )
                                                    Text(
                                                        text = if (showClickNumbers) NoteMath.noteNameForMcKey(note.key) else note.instrument.shortName.take(3),
                                                        color = Color(0xFF090D14).copy(alpha = 0.82f),
                                                        fontSize = 8.sp,
                                                        lineHeight = 8.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Add layer button row
                item(key = "add_layer_footer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAddLayer() }
                            .background(StudioColors.Surface.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add Layer",
                            tint = StudioColors.Emerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Layer",
                            color = StudioColors.Emerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
