package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.bluetooth.BleScannerHub
import com.example.data.bluetooth.GattProbeReading
import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import com.example.data.model.RfEnvironmentConfig
import com.example.data.science.UsbOtgBridgeState
import com.example.data.security.CyberPhysicalForensicsState
import com.example.data.security.CctvScanState
import com.example.data.security.TargetHomingState
import com.example.data.spectrum.ClassifiedThreatItem
import com.example.data.spectrum.HeatmapLayer
import com.example.data.spectrum.SpatialHeatmapState
import com.example.data.spectrum.WifiAwareMeshState
import com.example.data.spectrum.WifiChannelAnalyzer
import com.example.i18n.AppLanguage
import com.example.i18n.UiStrings
import com.example.ui.components.BleGattProbeCard
import com.example.ui.components.CctvScannerCard
import com.example.ui.components.CyberPhysicalForensicsCard
import com.example.ui.components.FuturisticCard
import com.example.ui.components.OpticalGlintCard
import com.example.ui.components.RadarScopeView
import com.example.ui.components.SpatialHeatmapView
import com.example.ui.components.StatChip
import com.example.ui.components.TacticalThreatRadarCard
import com.example.ui.components.TargetHomingCard
import com.example.ui.components.UsbOtgScienceCard
import com.example.ui.components.WifiAwareMeshCard
import com.example.ui.components.WifiChannelAnalyzerCard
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
import java.util.Locale
import kotlin.math.abs

enum class SpectrumFilter {
    ALL, BLUETOOTH, WIFI, LAN, CELL
}

