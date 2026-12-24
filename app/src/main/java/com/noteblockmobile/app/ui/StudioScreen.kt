package com.noteblockmobile.app.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.OctaveLimitMode
import com.noteblockmobile.app.ui.components.ExportDialog
import com.noteblockmobile.app.ui.components.InstrumentBar
import com.noteblockmobile.app.ui.components.MidiImportDialog
import com.noteblockmobile.app.ui.components.PianoKeyboard
import com.noteblockmobile.app.ui.components.SequencerGrid
import com.noteblockmobile.app.ui.components.SongSettingsDialog
import com.noteblockmobile.app.ui.theme.StudioColors

/**
 * NoteBlock Mobile v2 StudioScreen.
 * Designed for clarity on both phones and 11"+ landscape tablets:
 * - Clearly labeled action pills (Play/Pause, Rec, Loop, Import MIDI, Export, Settings)
 * - Live workflow hint bar (so tapping grid vs recording with piano is immediately obvious)
 * - Virtualized SequencerGrid for 60fps large-song performance
 * - Adaptive 25-key piano bed
 */
@Composable
fun StudioScreen(
    state: StudioUiState,
    onTogglePlay: () -> Unit,
    onRewind: () -> Unit,
    onToggleRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleClicks: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTempoChange: (Float) -> Unit,
    onSelectInstrument: (Instrument) -> Unit,
    onSelectLayer: (Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleCell: (Int, Int) -> Unit,
    onAddLayer: () -> Unit,
    onPianoKeyPress: (Int) -> Unit,
    onShiftOctave: (Int) -> Unit,
    onPickMidiFile: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onDismissMidiDialog: () -> Unit,
    onConvertMidi: (OctaveLimitMode, Float, Boolean) -> Unit,
    onDismissExportDialog: () -> Unit,
    onExportMcWorld: () -> Unit,
    onExportNbs: () -> Unit,
    onDismissSettingsDialog: () -> Unit,
    onSaveSettings: (String, String, Int) -> Unit,
    onLoadDemo: () -> Unit,
    onClearSong: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgDark)
    ) {
        // Top Transport & Action Toolbar (clear labeled buttons)
        TopTransportBar(
            state = state,
            isLandscape = isLandscape,
            onTogglePlay = onTogglePlay,
            onRewind = onRewind,
            onToggleRecord = onToggleRecord,
            onToggleLoop = onToggleLoop,
            onToggleClicks = onToggleClicks,
            onUndo = onUndo,
            onRedo = onRedo,
            onTempoChange = onTempoChange,
            onPickMidiFile = onPickMidiFile,
            onOpenExport = onOpenExport,
            onOpenSettings = onOpenSettings
        )

        // Optional status notification banner
        AnimatedVisibility(visible = state.statusBanner != null) {
            state.statusBanner?.let { msg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.Emerald.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        color = StudioColors.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onDismissBanner() }
                    )
                }
            }
        }

        // Instrument selector strip (all 16 Minecraft note block sounds)
        InstrumentBar(
            selectedInstrument = state.selectedInstrument,
            onSelect = onSelectInstrument
        )

        // Clear contextual hint bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (state.isRecordMode) StudioColors.Redstone.copy(alpha = 0.15f) else StudioColors.SurfaceElevated.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.isRecordMode) {
                    "● RECORDING — Tap piano keys to write notes on tick ${if (state.isPlaying) state.playheadTick + 1 else state.selectedTick + 1}"
                } else {
                    "Tap any grid cell to place/erase ${state.selectedInstrument.shortName} · Key ${state.activeKey} (${NoteMath.noteNameForMcKey(state.activeKey)})"
                },
                color = if (state.isRecordMode) StudioColors.Redstone else StudioColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (state.isRecordMode) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        HorizontalDivider(color = StudioColors.Border, thickness = 1.dp)

        // Virtualized Sequencer Grid
        SequencerGrid(
            song = state.song,
            selectedLayerId = state.selectedLayerId,
            playheadTick = state.playheadTick,
            selectedTick = state.selectedTick,
            showClickNumbers = state.showClickNumbers,
            onSelectLayer = onSelectLayer,
            onToggleMute = onToggleMute,
            onToggleCell = onToggleCell,
            onAddLayer = onAddLayer,
            modifier = Modifier.weight(if (isLandscape) 0.56f else 0.60f)
        )

        HorizontalDivider(color = StudioColors.Border, thickness = 1.dp)

        // Playable 25-key piano
        PianoKeyboard(
            activeKey = state.activeKey,
            selectedInstrument = state.selectedInstrument,
            showClickNumbers = state.showClickNumbers,
            octavePreviewShift = state.octavePreviewShift,
            whiteKeyWidth = if (isLandscape) 50.dp else 38.dp,
            keyboardHeight = if (isLandscape) 132.dp else 156.dp,
            onKeyPress = onPianoKeyPress,
            onShiftOctave = onShiftOctave
        )
    }

    // Dialogs
    if (state.showMidiDialog && state.pendingMidi != null) {
        MidiImportDialog(
            midi = state.pendingMidi,
            fileName = state.pendingMidiName,
            defaultTps = state.song.tempoTps,
            onDismiss = onDismissMidiDialog,
            onConvert = onConvertMidi
        )
    }

    if (state.showExportDialog) {
        ExportDialog(
            song = state.song,
            onDismiss = onDismissExportDialog,
            onExportMcWorld = onExportMcWorld,
            onExportNbs = onExportNbs
        )
    }

    if (state.showSettingsDialog) {
        SongSettingsDialog(
            song = state.song,
            onDismiss = onDismissSettingsDialog,
            onSave = onSaveSettings,
            onLoadDemo = onLoadDemo,
            onClear = onClearSong
        )
    }
}

