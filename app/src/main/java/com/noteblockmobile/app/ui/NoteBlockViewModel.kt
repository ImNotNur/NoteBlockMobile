package com.noteblockmobile.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noteblockmobile.app.audio.AudioEngine
import com.noteblockmobile.app.export.McWorldExporter
import com.noteblockmobile.app.export.NbsExporter
import com.noteblockmobile.app.midi.MidiConversionOptions
import com.noteblockmobile.app.midi.MidiConversionReport
import com.noteblockmobile.app.midi.MidiConverter
import com.noteblockmobile.app.midi.MidiParser
import com.noteblockmobile.app.midi.MidiSong
import com.noteblockmobile.app.model.DemoSongs
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.Layer
import com.noteblockmobile.app.model.NoteEvent
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.OctaveLimitMode
import com.noteblockmobile.app.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StudioUiState(
    val song: Song = DemoSongs.starterCalmLoop(),
    val selectedLayerId: Int = 0,
    val selectedInstrument: Instrument = Instrument.HARP,
    val activeKey: Int = 12, // F#4 default click 12
    val selectedTick: Int = 0,
    val playheadTick: Int = 0,
    val isPlaying: Boolean = false,
    val isRecordMode: Boolean = false,
    val showClickNumbers: Boolean = true,
    val octavePreviewShift: Int = 0, // -1, 0, +1 for extended preview outside MC limit
    val statusBanner: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val pendingMidi: MidiSong? = null,
    val pendingMidiName: String = "",
    val lastMidiReport: MidiConversionReport? = null,
    val showMidiDialog: Boolean = false,
    val showExportDialog: Boolean = false,
    val showSettingsDialog: Boolean = false
)

class NoteBlockViewModel(application: Application) : AndroidViewModel(application) {
    private val audioEngine = AudioEngine(application.applicationContext)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<Song>()
    private val redoStack = ArrayDeque<Song>()
    private var playbackJob: Job? = null

    init {
        audioEngine.start()
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        audioEngine.release()
    }

