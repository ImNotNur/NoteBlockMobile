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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.OctaveLimitMode
import com.noteblockmobile.app.ui.components.ExportDialog
import com.noteblockmobile.app.ui.components.InstrumentBar
import com.noteblockmobile.app.ui.components.MidiImportDialog
import com.noteblockmobile.app.ui.components.PianoKeyboard
import com.noteblockmobile.app.ui.components.SequencerGrid
import com.noteblockmobile.app.ui.components.SongSettingsDialog
import com.noteblockmobile.app.ui.theme.StudioColors

/**
 * Main adaptive studio screen supporting BOTH Portrait and Landscape phone/tablet layouts:
 * - Portrait: Top transport bar -> Instrument strip -> Sequencer grid -> Bottom 25-key piano
 * - Landscape: Compact single-row transport bar -> Split Sequencer + taller wide piano bed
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
        // Top Transport & Action Toolbar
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
                        .padding(horizontal = 12.dp, vertical = 5.dp),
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

        HorizontalDivider(color = StudioColors.Border, thickness = 1.dp)

        // Adaptive workspace body: Sequencer + Piano tuned for Portrait vs Landscape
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
            modifier = Modifier.weight(if (isLandscape) 0.56f else 0.62f)
        )

        HorizontalDivider(color = StudioColors.Border, thickness = 1.dp)

        PianoKeyboard(
            activeKey = state.activeKey,
            selectedInstrument = state.selectedInstrument,
            showClickNumbers = state.showClickNumbers,
            octavePreviewShift = state.octavePreviewShift,
            whiteKeyWidth = if (isLandscape) 48.dp else 38.dp,
            keyboardHeight = if (isLandscape) 128.dp else 156.dp,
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
            .padding(horizontal = 8.dp, vertical = if (isLandscape) 2.dp else 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Song title & icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenSettings() }
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.Emerald.copy(alpha = 0.2f))
                        .border(1.dp, StudioColors.Emerald, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = StudioColors.Emerald,
                        modifier = Modifier.size(16.dp)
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

            // Transport controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = onRewind, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.SkipPrevious, "Rewind", tint = StudioColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (state.isPlaying) StudioColors.Playhead else StudioColors.Emerald)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color(0xFF062111),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onToggleRecord, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.FiberManualRecord,
                        "Record",
                        tint = if (state.isRecordMode) StudioColors.Redstone else StudioColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleLoop, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.Loop,
                        "Loop",
                        tint = if (state.song.loopEnabled) StudioColors.Emerald else StudioColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onPickMidiFile, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.UploadFile, "Import MIDI", tint = StudioColors.Diamond, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenExport, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Download, "Export", tint = StudioColors.Gold, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Settings, "Settings", tint = StudioColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Secondary compact row: Undo/Redo, click labels toggle, and Tempo slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onUndo, enabled = state.canUndo, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Filled.Undo,
                    "Undo",
                    tint = if (state.canUndo) StudioColors.TextPrimary else StudioColors.TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(onClick = onRedo, enabled = state.canRedo, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Filled.Redo,
                    "Redo",
                    tint = if (state.canRedo) StudioColors.TextPrimary else StudioColors.TextSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.showClickNumbers) StudioColors.SurfaceElevated else StudioColors.BgDark)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                    .clickable { onToggleClicks() }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (state.showClickNumbers) "0–24 Clicks" else "Note Names",
                    color = StudioColors.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Tempo",
                color = StudioColors.TextSecondary,
                fontSize = 10.sp
            )
            Slider(
                value = state.song.tempoTps,
                onValueChange = onTempoChange,
                valueRange = 2f..20f,
                modifier = Modifier
                    .width(if (isLandscape) 160.dp else 130.dp)
                    .height(24.dp)
            )
            Text(
                text = "${(state.song.tempoTps * 15).toInt()} BPM",
                color = StudioColors.Gold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
