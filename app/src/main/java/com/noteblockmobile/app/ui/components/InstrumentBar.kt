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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.ui.theme.StudioColors

@Composable
fun InstrumentBar(
    selectedInstrument: Instrument,
    onSelect: (Instrument) -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    Row(
        modifier = modifier
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Instrument.entries.forEach { inst ->
            val selected = inst == selectedInstrument
            val accent = Color(inst.colorHex)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) accent.copy(alpha = 0.22f) else StudioColors.SurfaceElevated)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else StudioColors.Border,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(inst) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = inst.shortName,
                        color = if (selected) StudioColors.TextPrimary else StudioColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = 13.sp
                    )
                    Text(
                        text = inst.baseBlockName.substringBefore(" /"),
                        color = StudioColors.TextSecondary.copy(alpha = 0.7f),
                        fontSize = 9.sp,
                        lineHeight = 10.sp
                    )
                }
            }
        }
    }
}