@Composable
fun RadarScreen(
    scannerHub: BleScannerHub,
    rfConfig: RfEnvironmentConfig,
    devices: List<BleDevicePhysics>,
    isScanning: Boolean,
    isBluetoothEnabled: Boolean,
    hasBluetoothPermission: Boolean,
    hasFineLocationPermission: Boolean,
    isLocationServiceEnabled: Boolean,
    isWifiEnabled: Boolean,
    bleScanErrorNote: String,
    kinematics: KinematicsData,
    environmentalData: EnvironmentalData,
    heatmapState: SpatialHeatmapState,
    meshState: WifiAwareMeshState,
    gattReading: GattProbeReading,
    tacticalThreats: List<ClassifiedThreatItem>,
    cctvScanState: CctvScanState,
    targetHomingState: TargetHomingState,
    usbState: UsbOtgBridgeState,
    forensicsState: CyberPhysicalForensicsState,
    hasCameraPermission: Boolean,
    strings: UiStrings,
    language: AppLanguage,
    onRequestBluetoothPermission: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onRefreshSpectrum: () -> Unit,
    onTareMagnetic: () -> Unit,
    onClearHeatmap: () -> Unit,
    onExportHeatmapGeoJson: () -> Unit,
    onStartWifiMesh: () -> Unit,
    onProbeBleGatt: (String, String) -> Unit,
    onPairBtDevice: (String, String) -> Unit,
    onDisconnectBleGatt: () -> Unit,
    onStartCctvScan: () -> Unit,
    onStopCctvScan: () -> Unit,
    onLockTarget: (BleDevicePhysics) -> Unit,
    onToggleGeigerHaptic: () -> Unit,
    onClearTargetLock: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onExportSecurityLog: () -> Unit,
    onRefreshUsb: () -> Unit,
    onRequestUsbPermission: (String) -> Unit,
    onToggleUsbStream: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBangla = language == AppLanguage.BANGLA
    var activeFilter by remember { mutableStateOf(SpectrumFilter.ALL) }
    var selectedDeviceAddress by remember { mutableStateOf<String?>(null) }
    var isHeatmapMode by remember { mutableStateOf(false) }
    var activeHeatmapLayer by remember { mutableStateOf(HeatmapLayer.MAGNETIC_DELTA) }

    val filteredDevices = remember(devices, activeFilter) {
        when (activeFilter) {
            SpectrumFilter.ALL -> devices
            SpectrumFilter.BLUETOOTH -> devices.filter { it.category == DeviceCategory.BLE || it.category == DeviceCategory.CLASSIC_BT }
            SpectrumFilter.WIFI -> devices.filter { it.category == DeviceCategory.WIFI || it.category == DeviceCategory.WIFI_RTT }
            SpectrumFilter.LAN -> devices.filter { it.category == DeviceCategory.LAN_NSD }
            SpectrumFilter.CELL -> devices.filter { it.category == DeviceCategory.CELL_TOWER }
        }
    }

    val selectedDevice = filteredDevices.find { it.address == selectedDeviceAddress } ?: filteredDevices.firstOrNull()

    val btCount = devices.count { it.category == DeviceCategory.BLE || it.category == DeviceCategory.CLASSIC_BT }
    val wifiCount = devices.count { it.category == DeviceCategory.WIFI || it.category == DeviceCategory.WIFI_RTT }
    val lanCount = devices.count { it.category == DeviceCategory.LAN_NSD }
    val cellCount = devices.count { it.category == DeviceCategory.CELL_TOWER }
    val wifiAudit = remember(devices) { WifiChannelAnalyzer.analyze(devices) }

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
                        text = strings.radarTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = CyberCyan
                    )
                    Text(
                        text = strings.radarSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonEmerald.copy(alpha = 0.14f))
                        .border(1.dp, NeonEmerald.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = strings.liveModeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
        }

        // Real-Time Category Filter Bar (All / Bluetooth / Wi-Fi / LAN / Cell Towers)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    Triple(SpectrumFilter.ALL, "${strings.filterAllLabel} (${devices.size})", CyberCyan),
                    Triple(SpectrumFilter.BLUETOOTH, "${strings.filterBluetoothLabel} ($btCount)", NeonEmerald),
                    Triple(SpectrumFilter.WIFI, "${strings.filterWifiLabel} ($wifiCount)", ElectricAmber),
                    Triple(SpectrumFilter.LAN, "${strings.filterLanLabel} ($lanCount)", PlasmaMagenta),
                    Triple(SpectrumFilter.CELL, "${strings.filterCellLabel} ($cellCount)", LaserCrimson)
                )
                tabs.forEach { (filter, label, color) ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = color.copy(alpha = 0.22f),
                            selectedLabelColor = color
                        )
                    )
                }
            }
        }

        // Permission / Location / Bluetooth / Wi-Fi Radio Diagnostic Banners
        if (!hasBluetoothPermission || !hasFineLocationPermission) {
            item {
                FuturisticCard(
                    title = strings.btPermissionTitle,
                    badgeText = "PERMISSION",
                    badgeColor = ElectricAmber,
                    borderColor = ElectricAmber
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ElectricAmber, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.btPermissionDesc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequestBluetoothPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("grant_bt_permission_btn")
                    ) {
                        Text(strings.grantPermissionBtn, style = MaterialTheme.typography.labelLarge, color = VoidBlack)
                    }
                }
            }
        }

        if (!isLocationServiceEnabled) {
            item {
                FuturisticCard(
                    title = if (isBangla) "ফোনের Location (GPS) সুইচ বন্ধ রয়েছে" else "Android Location Service Is OFF",
                    badgeText = "LOCATION OFF",
                    badgeColor = LaserCrimson,
                    borderColor = LaserCrimson
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = LaserCrimson, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) {
                                "অ্যান্ড্রয়েড নীতি অনুযায়ী ফোনের Location সুইচ বন্ধ থাকলে ওয়াই-ফাই, সেল টাওয়ার এবং ব্লুটুথ স্ক্যান ০ ফলাফল দেয়। অনুগ্রহ করে Location চালু করুন।"
                            } else {
                                "Android blocks Wi-Fi, Cell Tower, and Bluetooth scan results while system Location is OFF. Turn on Location to scan nearby devices."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenLocationSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = LaserCrimson, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("open_location_settings_btn")
                    ) {
                        Text(
                            text = if (isBangla) "Location সেটিংস খুলুন" else "TURN ON LOCATION",
                            style = MaterialTheme.typography.labelLarge,
                            color = VoidBlack
                        )
                    }
                }
            }
        }

        if (hasBluetoothPermission && !isBluetoothEnabled) {
            item {
                FuturisticCard(
                    title = strings.btDisabledTitle,
                    badgeText = "BT OFF",
                    badgeColor = LaserCrimson,
                    borderColor = LaserCrimson
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BluetoothDisabled, contentDescription = null, tint = LaserCrimson, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.btDisabledDesc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequestEnableBluetooth,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("enable_bt_btn")
                    ) {
                        Text(strings.enableBluetoothBtn, style = MaterialTheme.typography.labelLarge, color = VoidBlack)
                    }
                }
            }
        }

        if (!isWifiEnabled) {
            item {
                FuturisticCard(
                    title = if (isBangla) "ওয়াই-ফাই রেডিও বন্ধ রয়েছে" else "Wi-Fi Radio Is OFF",
                    badgeText = "WI-FI OFF",
                    badgeColor = ElectricAmber,
                    borderColor = ElectricAmber
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ElectricAmber, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBangla) {
                                "আশপাশের রাউটার, হটস্পট ও Wi-Fi RTT মাপতে ওয়াই-ফাই চালু করুন।"
                            } else {
                                "Turn on Wi-Fi to detect nearby routers, hotspots, LAN/mDNS hosts, and Wi-Fi RTT anchors."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenWifiSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("open_wifi_settings_btn")
                    ) {
                        Text(
                            text = if (isBangla) "ওয়াই-ফাই চালু করুন" else "OPEN WI-FI SETTINGS",
                            style = MaterialTheme.typography.labelLarge,
                            color = VoidBlack
                        )
                    }
                }
            }
        }

        if (bleScanErrorNote.isNotBlank()) {
            item {
                FuturisticCard(
                    title = if (isBangla) "BLE স্ক্যান সতর্কতা ($bleScanErrorNote)" else "BLE Scanner Diagnostic ($bleScanErrorNote)",
                    badgeText = "RETRY",
                    badgeColor = ElectricAmber,
                    borderColor = ElectricAmber
                ) {
                    Button(
                        onClick = onRefreshSpectrum,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.rescanNowBtn, style = MaterialTheme.typography.labelLarge, color = VoidBlack)
                    }
                }
            }
        }

        // Radar Scope Canvas / 2D Spatial Heatmap Card
        item {
            FuturisticCard(
                title = strings.polarScopeTitle,
                badgeText = strings.targetsInRange(filteredDevices.size),
                badgeColor = CyberCyan,
                borderColor = BorderSubtle
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isHeatmapMode,
                        onClick = { isHeatmapMode = false },
                        label = { Text(strings.scopeModeRadarBtn, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                            selectedLabelColor = CyberCyan
                        ),
                        modifier = Modifier.weight(1f).testTag("mode_radar_chip")
                    )
                    FilterChip(
                        selected = isHeatmapMode,
                        onClick = { isHeatmapMode = true },
                        label = { Text(strings.scopeModeHeatmapBtn, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonEmerald.copy(alpha = 0.22f),
                            selectedLabelColor = NeonEmerald
                        ),
                        modifier = Modifier.weight(1f).testTag("mode_heatmap_chip")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (!isHeatmapMode) {
                    RadarScopeView(
                        devices = filteredDevices,
                        maxRangeMeters = rfConfig.radarMaxRangeMeters,
                        phoneHeadingDeg = kinematics.azimuthYawDeg,
                        selectedDevice = selectedDevice,
                        onDeviceSelected = { selectedDeviceAddress = it.address },
                        isBangla = isBangla,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = TextMuted, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.bearingEstimatorNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.rangeLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        listOf(10f, 20f, 50f, 150f).forEach { range ->
                            val isSelected = rfConfig.radarMaxRangeMeters == range
                            val suffix = if (isBangla) "মি" else "m"
                            FilterChip(
                                selected = isSelected,
                                onClick = { scannerHub.setRadarMaxRange(range) },
                                label = { Text("${range.toInt()}$suffix", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = CyberCyan
                                ),
                                modifier = Modifier.testTag("range_chip_${range.toInt()}m")
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeatmapLayer.entries.forEach { layer ->
                            FilterChip(
                                selected = activeHeatmapLayer == layer,
                                onClick = { activeHeatmapLayer = layer },
                                label = {
                                    Text(
                                        text = if (isBangla) layer.labelBn else layer.labelEn,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricAmber.copy(alpha = 0.22f),
                                    selectedLabelColor = ElectricAmber
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    SpatialHeatmapView(
                        heatmapState = heatmapState,
                        activeLayer = activeHeatmapLayer,
                        isBangla = isBangla,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportHeatmapGeoJson,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan.copy(alpha = 0.2f), contentColor = CyberCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("export_geojson_btn")
                        ) {
                            Text(strings.exportGeoJsonBtn, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = onClearHeatmap,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = LaserCrimson),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("clear_heatmap_btn")
                        ) {
                            Text(strings.clearHeatmapBtn, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Wi-Fi Aware P2P Mesh & RTT Card
        item {
            WifiAwareMeshCard(
                meshState = meshState,
                isBangla = isBangla,
                strings = strings,
                onStartMesh = onStartWifiMesh
            )
        }

        // Target-Lock 2D Trilateration & Homing Card (when active)
        item {
            TargetHomingCard(
                homingState = targetHomingState,
                isBangla = isBangla,
                onToggleGeiger = onToggleGeigerHaptic,
                onClearLock = onClearTargetLock
            )
        }

        // Security Surveillance, CCTV, OpenDroneID & Anti-Stalker Threat Card
        item {
            TacticalThreatRadarCard(
                threats = tacticalThreats,
                isBangla = isBangla,
                strings = strings,
                onExportSecurityLog = onExportSecurityLog
            )
        }

        // Active Nearby CCTV & IP Camera ONVIF/RTSP Subnet Scanner
        item {
            CctvScannerCard(
                scanState = cctvScanState,
                isBangla = isBangla,
                onStartScan = onStartCctvScan,
                onStopScan = onStopCctvScan
            )
        }

        // Optical Pinhole Lens Glint Scanner (CameraX + Torch)
        item {
            OpticalGlintCard(
                hasCameraPermission = hasCameraPermission,
                isBangla = isBangla,
                onRequestCameraPermission = onRequestCameraPermission
            )
        }

        // Dual-Band 2.4GHz / 5GHz Wi-Fi Channel Congestion & Clean-Band Analyzer
        item {
            WifiChannelAnalyzerCard(
                audit = wifiAudit,
                isBangla = isBangla
            )
        }

        // Hidden Ferromagnetic / Electronics Proximity Detector (Differential ΔB vs Tare or WMM)
        if (environmentalData.hasMagnetometer) {
            item {
                val tareUt = environmentalData.magBaselineTareUt
                val referenceUt = tareUt ?: if (environmentalData.hasWmmCalibration) environmentalData.wmmExpectedFieldUt else null
                val deltaB = if (referenceUt != null) abs(environmentalData.totalMagneticFieldUf - referenceUt) else 0f
                val normalized = if (referenceUt != null) (deltaB / 80f).coerceIn(0f, 1f) else (environmentalData.totalMagneticFieldUf / 100f).coerceIn(0f, 1f)
                val isAlert = environmentalData.magneticAnomalyDetected || (tareUt != null && deltaB > 25f)
                val badgeVal = if (referenceUt != null) {
                    String.format(Locale.US, "ΔB %.1f μT", deltaB)
                } else {
                    String.format(Locale.US, "|B| %.1f μT", environmentalData.totalMagneticFieldUf)
                }

                FuturisticCard(
                    title = strings.magneticMetalDetectorTitle,
                    badgeText = badgeVal,
                    badgeColor = if (isAlert) LaserCrimson else NeonEmerald,
                    borderColor = if (isAlert) LaserCrimson else BorderSubtle
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                isAlert -> strings.magneticMetalDetected
                                tareUt != null -> if (isBangla) "বেসলাইন: %.1f μT (ইনডোর শূন্যীকরণ সক্রিয়)".format(tareUt) else "Baseline: %.1f μT (Indoor Tare Active)".format(tareUt)
                                !environmentalData.hasWmmCalibration -> if (isBangla) "স্বাভাবিক ক্ষেত্র (GPS বা 'শূন্য ΔB' চাপুন)" else "Field Normal (Wait GPS or tap Zero ΔB)"
                                else -> strings.magneticMetalNormal
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isAlert) LaserCrimson else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onTareMagnetic,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("tare_magnetic_btn")
                        ) {
                            Text(strings.zeroDeltaBBtn, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { normalized },
                        color = if (isAlert) LaserCrimson else CyberCyan,
                        trackColor = SurfaceDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Empty State
        if (filteredDevices.isEmpty()) {
            item {
                FuturisticCard(
                    title = strings.noBleFoundTitle,
                    badgeText = if (isScanning) (if (isBangla) "স্ক্যান চলছে..." else "SCANNING...") else "IDLE",
                    badgeColor = CyberCyan
                ) {
                    Text(
                        text = strings.noBleFoundDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRefreshSpectrum,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan.copy(alpha = 0.2f),
                            contentColor = CyberCyan
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.rescanNowBtn, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Selected Device Spatial Physics Card
        if (selectedDevice != null) {
            item {
                val catLabel = if (isBangla) selectedDevice.category.labelBn else selectedDevice.category.labelEn
                val catColor = Color(selectedDevice.category.badgeColorHex)
                val zoneColor = Color(selectedDevice.proximityZone.colorHex)

                FuturisticCard(
                    title = strings.targetPhysicsTitle,
                    badgeText = catLabel,
                    badgeColor = catColor,
                    borderColor = catColor
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedDevice.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            val detailLine = listOfNotNull(
                                selectedDevice.address,
                                selectedDevice.channelInfo.takeIf { it.isNotBlank() },
                                "[${selectedDevice.transportType}]"
                            ).joinToString(" • ")
                            Text(
                                text = detailLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (selectedDevice.manufacturerOrSpec.isNotBlank()) {
                                Text(
                                    text = selectedDevice.manufacturerOrSpec,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(zoneColor.copy(alpha = 0.15f))
                                .border(1.dp, zoneColor, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (selectedDevice.hasSignalMetrics) {
                                    String.format(Locale.US, "%.2f %s", selectedDevice.estimatedDistanceMeters, strings.distanceMetersUnit)
                                } else {
                                    if (isBangla) "ল্যান আইপি" else "LAN IP"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = zoneColor
                            )
                        }
                    }

                    if (selectedDevice.hasSignalMetrics) {
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatChip(strings.footprintAreaLabel, String.format(Locale.US, "%.1f", selectedDevice.circularFootprintAreaM2), "m²", ElectricAmber, Modifier.weight(1f))
                            StatChip(strings.waveAreaLabel, String.format(Locale.US, "%.1f", selectedDevice.sphericalWaveAreaM2), "m²", CyberCyan, Modifier.weight(1f))
                            StatChip(strings.uncertaintyAreaLabel, String.format(Locale.US, "%.1f", selectedDevice.uncertaintyRingAreaM2), "m²", PlasmaMagenta, Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatChip(strings.spatialVolumeLabel, String.format(Locale.US, "%.1f", selectedDevice.spatialVolumeM3), "m³", NeonEmerald, Modifier.weight(1f))
                            StatChip(strings.powerDensityLabel, String.format(Locale.US, "%.2f", selectedDevice.powerFluxDensityUwM2), "μW/m²", CyberCyan, Modifier.weight(1f))
                            StatChip(strings.electricFieldLabel, String.format(Locale.US, "%.2f", selectedDevice.electricFieldMvM), "mV/m", ElectricAmber, Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatChip(strings.fresnelRadiusLabel, String.format(Locale.US, "%.2f", selectedDevice.fresnelZoneRadiusMeters), "m", CyberCyan, Modifier.weight(1f))
                            StatChip(strings.filteredRssiLabel, String.format(Locale.US, "%.1f", selectedDevice.filteredRssi), "dBm", TextPrimary, Modifier.weight(1f))
                            StatChip(strings.signalStabilityLabel, if (selectedDevice.signalStabilityPercent > 0f) String.format(Locale.US, "%.0f%%", selectedDevice.signalStabilityPercent) else "---", "", if (selectedDevice.signalStabilityPercent > 70) NeonEmerald else LaserCrimson, Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.confidenceBoundLabel(
                                String.format(Locale.US, "%.2f", selectedDevice.minDistanceMeters),
                                String.format(Locale.US, "%.2f", selectedDevice.maxDistanceMeters),
                                rfConfig.pathLossExponent
                            ) + "  •  FSPL: ${String.format(Locale.US, "%.1f", selectedDevice.fsplDb)} dB",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )

                        if (selectedDevice.openDroneIdSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ASTM F3411 Drone ID: ${selectedDevice.openDroneIdSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricAmber
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onLockTarget(selectedDevice) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan.copy(alpha = 0.2f), contentColor = CyberCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("lock_target_homing_btn")
                        ) {
                            Text(
                                text = if (isBangla) "টার্গেট লক (২ডি ট্রাইলেটারেশন ও গাইগার হোমিং)" else "LOCK TARGET (2D HOMING & GEIGER)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        if (selectedDevice.category == DeviceCategory.BLE || selectedDevice.category == DeviceCategory.CLASSIC_BT) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectedDevice.category == DeviceCategory.BLE) {
                                    Button(
                                        onClick = { onProbeBleGatt(selectedDevice.address, selectedDevice.name) },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald.copy(alpha = 0.2f), contentColor = NeonEmerald),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f).testTag("probe_gatt_btn")
                                    ) {
                                        Text(strings.gattProbeBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                Button(
                                    onClick = { onPairBtDevice(selectedDevice.address, selectedDevice.name) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber.copy(alpha = 0.2f), contentColor = ElectricAmber),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).testTag("pair_bt_btn")
                                ) {
                                    Text(
                                        if (isBangla) "পেয়ার / কানেক্ট (BT)" else "PAIR / LINK BT",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isBangla) {
                                "mDNS/নেটওয়ার্ক প্রোটোকল কেবল লোকাল আইপি ও সার্ভিস শনাক্ত করে; এতে RF সিগন্যাল (RSSI) বা দূরত্ব পরিমাপ থাকে না।"
                            } else {
                                "mDNS/LAN discovery resolves real local IP and service port; RF RSSI distance metrics do not apply."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // BLE GATT External Sensor Bridge Reading Card
        item {
            BleGattProbeCard(
                gattReading = gattReading,
                isBangla = isBangla,
                strings = strings,
                onRetryConnect = if (gattReading.targetAddress.isNotBlank()) {
                    { onProbeBleGatt(gattReading.targetAddress, gattReading.targetName) }
                } else null,
                onDisconnect = onDisconnectBleGatt
            )
        }

        // Cyber-Physical GNSS Anti-Spoofing & Passive Wi-Fi Motion Forensics
        item {
            CyberPhysicalForensicsCard(
                forensics = forensicsState,
                isBangla = isBangla
            )
        }

        // Real USB-OTG Scientific Hardware Bridge (RTL-SDR, HackRF, Arduino/LoRa UART)
        item {
            UsbOtgScienceCard(
                usbState = usbState,
                isBangla = isBangla,
                onRefreshUsb = onRefreshUsb,
                onRequestUsbPermission = onRequestUsbPermission,
                onToggleUsbStream = onToggleUsbStream
            )
        }

        // RF Environment Calibration Card
        item {
            FuturisticCard(
                title = strings.calibratorTitle,
                badgeText = "n = ${rfConfig.pathLossExponent}",
                badgeColor = ElectricAmber
            ) {
                Text(strings.calibratorDesc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val presets = if (isBangla) {
                        listOf("খোলা স্থান (2.0)" to 2.0f, "ঘর (2.6)" to 2.6f, "দেয়াল (3.5)" to 3.5f)
                    } else {
                        listOf("Free (2.0)" to 2.0f, "Indoor (2.6)" to 2.6f, "Walls (3.5)" to 3.5f)
                    }
                    presets.forEach { (label, value) ->
                        val isSelected = abs(rfConfig.pathLossExponent - value) < 0.1f
                        FilterChip(
                            selected = isSelected,
                            onClick = { scannerHub.setPathLossExponent(value) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricAmber.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricAmber
                            ),
                            modifier = Modifier.weight(1f).testTag("preset_${value}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(strings.txPowerLabel(rfConfig.referenceTxPower), style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                Slider(
                    value = rfConfig.referenceTxPower.toFloat(),
                    onValueChange = { scannerHub.setReferenceTxPower(it.toInt()) },
                    valueRange = -75f..-42f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                )
            }
        }

        // Scan Control & List Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.detectedBeaconsTitle(filteredDevices.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRefreshSpectrum,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricAmber),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }

                    Button(
                        onClick = {
                            if (!hasBluetoothPermission) {
                                onRequestBluetoothPermission()
                            } else if (!isBluetoothEnabled) {
                                onRequestEnableBluetooth()
                            } else if (isScanning) {
                                scannerHub.stopScanning()
                            } else {
                                scannerHub.startScanning()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isScanning) LaserCrimson.copy(alpha = 0.2f) else CyberCyan.copy(alpha = 0.2f),
                            contentColor = if (isScanning) LaserCrimson else CyberCyan
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("scan_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isScanning) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Default.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isScanning) strings.stopScan else strings.startScan, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        items(filteredDevices, key = { "${it.category.name}:${it.address}" }) { dev ->
            val isSelected = dev.address == selectedDevice?.address
            val catColor = Color(dev.category.badgeColorHex)
            val catLabel = if (isBangla) dev.category.labelBn else dev.category.labelEn

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) SurfaceElevated else SurfaceDark)
                    .border(1.dp, if (isSelected) catColor else BorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { selectedDeviceAddress = dev.address }
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(catColor)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = dev.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = if (dev.hasSignalMetrics) {
                                    "$catLabel • ${dev.address} • ${String.format(Locale.US, "%.0f dBm", dev.filteredRssi)}"
                                } else {
                                    "$catLabel • ${dev.address}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (dev.manufacturerOrSpec.isNotBlank()) {
                                Text(
                                    text = dev.manufacturerOrSpec,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        if (dev.hasSignalMetrics) {
                            val unitDist = if (isBangla) "মি" else "m"
                            val areaWord = if (isBangla) "এলাকা" else "Area"
                            Text(
                                text = String.format(Locale.US, "%.2f %s", dev.estimatedDistanceMeters, unitDist),
                                style = MaterialTheme.typography.titleMedium,
                                color = catColor
                            )
                            Text(
                                text = "$areaWord: ${String.format(Locale.US, "%.1f m²", dev.circularFootprintAreaM2)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        } else {
                            Text(
                                text = "LAN",
                                style = MaterialTheme.typography.titleMedium,
                                color = catColor
                            )
                            Text(
                                text = if (isBangla) "একই নেটওয়ার্ক" else "Local Subnet",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
