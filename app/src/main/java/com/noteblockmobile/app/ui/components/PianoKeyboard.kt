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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.ui.theme.StudioColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Playable 25-key Minecraft Note Block piano (F#3 to F#5, clicks 0..24).
 * Adapts key width and height cleanly for both portrait and landscape layouts.
 */
@Composable
fun PianoKeyboard(
    activeKey: Int,
    selectedInstrument: Instrument,
    showClickNumbers: Boolean,
    octavePreviewShift: Int,
    whiteKeyWidth: Dp,
    keyboardHeight: Dp,
    onKeyPress: (Int) -> Unit,
    onShiftOctave: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val whiteKeys = remember { (NoteMath.MIN_MC_KEY..NoteMath.MAX_MC_KEY).filter { !NoteMath.isBlackKey(it) } }
    val scrollState = rememberScrollState()
    val accent = Color(selectedInstrument.colorHex)
    var flashKey by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    fun trigger(mcKey: Int) {
        onKeyPress(mcKey)
        flashKey = mcKey
        scope.launch {
            delay(140)
            if (flashKey == mcKey) flashKey = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.Surface)
            .padding(top = 4.dp, bottom = 6.dp)
    ) {
        // Mini header above keys showing current Minecraft pitch info & octave preview toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Key ${activeKey} (${NoteMath.noteNameForMcKey(activeKey)}) · ${selectedInstrument.displayName}",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallChip(text = "Oct -", enabled = octavePreviewShift > -1) { onShiftOctave(-1) }
                Text(
                    text = if (octavePreviewShift == 0) "MC Limit" else "Preview ${if (octavePreviewShift > 0) "+$octavePreviewShift" else "$octavePreviewShift"}",
                    color = if (octavePreviewShift == 0) StudioColors.Emerald else StudioColors.Gold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                SmallChip(text = "Oct +", enabled = octavePreviewShift < 1) { onShiftOctave(1) }
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        // Scrollable 2-octave piano bed (white keys + overlapping black keys)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(keyboardHeight)
                .horizontalScroll(scrollState)
                .padding(horizontal = 6.dp)
        ) {
            // White keys row
            Row(modifier = Modifier.fillMaxHeight()) {
                whiteKeys.forEach { mcKey ->
                    val isSelected = mcKey == activeKey
                    val isFlashing = mcKey == flashKey
                    val bg = when {
                        isFlashing -> accent.copy(alpha = 0.85f)
                        isSelected -> StudioColors.PianoWhitePressed
                        else -> StudioColors.PianoWhite
                    }
                    Box(
                        modifier = Modifier
                            .width(whiteKeyWidth)
                            .fillMaxHeight()
                            .padding(horizontal = 1.dp)
                            .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                            .background(bg)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) accent else Color(0xFF94A3B8),
                                shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                            )
                            .clickable { trigger(mcKey) },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            if (showClickNumbers) {
                                Text(
                                    text = "$mcKey",
                                    color = if (isSelected || isFlashing) Color(0xFF0F172A) else Color(0xFF64748B),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = NoteMath.noteNameForMcKey(mcKey),
                                color = Color(0xFF0F172A),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Black keys overlay positioned accurately between adjacent white keys
            val blackKeyWidth = whiteKeyWidth * 0.64f
            val blackKeyHeight = keyboardHeight * 0.60f
            whiteKeys.forEachIndexed { idx, whiteMcKey ->
                val nextKey = whiteMcKey + 1
                if (nextKey <= NoteMath.MAX_MC_KEY && NoteMath.isBlackKey(nextKey)) {
                    val xOffset = whiteKeyWidth * (idx + 1) - (blackKeyWidth / 2)
                    val isSelected = nextKey == activeKey
                    val isFlashing = nextKey == flashKey
                    val bg = when {
                        isFlashing -> accent
                        isSelected -> StudioColors.PianoBlackPressed
                        else -> StudioColors.PianoBlack
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = xOffset)
                            .width(blackKeyWidth)
                            .height(blackKeyHeight)
                            .zIndex(2f)
                            .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .background(bg)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accent else Color(0xFF020617),
                                shape = RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)
                            )
                            .clickable { trigger(nextKey) },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (showClickNumbers) {
                            Text(
                                text = "$nextKey",
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) StudioColors.SurfaceElevated else StudioColors.BgDark)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = if (enabled) StudioColors.TextPrimary else StudioColors.TextSecondary.copy(alpha = 0.4f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
