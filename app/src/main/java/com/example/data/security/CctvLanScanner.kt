package com.example.data.security

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CctvLanNode(
    val ipAddress: String,
    val macAddress: String = "",
    val vendorName: String = "",
    val openCameraPorts: List<Int> = emptyList(),
    val protocolSummary: String = "",
    val bannerInfo: String = "",
    val confidenceScore: Int = 0, // 0..100 based strictly on real open ports/ONVIF/HTTP banners
    val rttMs: Long = 0L,
    val isConfirmedCamera: Boolean = false
)

data class CctvScanState(
    val isScanning: Boolean = false,
    val isWifiConnected: Boolean = false,
    val subnetPrefix: String = "",
    val localIp: String = "",
    val scannedHosts: Int = 0,
    val totalHosts: Int = 0,
    val detectedNodes: List<CctvLanNode> = emptyList(),
    val statusNote: String = "READY"
)

/**
 * Real Active CCTV / IP Camera / NVR Network Forensics Scanner.
 * Combines:
 *  1) ONVIF WS-Discovery UDP multicast (239.255.255.250:3702)
 *  2) UPnP SSDP M-SEARCH multicast (239.255.255.250:1900)
 *  3) Real ARP neighbor table MAC->OUI correlation (/proc/net/arp)
 *  4) Concurrent TCP socket probes on CCTV/RTSP/NVR ports (554, 8554, 8000, 37777, 34567, 1935, 80, 8080, 443)
 *  5) Real HTTP/RTSP response banner inspection
 * Zero simulated or placeholder cameras.
 */
class CctvLanScanner(private val context: Context) {

    private val _state = MutableStateFlow(CctvScanState())
    val state: StateFlow<CctvScanState> = _state.asStateFlow()

    private var scanJob: Job? = null

    private val cameraPorts = listOf(554, 8554, 8000, 37777, 34567, 1935, 8080, 80, 443)
    private val pureVideoPorts = setOf(554, 8554, 8000, 37777, 34567, 1935)

    private val cameraBannerKeywords = listOf(
        "hikvision", "dahua", "axis", "onvif", "rtsp", "ipcam", "ip camera",
        "webcam", "netcam", "dvr", "nvr", "boa", "goahead", "gsoap",
        "reolink", "foscam", "amcrest", "uniview", "vivotek", "camera", "frigate", "motioneye"
    )

