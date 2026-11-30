package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.mesh.BleMeshPacketCodec
import com.example.data.mesh.BleMeshUiState
import com.example.data.mesh.BleRangeProfile
import com.example.data.mesh.SavedMeshMessageEntity
import com.example.data.model.KinematicsData
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MeshReceiverAccepterCard(
    meshState: BleMeshUiState,
    savedMessages: List<SavedMeshMessageEntity>,
    isBangla: Boolean,
    onToggleReceiver: (Boolean) -> Unit,
    onToggleAccepter: (Boolean) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleRequirePeerOpen: (Boolean) -> Unit,
    onToggleRelay: (Boolean) -> Unit,
    onAcceptPending: (String) -> Unit,
    onRejectPending: (String) -> Unit,
    onForwardSms: (String) -> Unit,
    onDeleteSaved: (Long) -> Unit,
    onClearAllSaved: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    FuturisticCard(
        title = if (isBangla) "অংশ ১: রিসিভার ও অ্যাকসেপ্টার (সংরক্ষণ ভল্ট)" else "PART 1: RECEIVER & ACCEPTER (LIVE VAULT)",
        badgeText = when {
            meshState.isScanningAir && meshState.isAccepterArmed -> if (isBangla) "রিসিভ + সংরক্ষণ চালু" else "RX + SAVE ARMED"
            meshState.isScanningAir -> if (isBangla) "শুধু রিসিভার" else "RX ONLY"
            else -> if (isBangla) "বন্ধ" else "IDLE"
        },
        badgeColor = if (meshState.isScanningAir && meshState.isAccepterArmed) NeonEmerald else ElectricAmber,
        borderColor = if (meshState.pendingMessages.isNotEmpty()) ElectricAmber else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "দুই ফোনেই এই ট্যাবটি খোলা থাকলে একে অপরের সিগন্যাল শনাক্ত হয় এবং অ্যাকসেপ্টার চালু থাকলে মেসেজ স্থায়ীভাবে সেভ হয়।"
            } else {
                "When both phones keep this tab open at the same time, live presence syncs and Accepter saves verified messages locally."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Control Switches Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ControlToggleBox(
                label = if (isBangla) "রিসিভার (স্ক্যান)" else "Receiver (Air Scan)",
                checked = meshState.isReceiverOn,
                accentColor = CyberCyan,
                testTag = "mesh_receiver_switch",
                onCheckedChange = onToggleReceiver,
                modifier = Modifier.weight(1f)
            )
            ControlToggleBox(
                label = if (isBangla) "অ্যাকসেপ্টার (সেভ)" else "Accepter (Arm Save)",
                checked = meshState.isAccepterArmed,
                accentColor = NeonEmerald,
                testTag = "mesh_accepter_switch",
                onCheckedChange = onToggleAccepter,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = meshState.autoSaveWhenBothOpen,
                onClick = { onToggleAutoSave(!meshState.autoSaveWhenBothOpen) },
                label = {
                    Text(
                        text = if (isBangla) "অটো-সেভ (ট্যাব খোলা)" else "Auto-Save (Tab Open)",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonEmerald.copy(alpha = 0.2f),
                    selectedLabelColor = NeonEmerald
                ),
                modifier = Modifier.weight(1f).testTag("mesh_autosave_chip")
            )
            FilterChip(
                selected = meshState.requirePeerTabOpenForAutoSave,
                onClick = { onToggleRequirePeerOpen(!meshState.requirePeerTabOpenForAutoSave) },
                label = {
                    Text(
                        text = if (isBangla) "দুই ফোনে খোলা বাধ্যতামূলক" else "Require Both Open",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                    selectedLabelColor = CyberCyan
                ),
                modifier = Modifier.weight(1f).testTag("mesh_both_open_chip")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBangla) {
                    "মাল্টি-হপ মেশ রিলে (১০০-৪০০মি × হপ) • RX:${meshState.packetsRxCount} • রিলে:${meshState.packetsRelayedCount}"
                } else {
                    "Multi-Hop Mesh Relay (~100-400m/hop) • RX:${meshState.packetsRxCount} • Relayed:${meshState.packetsRelayedCount}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = meshState.meshRelayEnabled,
                onCheckedChange = onToggleRelay,
                colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = PlasmaMagenta),
                modifier = Modifier.testTag("mesh_relay_switch")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Peers With This Tab Open
        Text(
            text = if (isBangla) {
                "এই মুহূর্তে ট্যাব খোলা কাছাকাছি ফোন (${meshState.nearbyOpenPeers.size})"
            } else {
                "PEERS WITH THIS TAB OPEN NOW (${meshState.nearbyOpenPeers.size})"
            },
            style = MaterialTheme.typography.labelSmall,
            color = CyberCyan
        )
        Spacer(modifier = Modifier.height(6.dp))

        if (meshState.nearbyOpenPeers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = if (isBangla) {
                        "অন্য একটি ফোনে OmniSense → মেশ ট্যাব খুললে এখানে রিয়েল-টাইম সংযোগ ও দূরত্ব দেখাবে।"
                    } else {
                        "Open OmniSense → Mesh tab on a nearby phone to see its live heartbeat, RSSI, and distance here."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                meshState.nearbyOpenPeers.forEach { peer ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, if (peer.isAccepterArmed) NeonEmerald else CyberCyan, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (peer.isAccepterArmed) NeonEmerald else ElectricAmber)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = peer.callsign,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%d dBm • ~%.0fm • %s", peer.rssiDbm, peer.estimatedDistanceMeters, if (peer.supportsCodedPhy) "Coded LR" else "BLE"),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberCyan
                            )
                            Text(
                                text = if (peer.isAccepterArmed) (if (isBangla) "অ্যাকসেপ্টার চালু" else "Accepter Armed") else (if (isBangla) "ট্যাব খোলা" else "Tab Open"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (peer.isAccepterArmed) NeonEmerald else TextMuted
                            )
                        }
                    }
                }
            }
        }

        // Pending Messages Requiring Manual Accept / Reject
        if (meshState.pendingMessages.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (isBangla) "গ্রহণ অপেক্ষমাণ (${meshState.pendingMessages.size})" else "PENDING ACCEPTANCE (${meshState.pendingMessages.size})",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricAmber
            )
            Spacer(modifier = Modifier.height(6.dp))

            meshState.pendingMessages.forEach { pending ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, if (pending.isSos) LaserCrimson else ElectricAmber, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${pending.senderCallsign} • ~${String.format(Locale.US, "%.0fm", pending.estimatedDistanceMeters)} (${pending.rssiDbm} dBm)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricAmber
                            )
                            Text(
                                text = if (pending.peerTabWasOpen) "SAME TAB" else pending.phyMode,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pending.peerTabWasOpen) NeonEmerald else TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = pending.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onAcceptPending(pending.msgKey) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = VoidBlack),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f).testTag("accept_pending_${pending.msgKey}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isBangla) "গ্রহণ ও সেভ" else "Accept & Save", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onRejectPending(pending.msgKey) },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("reject_pending_${pending.msgKey}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = LaserCrimson, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isBangla) "বাতিল" else "Reject", color = LaserCrimson, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Saved Offline Vault (Room Database)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isBangla) "সংরক্ষিত মেসেজ ভল্ট (${savedMessages.size})" else "SAVED OFFLINE VAULT (${savedMessages.size})",
                style = MaterialTheme.typography.labelMedium,
                color = NeonEmerald
            )
            if (savedMessages.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearAllSaved,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("clear_mesh_vault_btn")
                ) {
                    Text(if (isBangla) "সব মুছুন" else "Clear", style = MaterialTheme.typography.labelSmall, color = LaserCrimson)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        if (savedMessages.isEmpty()) {
            Text(
                text = if (isBangla) "এখনো কোনো মেসেজ সেভ হয়নি।" else "No accepted or sent mesh messages saved yet.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            savedMessages.take(25).forEach { msg ->
                val accent = when {
                    msg.isSos -> LaserCrimson
                    msg.isOutgoing -> CyberCyan
                    else -> NeonEmerald
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceDark)
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    append(if (msg.isOutgoing) (if (isBangla) "প্রেরিত" else "SENT") else (if (isBangla) "গৃহীত" else "RX"))
                                    append(" • ${msg.senderCallsign}")
                                    if (!msg.isOutgoing && msg.rssiDbm != 0) {
                                        append(String.format(Locale.US, " • ~%.0fm (%d dBm)", msg.distanceMeters, msg.rssiDbm))
                                    }
                                    if (msg.savedWhileBothTabOpen) {
                                        append(" • SYNCED")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = timeFormatter.format(Date(msg.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onForwardSms(msg.body) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sms,
                                    contentDescription = if (isBangla) "SMS হিসেবে পাঠান" else "Forward via SMS",
                                    tint = CyberCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSaved(msg.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = if (isBangla) "মুছুন" else "Delete",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MeshTransmitterSmsCard(
    meshState: BleMeshUiState,
    kinematics: KinematicsData,
    isBangla: Boolean,
    onChangeProfile: (BleRangeProfile) -> Unit,
    onChangeCallsign: (String) -> Unit,
    onBroadcastBle: (text: String, isSos: Boolean, ttl: Int) -> Unit,
    onStopBroadcast: () -> Unit,
    onSendCarrierSms: (phone: String, message: String) -> Unit
) {
    var messageText by remember { mutableStateOf("") }
    var smsRecipient by remember { mutableStateOf("") }
    var relayHops by remember { mutableIntStateOf(3) }
    var showCallsignEdit by remember { mutableStateOf(false) }
    var callsignDraft by remember(meshState.localCallsign) { mutableStateOf(meshState.localCallsign) }

    val byteCount = remember(messageText) { messageText.toByteArray(Charsets.UTF_8).size }
    val chunkCount = remember(messageText) {
        if (messageText.isEmpty()) 0 else BleMeshPacketCodec.splitUtf8Safe(messageText).size
    }

    FuturisticCard(
        title = if (isBangla) "অংশ ২: ট্রান্সমিটার (রেডিও সম্প্রচার ও SMS)" else "PART 2: TRANSMITTER (BLE BROADCAST & SMS)",
        badgeText = if (meshState.isTransmitting) meshState.txStatusLabel else "${meshState.localCallsign}",
        badgeColor = if (meshState.isSosBeaconActive) LaserCrimson else if (meshState.isTransmitting) ElectricAmber else CyberCyan,
        borderColor = if (meshState.isSosBeaconActive) LaserCrimson else BorderSubtle
    ) {
        // Callsign & PHY Range Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBangla) "আমার নোড আইডি: ${meshState.localCallsign}" else "MY NODE ID: ${meshState.localCallsign}",
                style = MaterialTheme.typography.labelMedium,
                color = CyberCyan
            )
            OutlinedButton(
                onClick = { showCallsignEdit = !showCallsignEdit },
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(if (showCallsignEdit) (if (isBangla) "বন্ধ" else "Close") else (if (isBangla) "নাম পরিবর্তন" else "Rename"), style = MaterialTheme.typography.labelSmall)
            }
        }

        if (showCallsignEdit) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = callsignDraft,
                    onValueChange = { if (it.length <= 12) callsignDraft = it },
                    label = { Text(if (isBangla) "কলসাইন (সর্বোচ্চ ১২ অক্ষর)" else "Callsign (max 12 chars)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onChangeCallsign(callsignDraft)
                        showCallsignEdit = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack)
                ) {
                    Text(if (isBangla) "সেট" else "Set")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isBangla) "রেডিও রেঞ্জ মোড ও মেশ হপ (TTL):" else "BLE RANGE MODE & MESH HOPS (TTL):",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val profiles = listOf(
                BleRangeProfile.HYBRID_AUTO to (if (isBangla) "হাইব্রিড (১০০-৪০০মি)" else "Hybrid (100-400m)"),
                BleRangeProfile.CODED_LONG_RANGE to (if (isBangla) "Coded LR (৪০০মি)" else "Coded PHY LR"),
                BleRangeProfile.LEGACY_UNIVERSAL to (if (isBangla) "সর্বজনীন BLE" else "Universal BLE")
            )
            profiles.forEach { (profile, label) ->
                val enabled = profile != BleRangeProfile.CODED_LONG_RANGE || meshState.supportsCodedPhy
                FilterChip(
                    selected = meshState.selectedProfile == profile,
                    onClick = { if (enabled) onChangeProfile(profile) },
                    enabled = enabled,
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                        selectedLabelColor = CyberCyan
                    )
                )
            }
            listOf(1, 3, 5).forEach { ttl ->
                FilterChip(
                    selected = relayHops == ttl,
                    onClick = { relayHops = ttl },
                    label = { Text("$ttl Hops", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PlasmaMagenta.copy(alpha = 0.22f),
                        selectedLabelColor = PlasmaMagenta
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = messageText,
            onValueChange = { if (it.toByteArray(Charsets.UTF_8).size <= 180) messageText = it },
            label = {
                Text(
                    text = if (isBangla) "অফ-গ্রিড মেসেজ / SMS লিখুন ($byteCount/180 B • $chunkCount খণ্ড)" else "Off-Grid Radio Message / SMS ($byteCount/180 B • $chunkCount chunks)"
                )
            },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("mesh_message_input")
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val gpsTag = if (kinematics.hasGpsFix) {
                        String.format(Locale.US, " GPS:%.5f,%.5f", kinematics.latitude, kinematics.longitude)
                    } else {
                        if (isBangla) " [GPS সিগন্যাল নেই]" else " [No GPS Lock]"
                    }
                    val combined = (messageText + gpsTag).trim()
                    if (combined.toByteArray(Charsets.UTF_8).size <= 180) {
                        messageText = combined
                    }
                },
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("mesh_attach_gps_btn")
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isBangla) "+ লাইভ GPS যোগ" else "+ Attach GPS", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
            }
            OutlinedButton(
                onClick = {
                    messageText = if (isBangla) "আমি নিরাপদে আছি, যোগাযোগ করুন।" else "Safe & active on OmniSense Mesh."
                },
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(if (isBangla) "দ্রুত: নিরাপদ আছি" else "Quick: Safe & Active", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (meshState.isTransmitting) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { meshState.txProgressFraction },
                color = if (meshState.isSosBeaconActive) LaserCrimson else CyberCyan,
                trackColor = SurfaceDark,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isBangla) "রেডিও তরঙ্গ প্রেরণ চলছে (${meshState.txStatusLabel})..." else "Transmitting BLE RF burst (${meshState.txStatusLabel})...",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricAmber
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (meshState.isTransmitting) {
                        onStopBroadcast()
                    } else {
                        onBroadcastBle(messageText.ifBlank { if (isBangla) "হ্যালো মেশ!" else "Hello Mesh!" }, false, relayHops)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (meshState.isTransmitting) ElectricAmber else CyberCyan,
                    contentColor = VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("mesh_send_ble_btn")
            ) {
                Icon(
                    imageVector = if (meshState.isTransmitting) Icons.Default.Stop else Icons.Default.Radio,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (meshState.isTransmitting) (if (isBangla) "সম্প্রচার থামান" else "STOP TX") else (if (isBangla) "BLE রেডিও পাঠান" else "SEND BLE RADIO"),
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Button(
                onClick = {
                    if (meshState.isSosBeaconActive) {
                        onStopBroadcast()
                    } else {
                        val gpsPart = if (kinematics.hasGpsFix) {
                            String.format(Locale.US, " %.5f,%.5f", kinematics.latitude, kinematics.longitude)
                        } else ""
                        val sosMsg = (messageText.ifBlank { "SOS EMERGENCY HELP" } + gpsPart).take(140)
                        onBroadcastBle(sosMsg, true, 5)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LaserCrimson, contentColor = VoidBlack),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("mesh_sos_btn")
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (meshState.isSosBeaconActive) "STOP SOS" else "SOS", style = MaterialTheme.typography.labelMedium)
            }
        }

        // Direct Cellular SMS Integration
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CellTower, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBangla) "সেলুলার নেটওয়ার্কে আসল SMS পাঠান" else "CARRIER SMS HANDOFF (REAL PHONE SMS)",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonEmerald
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = smsRecipient,
                        onValueChange = { smsRecipient = it },
                        label = { Text(if (isBangla) "ফোন নম্বর (ঐচ্ছিক)" else "Phone # (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("mesh_sms_phone_input")
                    )
                    Button(
                        onClick = {
                            val smsBody = buildString {
                                append(messageText.ifBlank { if (isBangla) "অমনিসেন্স জরুরি বার্তা" else "OmniSense Off-Grid Check-in" })
                                if (kinematics.hasGpsFix && !messageText.contains("GPS:")) {
                                    append(String.format(Locale.US, "\nGPS: %.5f, %.5f", kinematics.latitude, kinematics.longitude))
                                }
                            }
                            onSendCarrierSms(smsRecipient.trim(), smsBody)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("mesh_send_sms_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isBangla) "SMS" else "SMS", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlToggleBox(
    label: String,
    checked: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceDark)
            .border(1.dp, if (checked) accentColor.copy(alpha = 0.7f) else BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) accentColor else TextSecondary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = accentColor),
            modifier = Modifier.testTag(testTag)
        )
    }
}
