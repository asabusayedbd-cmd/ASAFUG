package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.mesh.BleMeshUiState
import com.example.data.mesh.BleRangeProfile
import com.example.data.mesh.SavedMeshMessageEntity
import com.example.data.model.KinematicsData
import com.example.i18n.AppLanguage
import com.example.ui.components.FuturisticCard
import com.example.data.mesh.AcousticModemBand
import com.example.data.mesh.PhysicalModemState
import com.example.ui.components.MeshReceiverAccepterCard
import com.example.ui.components.MeshTransmitterSmsCard
import com.example.ui.components.PhysicalLayerModemCard
import com.example.ui.components.StatChip
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

private enum class MeshWorkspaceView {
    BOTH_SPLIT,
    PART1_RECEIVER_ACCEPTER,
    PART2_SENDER_SMS
}

@Composable
fun BleMeshScreen(
    meshState: BleMeshUiState,
    savedMessages: List<SavedMeshMessageEntity>,
    kinematics: KinematicsData,
    physicalModemState: PhysicalModemState,
    micGranted: Boolean,
    hasLightSensor: Boolean,
    currentLux: Float,
    language: AppLanguage,
    onRequestPermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onToggleReceiver: (Boolean) -> Unit,
    onToggleAccepter: (Boolean) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleRequirePeerOpen: (Boolean) -> Unit,
    onToggleRelay: (Boolean) -> Unit,
    onAcceptPending: (String) -> Unit,
    onRejectPending: (String) -> Unit,
    onDeleteSaved: (Long) -> Unit,
    onClearAllSaved: () -> Unit,
    onChangeProfile: (BleRangeProfile) -> Unit,
    onChangeCallsign: (String) -> Unit,
    onBroadcastBle: (String, Boolean, Int) -> Unit,
    onStopBroadcast: () -> Unit,
    onSendCarrierSms: (String, String) -> Unit,
    onSelectModemBand: (AcousticModemBand) -> Unit,
    onTransmitAcoustic: (String) -> Unit,
    onToggleAcousticRx: () -> Unit,
    onTransmitLiFi: (String) -> Unit,
    onToggleLiFiRx: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBangla = language == AppLanguage.BANGLA
    var activeView by remember { mutableStateOf(MeshWorkspaceView.BOTH_SPLIT) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "অফ-গ্রিড BLE মেশ ও SMS" else "OFF-GRID BLE MESH & SMS",
                        style = MaterialTheme.typography.displaySmall,
                        color = CyberCyan
                    )
                    Text(
                        text = if (isBangla) {
                            "ইন্টারনেট/ওয়াই-ফাই ছাড়াই ১০০–৪০০মি হপ BLE রেডিও বার্তা, অ্যাকসেপ্টার ভল্ট ও আসল SMS"
                        } else {
                            "Phone-only ~100–400m/hop BLE radio beacon, Receiver/Accepter sync & native SMS"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonEmerald.copy(alpha = 0.14f))
                        .border(1.dp, NeonEmerald.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBangla) "ট্যাব সক্রিয়" else "TAB SYNC ON",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald
                        )
                    }
                }
            }
        }

        // Hardware Radio Status Telemetry
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "রেডিও রেঞ্জ PHY" else "Radio PHY",
                    value = if (meshState.supportsCodedPhy) "LE Coded" else "BLE 4.2",
                    unit = if (meshState.supportsCodedPhy) "~400m" else "~100m",
                    color = if (meshState.supportsCodedPhy) NeonEmerald else CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "ট্যাব খোলা পিয়ার" else "Open Peers",
                    value = "${meshState.nearbyOpenPeers.size}",
                    unit = if (isBangla) "সক্রিয়" else "live",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "ভল্টে সেভ" else "Vault Saved",
                    value = "${savedMessages.size}",
                    unit = "msg",
                    color = ElectricAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Permissions / Bluetooth Enable Banners
        if (!meshState.hasScanPermission || !meshState.hasAdvertisePermission) {
            item {
                FuturisticCard(
                    title = if (isBangla) "BLE রেডিও প্রেরণ ও গ্রহণ অনুমতি" else "BLE ADVERTISE & SCAN PERMISSIONS",
                    badgeText = "PERMISSION",
                    badgeColor = ElectricAmber,
                    borderColor = ElectricAmber
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ElectricAmber, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) {
                                "ব্লুটুথ রেডিও তরঙ্গ পাঠাতে ও রিসিভ করতে স্ক্যান ও অ্যাডভার্টাইজ অনুমতি দিন।"
                            } else {
                                "Grant Bluetooth Scan & Advertise permissions to transmit and receive off-grid BLE radio messages."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("mesh_grant_perm_btn")
                    ) {
                        Text(if (isBangla) "অনুমতি দিন" else "GRANT PERMISSIONS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else if (!meshState.isBluetoothEnabled) {
            item {
                FuturisticCard(
                    title = if (isBangla) "ব্লুটুথ রেডিও বন্ধ রয়েছে" else "BLUETOOTH RADIO IS OFF",
                    badgeText = "BT OFF",
                    badgeColor = LaserCrimson,
                    borderColor = LaserCrimson
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BluetoothDisabled, contentDescription = null, tint = LaserCrimson, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) {
                                "অফ-গ্রিড মেশ চালু করতে ব্লুটুথ অন করুন (নিচে সরাসরি SMS সবসময় কাজ করবে)।"
                            } else {
                                "Turn on Bluetooth for off-grid BLE Mesh radio (Direct carrier SMS below works independently)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestEnableBluetooth,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("mesh_enable_bt_btn")
                    ) {
                        Text(if (isBangla) "ব্লুটুথ চালু করুন" else "ENABLE BLUETOOTH", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (!meshState.isLocationServiceEnabled) {
            item {
                FuturisticCard(
                    title = if (isBangla) "Location (GPS) সুইচ বন্ধ রয়েছে" else "LOCATION SERVICE IS OFF",
                    badgeText = "LOC OFF",
                    badgeColor = ElectricAmber,
                    borderColor = ElectricAmber
                ) {
                    Text(
                        text = if (isBangla) {
                            "অনেক ফোনে BLE স্ক্যান ও কাছের পিয়ার খুঁজতে ফোনের Location সুইচ চালু থাকা জরুরি।"
                        } else {
                            "Many Android versions require system Location to be ON for BLE peer discovery."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Two-Part Split Switcher (Both / Part 1 Receiver+Accepter / Part 2 Sender+SMS)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val modes = listOf(
                    MeshWorkspaceView.BOTH_SPLIT to (if (isBangla) "উভয় অংশ" else "Both Parts"),
                    MeshWorkspaceView.PART1_RECEIVER_ACCEPTER to (if (isBangla) "১: রিসিভার" else "1: Receiver"),
                    MeshWorkspaceView.PART2_SENDER_SMS to (if (isBangla) "২: প্রেরক/SMS" else "2: Sender/SMS")
                )
                modes.forEach { (viewMode, label) ->
                    FilterChip(
                        selected = activeView == viewMode,
                        onClick = { activeView = viewMode },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                            selectedLabelColor = CyberCyan
                        ),
                        modifier = Modifier.weight(1f).testTag("mesh_view_${viewMode.name}")
                    )
                }
            }
        }

        if (activeView == MeshWorkspaceView.BOTH_SPLIT || activeView == MeshWorkspaceView.PART2_SENDER_SMS) {
            item {
                MeshTransmitterSmsCard(
                    meshState = meshState,
                    kinematics = kinematics,
                    isBangla = isBangla,
                    onChangeProfile = onChangeProfile,
                    onChangeCallsign = onChangeCallsign,
                    onBroadcastBle = onBroadcastBle,
                    onStopBroadcast = onStopBroadcast,
                    onSendCarrierSms = onSendCarrierSms
                )
            }
        }

        if (activeView == MeshWorkspaceView.BOTH_SPLIT || activeView == MeshWorkspaceView.PART1_RECEIVER_ACCEPTER) {
            item {
                MeshReceiverAccepterCard(
                    meshState = meshState,
                    savedMessages = savedMessages,
                    isBangla = isBangla,
                    onToggleReceiver = onToggleReceiver,
                    onToggleAccepter = onToggleAccepter,
                    onToggleAutoSave = onToggleAutoSave,
                    onToggleRequirePeerOpen = onToggleRequirePeerOpen,
                    onToggleRelay = onToggleRelay,
                    onAcceptPending = onAcceptPending,
                    onRejectPending = onRejectPending,
                    onForwardSms = { text -> onSendCarrierSms("", text) },
                    onDeleteSaved = onDeleteSaved,
                    onClearAllSaved = onClearAllSaved
                )
            }
        }

        item {
            PhysicalLayerModemCard(
                modemState = physicalModemState,
                micGranted = micGranted,
                hasLightSensor = hasLightSensor,
                currentLux = currentLux,
                isBangla = isBangla,
                onSelectBand = onSelectModemBand,
                onTransmitAcoustic = onTransmitAcoustic,
                onToggleAcousticRx = onToggleAcousticRx,
                onTransmitLiFi = onTransmitLiFi,
                onToggleLiFiRx = onToggleLiFiRx
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
