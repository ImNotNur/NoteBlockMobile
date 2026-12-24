package com.noteblockmobile.app

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noteblockmobile.app.ui.NoteBlockViewModel
import com.noteblockmobile.app.ui.StudioScreen
import com.noteblockmobile.app.ui.theme.NoteBlockMobileTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NoteBlockMobileTheme {
                val vm: NoteBlockViewModel = viewModel()
                val state by vm.uiState.collectAsState()
                val context = LocalContext.current

                // Pick .mid MIDI file via Android Storage Access Framework
                val midiPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        val name = queryFileName(uri) ?: "imported.mid"
                        vm.loadMidiFromUri(context, uri, name)
                    }
                }

                // Export Bedrock flat world .mcworld
                val mcWorldSaverLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/octet-stream")
                ) { uri: Uri? ->
                    if (uri != null) {
                        vm.exportMcWorldToUri(context, uri)
                    }
                }

                // Export Open Note Block Studio .nbs
                val nbsSaverLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/octet-stream")
                ) { uri: Uri? ->
                    if (uri != null) {
                        vm.exportNbsToUri(context, uri)
                    }
                }

                StudioScreen(
                    state = state,
                    onTogglePlay = vm::togglePlayback,
                    onRewind = vm::rewind,
                    onToggleRecord = vm::toggleRecordMode,
                    onToggleLoop = vm::toggleLoop,
                    onToggleClicks = vm::toggleClickNumbers,
                    onUndo = vm::undo,
                    onRedo = vm::redo,
                    onTempoChange = vm::updateTempo,
                    onSelectInstrument = vm::selectInstrument,
                    onSelectLayer = vm::selectLayer,
                    onToggleMute = vm::toggleLayerMute,
                    onToggleCell = vm::toggleCell,
                    onAddLayer = vm::addLayer,
                    onPianoKeyPress = vm::onPianoKeyPress,
                    onShiftOctave = vm::shiftOctavePreview,
                    onPickMidiFile = {
                        midiPickerLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "application/octet-stream", "*/*"))
                    },
                    onOpenExport = { vm.setShowExportDialog(true) },
                    onOpenSettings = { vm.setShowSettingsDialog(true) },
                    onDismissBanner = vm::dismissBanner,
                    onDismissMidiDialog = { vm.setShowMidiDialog(false) },
                    onConvertMidi = vm::applyMidiConversion,
                    onDismissExportDialog = { vm.setShowExportDialog(false) },
                    onExportMcWorld = {
                        val safeName = sanitizeFilename(state.song.title)
                        mcWorldSaverLauncher.launch("$safeName.mcworld")
                    },
                    onExportNbs = {
                        val safeName = sanitizeFilename(state.song.title)
                        nbsSaverLauncher.launch("$safeName.nbs")
                    },
                    onDismissSettingsDialog = { vm.setShowSettingsDialog(false) },
                    onSaveSettings = vm::updateSongMetadata,
                    onLoadDemo = vm::loadDemoSong,
                    onClearSong = vm::clearSong
                )
            }
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
        }
    }

    private fun sanitizeFilename(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9._-]+"), "_").ifBlank { "noteblock_song" }
}
