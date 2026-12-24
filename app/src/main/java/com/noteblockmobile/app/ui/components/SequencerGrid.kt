package com.noteblockmobile.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.Song
import com.noteblockmobile.app.ui.theme.StudioColors

/**
 * Scrollable Note Block Studio step sequencer grid (Layers x Ticks).
 * Supports tap-to-toggle note placement, mute toggles, beat shading, and live playhead.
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
    val vScroll = rememberScrollState()
    val cellWidth = 42.dp
    val cellHeight = 40.dp
    val headerWidth = 112.dp
    val totalTicks = maxOf(song.lengthTicks, song.actualLastTick + 4).coerceAtLeast(32)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.BgDark)
    ) {
        // Tick ruler row
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(headerWidth)
                    .height(24.dp)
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
            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                for (tick in 0 until totalTicks) {
                    val isPlayhead = tick == playheadTick
                    val isBeat = tick % 4 == 0
                    Box(
                        modifier = Modifier
                            .width(cellWidth)
                            .height(24.dp)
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

        // Layer rows
        Column(modifier = Modifier.verticalScroll(vScroll)) {
            song.layers.forEach { layer ->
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
                                width = if (isSelectedLayer) 1.dp else 0.5.dp,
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
                            imageVector = if (layer.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = "Mute layer",
                            tint = if (layer.isMuted) StudioColors.Redstone else StudioColors.TextSecondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onToggleMute(layer.id) }
                                .padding(2.dp)
                        )
                    }

                    // Scrollable grid cells
                    Row(modifier = Modifier.horizontalScroll(hScroll)) {
                        for (tick in 0 until totalTicks) {
                            val note = layer.notes[tick]
                            val isPlayhead = tick == playheadTick
                            val isBeat = tick % 4 == 0
                            val isSelectedCell = isSelectedLayer && tick == selectedTick

                            val cellBg = when {
                                note != null -> Color(note.instrument.colorHex).copy(alpha = if (layer.isMuted) 0.25f else 0.85f)
                                isPlayhead -> StudioColors.Playhead.copy(alpha = 0.14f)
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
                                            color = Color(0xFF090D14).copy(alpha = 0.8f),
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

            // Add layer button row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAddLayer() }
                    .background(StudioColors.Surface.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add Layer",
                    tint = StudioColors.Emerald,
                    modifier = Modifier.size(16.dp)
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
