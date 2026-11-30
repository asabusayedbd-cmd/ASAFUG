package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.StatsSnapshot
import com.example.i18n.AppStrings
import com.example.i18n.UiStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun StatChip(
    label: String,
    value: String,
    unit: String = "",
    color: Color = CyberCyan,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(SurfaceDark.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun StatsSummaryRow(
    stats: StatsSnapshot,
    unit: String,
    strings: UiStrings = AppStrings.Bangla,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatChip(
            label = strings.statMean,
            value = String.format(Locale.US, "%.1f", stats.mean),
            unit = unit,
            color = CyberCyan,
            modifier = Modifier.weight(1f)
        )
        StatChip(
            label = strings.statStdDev,
            value = String.format(Locale.US, "±%.2f", stats.stdDev),
            unit = unit,
            color = ElectricAmber,
            modifier = Modifier.weight(1f)
        )
        StatChip(
            label = strings.statMin,
            value = String.format(Locale.US, "%.1f", stats.min),
            unit = unit,
            color = NeonEmerald,
            modifier = Modifier.weight(1f)
        )
        StatChip(
            label = strings.statMax,
            value = String.format(Locale.US, "%.1f", stats.max),
            unit = unit,
            color = NeonEmerald,
            modifier = Modifier.weight(1f)
        )
    }
}