@Composable
private fun TopTransportBar(
    state: StudioUiState,
    isLandscape: Boolean,
    onTogglePlay: () -> Unit,
    onRewind: () -> Unit,
    onToggleRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleClicks: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTempoChange: (Float) -> Unit,
    onPickMidiFile: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioColors.Surface)
            .padding(horizontal = 10.dp, vertical = if (isLandscape) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Primary row: Title + Play/Pause/Rec/Loop + File Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Brand + Song Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenSettings() }
                    .padding(end = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.Emerald.copy(alpha = 0.2f))
                        .border(1.dp, StudioColors.Emerald, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = StudioColors.Emerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = state.song.title,
                        color = StudioColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${"%.1f".format(state.song.tempoTps)} TPS · Tick ${state.playheadTick + 1}/${state.song.lengthTicks}",
                        color = StudioColors.TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }

            // Transport Pills
            ActionPill(
                icon = Icons.Filled.SkipPrevious,
                label = "Start",
                accent = StudioColors.TextPrimary,
                filled = false,
                onClick = onRewind
            )
            ActionPill(
                icon = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                label = if (state.isPlaying) "Pause" else "Play",
                accent = if (state.isPlaying) StudioColors.Playhead else StudioColors.Emerald,
                filled = true,
                onClick = onTogglePlay
            )
            ActionPill(
                icon = Icons.Filled.FiberManualRecord,
                label = "Rec",
                accent = if (state.isRecordMode) StudioColors.Redstone else StudioColors.TextSecondary,
                filled = state.isRecordMode,
                onClick = onToggleRecord
            )
            ActionPill(
                icon = Icons.Filled.Loop,
                label = "Loop",
                accent = if (state.song.loopEnabled) StudioColors.Emerald else StudioColors.TextSecondary,
                filled = state.song.loopEnabled,
                onClick = onToggleLoop
            )

            // File Action Pills
            ActionPill(
                icon = Icons.Filled.UploadFile,
                label = "Import MIDI",
                accent = StudioColors.Diamond,
                filled = false,
                onClick = onPickMidiFile
            )
            ActionPill(
                icon = Icons.Filled.Download,
                label = "Export",
                accent = StudioColors.Gold,
                filled = false,
                onClick = onOpenExport
            )
            ActionPill(
                icon = Icons.Filled.Settings,
                label = "Settings",
                accent = StudioColors.TextSecondary,
                filled = false,
                onClick = onOpenSettings
            )
        }

        // Secondary row: Undo/Redo, click labels toggle, and Tempo slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onUndo, enabled = state.canUndo, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    "Undo",
                    tint = if (state.canUndo) StudioColors.TextPrimary else StudioColors.TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onRedo, enabled = state.canRedo, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    "Redo",
                    tint = if (state.canRedo) StudioColors.TextPrimary else StudioColors.TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.showClickNumbers) StudioColors.SurfaceElevated else StudioColors.BgDark)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                    .clickable { onToggleClicks() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (state.showClickNumbers) "Labels: 0–24 Clicks" else "Labels: Note Names",
                    color = StudioColors.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Tempo",
                color = StudioColors.TextSecondary,
                fontSize = 11.sp
            )
            Slider(
                value = state.song.tempoTps,
                onValueChange = onTempoChange,
                valueRange = 2f..20f,
                modifier = Modifier
                    .width(if (isLandscape) 180.dp else 130.dp)
                    .height(24.dp)
            )
            Text(
                text = "${"%.1f".format(state.song.tempoTps)} TPS (${(state.song.tempoTps * 15).toInt()} BPM)",
                color = StudioColors.Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    filled: Boolean,
    onClick: () -> Unit
) {
    val bg = if (filled) accent.copy(alpha = 0.22f) else StudioColors.SurfaceElevated
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (filled) accent else StudioColors.Border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = if (filled) StudioColors.TextPrimary else accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