    fun startScan(scope: CoroutineScope, extraKnownLanIps: List<String> = emptyList()) {
        if (_state.value.isScanning) return

        scanJob?.cancel()
        scanJob = scope.launch(Dispatchers.IO) {
            val localIpv4 = resolveLocalWifiIpv4()
            if (localIpv4 == null) {
                _state.value = CctvScanState(
                    isScanning = false,
                    isWifiConnected = false,
                    statusNote = "WIFI_NOT_CONNECTED"
                )
                return@launch
            }

            val parts = localIpv4.split(".")
            if (parts.size != 4) {
                _state.value = CctvScanState(isScanning = false, isWifiConnected = false, statusNote = "INVALID_SUBNET")
                return@launch
            }
            val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"

            val candidateSet = LinkedHashSet<String>()
            extraKnownLanIps.filter { it.startsWith("$prefix.") && it != localIpv4 }.forEach { candidateSet.add(it) }
            val arpMap = readArpTable()
            arpMap.keys.filter { it.startsWith("$prefix.") && it != localIpv4 }.forEach { candidateSet.add(it) }
            for (host in 1..254) {
                val ip = "$prefix.$host"
                if (ip != localIpv4) candidateSet.add(ip)
            }

            val total = candidateSet.size
            _state.value = CctvScanState(
                isScanning = true,
                isWifiConnected = true,
                subnetPrefix = "$prefix.0/24",
                localIp = localIpv4,
                scannedHosts = 0,
                totalHosts = total,
                detectedNodes = emptyList(),
                statusNote = "SCANNING_ONVIF_AND_PORTS"
            )

            val discoveredMap = ConcurrentHashMap<String, CctvLanNode>()

            // 1. Run ONVIF WS-Discovery + SSDP multicast probes in parallel
            val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = try {
                wifiMgr?.createMulticastLock("omnisense_onvif")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } catch (_: Exception) { null }

            try {
                probeOnvifWsDiscovery(discoveredMap, arpMap)
                probeSsdpDiscovery(discoveredMap, arpMap)
            } finally {
                try { multicastLock?.release() } catch (_: Exception) {}
            }

            // 2. Concurrent bounded TCP port sweep across subnet hosts
            val semaphore = Semaphore(24)
            var completedCount = 0
            val countLock = Any()

            coroutineScope {
                candidateSet.map { ip ->
                    async {
                        if (!isActive) return@async
                        semaphore.withPermit {
                            probeHostPorts(ip, arpMap[ip].orEmpty(), discoveredMap)
                        }
                        synchronized(countLock) {
                            completedCount++
                            if (completedCount % 8 == 0 || completedCount == total) {
                                _state.value = _state.value.copy(
                                    scannedHosts = completedCount,
                                    detectedNodes = sortedNodes(discoveredMap)
                                )
                            }
                        }
                    }
                }.awaitAll()
            }

            // Re-read ARP table after sweep since TCP SYNs populate kernel ARP entries on older Androids
            val postArp = readArpTable()
            for ((ip, node) in discoveredMap) {
                val mac = node.macAddress.ifBlank { postArp[ip].orEmpty() }
                if (mac.isNotBlank() && node.macAddress.isBlank()) {
                    val oui = OuiVendorDatabase.lookupMac(mac)
                    val updatedScore = (node.confidenceScore + if (oui?.category == OuiCategory.CAMERA_CCTV) 25 else 0).coerceIn(0, 100)
                    discoveredMap[ip] = node.copy(
                        macAddress = mac,
                        vendorName = oui?.vendorName ?: node.vendorName,
                        confidenceScore = updatedScore,
                        isConfirmedCamera = updatedScore >= 50 || node.openCameraPorts.any { it in pureVideoPorts }
                    )
                }
            }

            val finalNodes = sortedNodes(discoveredMap)
            _state.value = _state.value.copy(
                isScanning = false,
                scannedHosts = total,
                detectedNodes = finalNodes,
                statusNote = if (finalNodes.isEmpty()) "CLEAN_SUBNET" else "FOUND_${finalNodes.size}_DEVICES"
            )
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _state.value = _state.value.copy(isScanning = false, statusNote = "STOPPED")
    }

    private fun sortedNodes(map: Map<String, CctvLanNode>): List<CctvLanNode> {
        return map.values.sortedWith(
            compareByDescending<CctvLanNode> { it.isConfirmedCamera }
                .thenByDescending { it.confidenceScore }
                .thenBy { it.ipAddress }
        )
    }

    private fun probeHostPorts(
        ip: String,
        knownMac: String,
        discoveredMap: ConcurrentHashMap<String, CctvLanNode>
    ) {
        val openPorts = mutableListOf<Int>()
        var minRtt = Long.MAX_VALUE

        // Fast check primary camera & HTTP ports first
        for (port in cameraPorts) {
            val t0 = System.currentTimeMillis()
            if (isTcpPortOpen(ip, port, timeoutMs = 135)) {
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                if (dt < minRtt) minRtt = dt
                openPorts.add(port)
            }
        }

        if (openPorts.isEmpty() && !discoveredMap.containsKey(ip)) return

        var banner = ""
        if (554 in openPorts) {
            banner = grabRtspBanner(ip, 554)
        } else if (8554 in openPorts) {
            banner = grabRtspBanner(ip, 8554)
        }
        if (banner.isBlank() && (80 in openPorts || 8080 in openPorts)) {
            val httpPort = if (80 in openPorts) 80 else 8080
            banner = grabHttpBanner(ip, httpPort)
        }

        val existing = discoveredMap[ip]
        val mac = knownMac.ifBlank { existing?.macAddress.orEmpty() }
        val oui = if (mac.isNotBlank()) OuiVendorDatabase.lookupMac(mac) else null

        val mergedPorts = ((existing?.openCameraPorts ?: emptyList()) + openPorts).distinct().sorted()
        val combinedBanner = listOfNotNull(
            existing?.bannerInfo?.takeIf { it.isNotBlank() },
            banner.takeIf { it.isNotBlank() }
        ).distinct().joinToString(" | ")

        val hasPureCamPort = mergedPorts.any { it in pureVideoPorts }
        val bannerLower = combinedBanner.lowercase()
        val hasCameraBanner = cameraBannerKeywords.any { bannerLower.contains(it) }
        val hasOuiCam = oui?.category == OuiCategory.CAMERA_CCTV || oui?.category == OuiCategory.IOT_MCU
        val isOnvif = existing?.protocolSummary?.contains("ONVIF") == true

        var score = 0
        if (isOnvif) score += 55
        if (554 in mergedPorts || 8554 in mergedPorts) score += 45
        if (8000 in mergedPorts || 37777 in mergedPorts || 34567 in mergedPorts) score += 40
        if (1935 in mergedPorts) score += 25
        if (hasCameraBanner) score += 35
        if (oui?.category == OuiCategory.CAMERA_CCTV) score += 30
        else if (oui?.category == OuiCategory.IOT_MCU) score += 15
        if (80 in mergedPorts || 8080 in mergedPorts || 443 in mergedPorts) score += 10
        score = score.coerceIn(0, 100)

        // Only surface devices that either have camera evidence, ONVIF/RTSP, or open LAN web/stream ports
        val isCamera = isOnvif || hasPureCamPort || hasCameraBanner || oui?.category == OuiCategory.CAMERA_CCTV
        val protoParts = mutableListOf<String>()
        if (isOnvif) protoParts.add("ONVIF")
        if (554 in mergedPorts || 8554 in mergedPorts) protoParts.add("RTSP")
        if (8000 in mergedPorts) protoParts.add("Hikvision-SDK")
        if (37777 in mergedPorts) protoParts.add("Dahua-DVR")
        if (34567 in mergedPorts) protoParts.add("XM-Media")
        if (1935 in mergedPorts) protoParts.add("RTMP")
        if (protoParts.isEmpty() && mergedPorts.isNotEmpty()) protoParts.add("HTTP/LAN")

        discoveredMap[ip] = CctvLanNode(
            ipAddress = ip,
            macAddress = mac,
            vendorName = oui?.vendorName ?: existing?.vendorName.orEmpty(),
            openCameraPorts = mergedPorts,
            protocolSummary = protoParts.joinToString(" + "),
            bannerInfo = combinedBanner,
            confidenceScore = score,
            rttMs = if (minRtt == Long.MAX_VALUE) (existing?.rttMs ?: 0L) else minRtt,
            isConfirmedCamera = isCamera
        )
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun grabRtspBanner(ip: String, port: Int): String {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 280)
                socket.soTimeout = 280
                val out = socket.getOutputStream()
                out.write("OPTIONS rtsp://$ip:$port/ RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: OmniSense\r\n\r\n".toByteArray())
                out.flush()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val lines = mutableListOf<String>()
                var line = reader.readLine()
                var count = 0
                while (line != null && line.isNotBlank() && count < 6) {
                    if (line.startsWith("RTSP/", true) || line.startsWith("Server:", true) || line.startsWith("WWW-Authenticate:", true)) {
                        lines.add(line.trim())
                    }
                    line = reader.readLine()
                    count++
                }
                lines.joinToString("; ").take(120)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun grabHttpBanner(ip: String, port: Int): String {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 280)
                socket.soTimeout = 280
                val out = socket.getOutputStream()
                out.write("HEAD / HTTP/1.0\r\nHost: $ip\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val lines = mutableListOf<String>()
                var line = reader.readLine()
                var count = 0
                while (line != null && line.isNotBlank() && count < 8) {
                    if (line.startsWith("Server:", true) || line.startsWith("WWW-Authenticate:", true) || line.startsWith("HTTP/", true)) {
                        lines.add(line.trim())
                    }
                    line = reader.readLine()
                    count++
                }
                lines.joinToString("; ").take(120)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun probeOnvifWsDiscovery(
        discoveredMap: ConcurrentHashMap<String, CctvLanNode>,
        arpMap: Map<String, String>
    ) {
        val msgId = UUID.randomUUID().toString()
        val soap = """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
 xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
 xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
 xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
 <e:Header>
  <w:MessageID>uuid:$msgId</w:MessageID>
  <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
  <w:Action a:mustUnderstand="true" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
 </e:Header>
 <e:Body>
  <d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe>
 </e:Body>
</e:Envelope>""".toByteArray(Charsets.UTF_8)

        try {
            DatagramSocket().use { sock ->
                sock.soTimeout = 700
                sock.broadcast = true
                val target = InetAddress.getByName("239.255.255.250")
                sock.send(DatagramPacket(soap, soap.size, target, 3702))

                val buf = ByteArray(4096)
                val endAt = System.currentTimeMillis() + 900L
                while (System.currentTimeMillis() < endAt) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val senderIp = pkt.address?.hostAddress ?: continue
                        val payload = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val hardwareTag = Regex("hardware/([^<\\s]+)").find(payload)?.groupValues?.getOrNull(1) ?: ""
                        val nameTag = Regex("name/([^<\\s]+)").find(payload)?.groupValues?.getOrNull(1) ?: ""
                        val info = listOf(hardwareTag, nameTag).filter { it.isNotBlank() }.joinToString(" ")
                        val mac = arpMap[senderIp].orEmpty()
                        val oui = if (mac.isNotBlank()) OuiVendorDatabase.lookupMac(mac) else null

                        discoveredMap[senderIp] = CctvLanNode(
                            ipAddress = senderIp,
                            macAddress = mac,
                            vendorName = oui?.vendorName ?: hardwareTag.ifBlank { "ONVIF Transmitter" },
                            openCameraPorts = listOf(3702),
                            protocolSummary = "ONVIF WS-Discovery",
                            bannerInfo = info.ifBlank { "ONVIF NetworkVideoTransmitter" },
                            confidenceScore = 85,
                            rttMs = 1L,
                            isConfirmedCamera = true
                        )
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun probeSsdpDiscovery(
        discoveredMap: ConcurrentHashMap<String, CctvLanNode>,
        arpMap: Map<String, String>
    ) {
        val mSearch = (
            "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 1\r\n" +
                "ST: ssdp:all\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)

        try {
            DatagramSocket().use { sock ->
                sock.soTimeout = 500
                val target = InetAddress.getByName("239.255.255.250")
                sock.send(DatagramPacket(mSearch, mSearch.size, target, 1900))
                val buf = ByteArray(2048)
                val endAt = System.currentTimeMillis() + 650L
                while (System.currentTimeMillis() < endAt) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val senderIp = pkt.address?.hostAddress ?: continue
                        val resp = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val serverLine = resp.lines().firstOrNull { it.startsWith("SERVER:", true) }?.trim().orEmpty()
                        val lower = resp.lowercase()
                        if (cameraBannerKeywords.any { lower.contains(it) }) {
                            val existing = discoveredMap[senderIp]
                            val mac = arpMap[senderIp].orEmpty()
                            val oui = if (mac.isNotBlank()) OuiVendorDatabase.lookupMac(mac) else null
                            discoveredMap[senderIp] = CctvLanNode(
                                ipAddress = senderIp,
                                macAddress = mac,
                                vendorName = oui?.vendorName ?: existing?.vendorName.orEmpty(),
                                openCameraPorts = existing?.openCameraPorts ?: emptyList(),
                                protocolSummary = existing?.protocolSummary ?: "UPnP/SSDP Camera",
                                bannerInfo = serverLine.ifBlank { existing?.bannerInfo.orEmpty() },
                                confidenceScore = maxOf(existing?.confidenceScore ?: 0, 70),
                                rttMs = existing?.rttMs ?: 1L,
                                isConfirmedCamera = true
                            )
                        }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun readArpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            val file = File("/proc/net/arp")
            if (!file.canRead()) return result
            file.bufferedReader().useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3].uppercase()
                        if (mac != "00:00:00:00:00:00" && mac.contains(":")) {
                            result[ip] = mac
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun resolveLocalWifiIpv4(): String? {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val caps = if (network != null) cm.getNetworkCapabilities(network) else null
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                val lp: LinkProperties? = cm?.getLinkProperties(network)
                val addr = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
                if (addr != null) return addr.address.hostAddress
            }
        } catch (_: Exception) {}

        return try {
            NetworkInterface.getNetworkInterfaces()?.toList()?.firstNotNullOfOrNull { nif ->
                if (!nif.isUp || nif.isLoopback) return@firstNotNullOfOrNull null
                if (!nif.name.startsWith("wlan", ignoreCase = true) && !nif.name.startsWith("eth", ignoreCase = true)) {
                    return@firstNotNullOfOrNull null
                }
                nif.inetAddresses.toList().firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
            }
        } catch (_: Exception) {
            null
        }
    }
}
