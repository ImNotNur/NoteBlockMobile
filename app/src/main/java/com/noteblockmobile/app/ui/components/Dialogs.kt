package com.noteblockmobile.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.midi.MidiSong
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.OctaveLimitMode
import com.noteblockmobile.app.model.Song
import com.noteblockmobile.app.ui.theme.StudioColors

@Composable
fun MidiImportDialog(
    midi: MidiSong,
    fileName: String,
    defaultTps: Float,
    onDismiss: () -> Unit,
    onConvert: (mode: OctaveLimitMode, targetTps: Float, includeDrums: Boolean) -> Unit
) {
    var selectedMode by remember { mutableStateOf(OctaveLimitMode.AUTO_TRANSPOSE_FOLD) }
    var targetTps by remember { mutableFloatStateOf(defaultTps.coerceIn(4f, 16f)) }
    var includeDrums by remember { mutableStateOf(true) }

    val outOfRangeCount = remember(midi) {
        midi.notes.count { it.channel != 9 && !NoteMath.isWithinMinecraftLimits(it.midiNote) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.Surface,
        title = {
            Column {
                Text("Import MIDI", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "$fileName · ${midi.notes.size} notes · ~${midi.estimatedBpm.toInt()} BPM",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (outOfRangeCount > 0) {
                    Text(
                        text = "$outOfRangeCount notes are outside Minecraft's F#3–F#5 limit. Choose how to convert them:",
                        color = StudioColors.Gold,
                        fontSize = 12.sp
                    )
                } else {
                    Text(
                        text = "All melodic notes already fit inside Minecraft's F#3–F#5 limit!",
                        color = StudioColors.Emerald,
                        fontSize = 12.sp
                    )
                }

                OctaveLimitMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedMode == mode) StudioColors.SurfaceElevated else StudioColors.BgDark)
                            .border(
                                1.dp,
                                if (selectedMode == mode) StudioColors.Emerald else StudioColors.Border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedMode = mode }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedMode == mode, onClick = { selectedMode = mode })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, color = StudioColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(mode.description, color = StudioColors.TextSecondary, fontSize = 10.sp, lineHeight = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Target Tempo: ${"%.1f".format(targetTps)} TPS (${(targetTps * 15).toInt()} BPM)",
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = targetTps,
                    onValueChange = { targetTps = it },
                    valueRange = 2f..20f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include Percussion (Ch. 10)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    Switch(checked = includeDrums, onCheckedChange = { includeDrums = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConvert(selectedMode, targetTps, includeDrums) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Emerald)
            ) {
                Text("Convert & Load")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ExportDialog(
    song: Song,
    onDismiss: () -> Unit,
    onExportMcWorld: () -> Unit,
    onExportNbs: () -> Unit
) {
    val noteCount = song.layers.sumOf { it.notes.size }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.Surface,
        title = { Text("Export Song", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "\"${song.title}\" · $noteCount note blocks across ${song.layers.size} layers",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp
                )
                Button(
                    onClick = onExportMcWorld,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Emerald)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Export Bedrock Flat World (.mcworld)", fontWeight = FontWeight.Bold)
                        Text("Places note blocks, base blocks & redstone line", fontSize = 10.sp)
                    }
                }
                OutlinedButton(
                    onClick = onExportNbs,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Export Note Block Studio (.nbs)", color = StudioColors.Diamond, fontWeight = FontWeight.Bold)
                        Text("Compatible with Open NBS v5 & servers", fontSize = 10.sp, color = StudioColors.TextSecondary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun SongSettingsDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSave: (title: String, author: String, lengthTicks: Int) -> Unit,
    onLoadDemo: () -> Unit,
    onClear: () -> Unit
) {
    var title by remember { mutableStateOf(song.title) }
    var author by remember { mutableStateOf(song.author) }
    var lengthText by remember { mutableStateOf(song.lengthTicks.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.Surface,
        title = { Text("Song Settings", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Song Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lengthText,
                    onValueChange = { lengthText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Grid Length (ticks)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onLoadDemo(); onDismiss() }, modifier = Modifier.weight(1f)) {
                        Text("Load Demo", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onClear(); onDismiss() }, modifier = Modifier.weight(1f)) {
                        Text("Clear All", fontSize = 11.sp, color = StudioColors.Redstone)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, author, lengthText.toIntOrNull() ?: song.lengthTicks) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Emerald)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
