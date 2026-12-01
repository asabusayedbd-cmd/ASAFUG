package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.science.NistSuiteResult
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun QuantumNistCard(
    nistResult: NistSuiteResult,
    isBangla: Boolean
) {
    val badgeColor = when {
        nistResult.bitCount < 64 -> ElectricAmber
        nistResult.passedTests == nistResult.totalTests -> NeonEmerald
        nistResult.passedTests >= 1 -> CyberCyan
        else -> LaserCrimson
    }

    FuturisticCard(
        title = if (isBangla) {
            "কোয়ান্টাম NIST SP 800-22 র‍্যান্ডমনেস অডিট"
        } else {
            "QUANTUM NIST SP 800-22 ENTROPY AUDIT"
        },
        badgeText = "${nistResult.passedTests}/${nistResult.totalTests} PASS",
        badgeColor = badgeColor,
        borderColor = QuantumViolet.copy(alpha = 0.55f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, contentDescription = null, tint = QuantumViolet, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBangla) {
                    "হার্ডওয়্যার সেন্সর LSB বিট-স্ট্রিমের ওপর রিয়েল-টাইম NIST মনোবিট, রান-টেস্ট, ব্লক Chi² ও মিন-এন্ট্রপি (H∞) পরীক্ষা।"
                } else {
                    "Live NIST SP 800-22 Monobit p-value, Runs oscillation, Block Chi² & SP 800-90B Min-Entropy on hardware LSB noise."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "মনোবিট p" else "Monobit p",
                value = String.format(Locale.US, "%.3f", nistResult.monobitPValue),
                unit = if (nistResult.monobitPValue >= 0.01) "OK" else "",
                color = if (nistResult.monobitPValue >= 0.01) NeonEmerald else ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "রানস p" else "Runs p",
                value = String.format(Locale.US, "%.3f", nistResult.runsPValue),
                unit = if (nistResult.runsPValue >= 0.01) "OK" else "",
                color = if (nistResult.runsPValue >= 0.01) CyberCyan else ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "ব্লক χ² p" else "Block χ² p",
                value = String.format(Locale.US, "%.3f", nistResult.blockChiSquarePValue),
                unit = "",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "মিন-এন্ট্রপি H∞" else "Min-Entropy H∞",
                value = String.format(Locale.US, "%.2f", nistResult.minEntropyBitsPerByte),
                unit = "b/B",
                color = QuantumViolet,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "অটোকোরিলেশন r₁" else "Lag-1 Corr r₁",
                value = String.format(Locale.US, "%+.3f", nistResult.lag1Autocorr),
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "গ্রেড" else "Status",
                value = nistResult.statusCode.take(11),
                unit = "${nistResult.bitCount}b",
                color = badgeColor,
                modifier = Modifier.weight(1.2f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isBangla) {
                "১-এর অনুপাত: ${String.format(Locale.US, "%.1f%%", nistResult.onesFraction * 100.0)} (আদর্শ ৫০.০%, p ≥ 0.01 হলে র‍্যান্ডম)"
            } else {
                "Ones density: ${String.format(Locale.US, "%.1f%%", nistResult.onesFraction * 100.0)} (Ideal 50.0%, pass threshold p ≥ 0.01)"
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}
