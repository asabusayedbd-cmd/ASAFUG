package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.calibration.CalibrationState
import com.example.i18n.UiStrings
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun CalibrationLabCard(
    calibrationState: CalibrationState,
    isBangla: Boolean,
    strings: UiStrings,
    onStartMagCalibration: () -> Unit,
    onStartGyroZeroing: () -> Unit,
    onSetSplOffset: (Float) -> Unit,
    onResetCalibration: () -> Unit
) {
    val badge = when {
        calibrationState.isMagCalibrating -> if (isBangla) "৩ডি ম্যাগ চলছে" else "CAL 3D MAG"
        calibrationState.isGyroCalibrating -> if (isBangla) "জাইরো শূন্য হচ্ছে" else "ZEROING GYRO"
        calibrationState.isMagCalibrated || calibrationState.isGyroCalibrated -> if (isBangla) "ক্যালিব্রেটেড" else "CALIBRATED"
        else -> if (isBangla) "ডিফল্ট" else "FACTORY"
    }

    FuturisticCard(
        title = strings.calibrationLabTitle,
        badgeText = badge,
        badgeColor = if (calibrationState.isMagCalibrated) NeonEmerald else ElectricAmber
    ) {
        Text(
            text = if (isBangla) {
                "হার্ড-আয়রন ৩ডি ম্যাগনেটোমিটার ক্যালিব্রেশনের জন্য ফোনটি '8' আকৃতিতে ঘোরান এবং স্থির রেখে জাইরো জিরো-বায়াস করুন।"
            } else {
                "Wave phone in a 3D Figure-8 for ellipsoid Mag calibration, or place flat for stationary Gyro zero-bias."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartMagCalibration,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (calibrationState.isMagCalibrating) ElectricAmber.copy(alpha = 0.25f) else CyberCyan.copy(alpha = 0.2f),
                    contentColor = if (calibrationState.isMagCalibrating) ElectricAmber else CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("start_mag_cal_btn")
            ) {
                Text(strings.magCalStartBtn, style = MaterialTheme.typography.labelSmall)
            }

            Button(
                onClick = onStartGyroZeroing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (calibrationState.isGyroCalibrating) ElectricAmber.copy(alpha = 0.25f) else SurfaceElevated,
                    contentColor = if (calibrationState.isGyroCalibrating) ElectricAmber else NeonEmerald
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("start_gyro_zero_btn")
            ) {
                Text(strings.gyroZeroBtn, style = MaterialTheme.typography.labelSmall)
            }
        }

        if (calibrationState.isMagCalibrating || calibrationState.isMagCalibrated) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (calibrationState.isMagCalibrated && !calibrationState.isMagCalibrating) 1f else calibrationState.magCalibrationProgress },
                color = if (calibrationState.isMagCalibrated) NeonEmerald else ElectricAmber,
                trackColor = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (calibrationState.isMagCalibrating) {
                    if (isBangla) "অগ্রগতি: ${(calibrationState.magCalibrationProgress * 100).toInt()}% (সব দিকে ঘোরান)"
                    else "Coverage: ${(calibrationState.magCalibrationProgress * 100).toInt()}% (Rotate all axes)"
                } else {
                    String.format(
                        java.util.Locale.US,
                        "Mag Offset: [%.1f, %.1f, %.1f] μT  |  Gyro Bias: [%.3f, %.3f, %.3f]",
                        calibrationState.magOffsetX, calibrationState.magOffsetY, calibrationState.magOffsetZ,
                        calibrationState.gyroBiasX, calibrationState.gyroBiasY, calibrationState.gyroBiasZ
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.splOffsetLabel(calibrationState.splOffsetDb),
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onResetCalibration,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = LaserCrimson),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("reset_cal_btn")
            ) {
                Text(strings.calResetBtn, style = MaterialTheme.typography.labelSmall)
            }
        }

        Slider(
            value = calibrationState.splOffsetDb,
            onValueChange = onSetSplOffset,
            valueRange = -15f..15f,
            colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
        )
    }
}