    private fun pushUndoSnapshot(current: Song) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(current)
        redoStack.clear()
    }

    fun selectInstrument(instrument: Instrument) {
        _uiState.update { state ->
            val updatedLayers = state.song.layers.map {
                if (it.id == state.selectedLayerId) it.copy(defaultInstrument = instrument) else it
            }
            state.copy(
                selectedInstrument = instrument,
                song = state.song.copy(layers = updatedLayers)
            )
        }
        audioEngine.playNote(instrument, _uiState.value.activeKey, 0.85f)
    }

    fun selectLayer(layerId: Int) {
        _uiState.update { state ->
            val layer = state.song.layers.firstOrNull { it.id == layerId }
            state.copy(
                selectedLayerId = layerId,
                selectedInstrument = layer?.defaultInstrument ?: state.selectedInstrument
            )
        }
    }

    fun addLayer() {
        _uiState.update { state ->
            pushUndoSnapshot(state.song)
            val nextId = (state.song.layers.maxOfOrNull { it.id } ?: -1) + 1
            val newLayer = Layer(
                id = nextId,
                name = "Layer ${state.song.layers.size + 1}",
                defaultInstrument = state.selectedInstrument
            )
            state.copy(
                song = state.song.copy(layers = state.song.layers + newLayer),
                selectedLayerId = nextId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
    }

    fun toggleLayerMute(layerId: Int) {
        _uiState.update { state ->
            val layers = state.song.layers.map {
                if (it.id == layerId) it.copy(isMuted = !it.isMuted) else it
            }
            state.copy(song = state.song.copy(layers = layers))
        }
    }

    fun onPianoKeyPress(mcKey: Int) {
        val state = _uiState.value
        val shiftedKey = mcKey + (state.octavePreviewShift * 12)
        val playableKey = shiftedKey.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)

        // Audition the exact key pressed (allowing extended preview above/below F#3..F#5)
        audioEngine.playNote(state.selectedInstrument, shiftedKey, 1.0f)

        _uiState.update { current ->
            if (!current.isRecordMode) {
                current.copy(activeKey = playableKey)
            } else {
                pushUndoSnapshot(current.song)
                val targetTick = if (current.isPlaying) current.playheadTick else current.selectedTick
                val noteEvent = NoteEvent(key = playableKey, instrument = current.selectedInstrument)
                val updatedLayers = current.song.layers.map { layer ->
                    if (layer.id == current.selectedLayerId) {
                        layer.copy(notes = layer.notes + (targetTick to noteEvent))
                    } else layer
                }
                val newLen = maxOf(current.song.lengthTicks, targetTick + 4)
                val nextTick = if (current.isPlaying) current.selectedTick else (targetTick + 1)
                current.copy(
                    activeKey = playableKey,
                    selectedTick = nextTick,
                    song = current.song.copy(layers = updatedLayers, lengthTicks = newLen),
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = false
                )
            }
        }
    }

    fun toggleCell(layerId: Int, tick: Int) {
        _uiState.update { state ->
            pushUndoSnapshot(state.song)
            val updatedLayers = state.song.layers.map { layer ->
                if (layer.id != layerId) {
                    layer
                } else {
                    val existing = layer.notes[tick]
                    val newNotes = if (existing != null && existing.key == state.activeKey && existing.instrument == state.selectedInstrument) {
                        layer.notes - tick
                    } else {
                        val event = NoteEvent(key = state.activeKey, instrument = state.selectedInstrument)
                        audioEngine.playNote(event.instrument, event.key, (layer.volume / 100f))
                        layer.notes + (tick to event)
                    }
                    layer.copy(notes = newNotes)
                }
            }
            val newLen = maxOf(state.song.lengthTicks, tick + 4)
            state.copy(
                selectedLayerId = layerId,
                selectedTick = tick,
                song = state.song.copy(layers = updatedLayers, lengthTicks = newLen),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
    }

    fun shiftOctavePreview(delta: Int) {
        _uiState.update { it.copy(octavePreviewShift = (it.octavePreviewShift + delta).coerceIn(-1, 1)) }
    }

    fun toggleRecordMode() {
        _uiState.update {
            it.copy(
                isRecordMode = !it.isRecordMode,
                statusBanner = if (!it.isRecordMode) "Record ON — tap piano keys to place notes" else "Record OFF"
            )
        }
    }

    fun toggleClickNumbers() {
        _uiState.update { it.copy(showClickNumbers = !it.showClickNumbers) }
    }

    fun toggleLoop() {
        _uiState.update { it.copy(song = it.song.copy(loopEnabled = !it.song.loopEnabled)) }
    }

    fun updateTempo(tps: Float) {
        val clamped = tps.coerceIn(2.0f, 20.0f)
        _uiState.update { it.copy(song = it.song.copy(tempoTps = clamped)) }
    }

    fun updateSongMetadata(title: String, author: String, lengthTicks: Int) {
        _uiState.update {
            it.copy(
                song = it.song.copy(
                    title = title.ifBlank { "Untitled Song" },
                    author = author,
                    lengthTicks = lengthTicks.coerceIn(16, 2048)
                ),
                showSettingsDialog = false
            )
        }
    }

    fun clearSong() {
        _uiState.update { state ->
            pushUndoSnapshot(state.song)
            val cleared = state.song.layers.map { it.copy(notes = emptyMap()) }
            state.copy(
                song = state.song.copy(layers = cleared, title = "New Song"),
                playheadTick = 0,
                selectedTick = 0,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                statusBanner = "Cleared all notes"
            )
        }
    }

    fun loadDemoSong() {
        _uiState.update { state ->
            pushUndoSnapshot(state.song)
            state.copy(
                song = DemoSongs.starterCalmLoop(),
                playheadTick = 0,
                selectedTick = 0,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                statusBanner = "Loaded Redstone Morning demo"
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        _uiState.update { state ->
            redoStack.addLast(state.song)
            val prev = undoStack.removeLast()
            state.copy(
                song = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        _uiState.update { state ->
            undoStack.addLast(state.song)
            val next = redoStack.removeLast()
            state.copy(
                song = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = true) }

        playbackJob = viewModelScope.launch(Dispatchers.Default) {
            var tick = _uiState.value.playheadTick
            while (true) {
                val state = _uiState.value
                if (!state.isPlaying) break

                val song = state.song
                val endTick = maxOf(song.lengthTicks - 1, song.actualLastTick)
                if (tick > endTick) {
                    if (song.loopEnabled) {
                        tick = 0
                    } else {
                        _uiState.update { it.copy(isPlaying = false, playheadTick = 0) }
                        break
                    }
                }

                // Play all active notes on this tick
                val anySolo = song.layers.any { it.isSolo }
                for (layer in song.layers) {
                    if (layer.isMuted || (anySolo && !layer.isSolo)) continue
                    val note = layer.notes[tick] ?: continue
                    val vol = (layer.volume / 100f) * (note.velocity / 100f)
                    audioEngine.playNote(note.instrument, note.key, vol)
                }

                _uiState.update { it.copy(playheadTick = tick) }
                val delayMs = (1000.0 / song.tempoTps.coerceIn(1f, 20f)).toLong().coerceAtLeast(30L)
                delay(delayMs)
                tick++
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioEngine.stopAllVoices()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun rewind() {
        _uiState.update { it.copy(playheadTick = 0, selectedTick = 0) }
    }

    // --- Dialog controls ---
    fun setShowMidiDialog(show: Boolean) = _uiState.update { it.copy(showMidiDialog = show) }
    fun setShowExportDialog(show: Boolean) = _uiState.update { it.copy(showExportDialog = show) }
    fun setShowSettingsDialog(show: Boolean) = _uiState.update { it.copy(showSettingsDialog = show) }
    fun dismissBanner() = _uiState.update { it.copy(statusBanner = null) }

    // --- MIDI Import & Octave Conversion ---
    fun loadMidiFromUri(context: Context, uri: Uri, displayName: String) {
        viewModelScope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { MidiParser.parse(it) }
                        ?: error("Could not open MIDI file")
                }
                _uiState.update {
                    it.copy(
                        pendingMidi = parsed,
                        pendingMidiName = displayName.substringBeforeLast("."),
                        showMidiDialog = true,
                        statusBanner = "Parsed MIDI: ${parsed.notes.size} notes in ${parsed.tracks.size} tracks"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(statusBanner = "MIDI error: ${e.message ?: "Invalid file"}")
                }
            }
        }
    }

    fun applyMidiConversion(mode: OctaveLimitMode, targetTps: Float, includeDrums: Boolean) {
        val midi = _uiState.value.pendingMidi ?: return
        val title = _uiState.value.pendingMidiName.ifBlank { "Imported MIDI" }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                MidiConverter.convert(
                    midi = midi,
                    options = MidiConversionOptions(
                        title = title,
                        tempoTps = targetTps,
                        octaveLimitMode = mode,
                        includeDrums = includeDrums
                    )
                )
            }
            stopPlayback()
            _uiState.update { state ->
                pushUndoSnapshot(state.song)
                state.copy(
                    song = result.song,
                    selectedLayerId = result.song.layers.firstOrNull()?.id ?: 0,
                    selectedInstrument = result.song.layers.firstOrNull()?.defaultInstrument ?: Instrument.HARP,
                    playheadTick = 0,
                    selectedTick = 0,
                    pendingMidi = null,
                    showMidiDialog = false,
                    lastMidiReport = result.report,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = false,
                    statusBanner = "Imported ${result.report.placedNotes} notes (${result.report.outOfRangeOriginalCount} fit to F#3–F#5)"
                )
            }
        }
    }

    // --- Export .mcworld & .nbs ---
    fun exportMcWorldToUri(context: Context, uri: Uri) {
        val song = _uiState.value.song
        viewModelScope.launch {
            try {
                val byteCount = withContext(Dispatchers.IO) {
                    val bytes = McWorldExporter.exportToBytes(song)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Could not open destination file")
                    bytes.size
                }
                _uiState.update {
                    it.copy(
                        showExportDialog = false,
                        statusBanner = "Exported .mcworld (${byteCount / 1024} KB)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusBanner = "Export failed: ${e.message}") }
            }
        }
    }

    fun exportNbsToUri(context: Context, uri: Uri) {
        val song = _uiState.value.song
        viewModelScope.launch {
            try {
                val byteCount = withContext(Dispatchers.IO) {
                    val bytes = NbsExporter.exportToBytes(song)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Could not open destination file")
                    bytes.size
                }
                _uiState.update {
                    it.copy(
                        showExportDialog = false,
                        statusBanner = "Exported .nbs (${byteCount} bytes)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusBanner = "Export failed: ${e.message}") }
            }
        }
    }
}
