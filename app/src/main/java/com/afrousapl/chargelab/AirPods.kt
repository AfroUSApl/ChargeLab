package com.afrousapl.chargelab

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * AirPods battery from Apple's "proximity pairing" Bluetooth LE broadcast (the data an iPhone
 * uses for its pop-up). Manufacturer id 76 (Apple), message type 0x07:
 *
 *   [0]=0x07 type · [1]=length · [2]=0x01 · [3..4]=model · [5]=status (bit 0x20: left/right order)
 *   [6]=pod batteries (two nibbles, 0–10 → ×10 %, 15 = unknown)
 *   [7]=high nibble charging flags (1 = first pod, 2 = second pod, 4 = case) · low nibble case battery
 */
object AirPods {
    @Volatile var left = -1
    @Volatile var right = -1
    @Volatile var case = -1
    @Volatile var chargingL = false
    @Volatile var chargingR = false
    @Volatile var chargingCase = false
    @Volatile var model = ""
    @Volatile var lastSeen = 0L
    @Volatile var caseSeen = 0L
    @Volatile var rssi = -999
    /** called (main thread not guaranteed) when new data arrives */
    @Volatile var onUpdate: (() -> Unit)? = null

    val fresh: Boolean get() = System.currentTimeMillis() - lastSeen < 60_000

    private val MODELS = mapOf(
        0x0220 to "AirPods", 0x0F20 to "AirPods (2nd gen)", 0x1320 to "AirPods (3rd gen)",
        0x1920 to "AirPods 4", 0x1B20 to "AirPods 4 (ANC)",
        0x0E20 to "AirPods Pro", 0x1420 to "AirPods Pro 2", 0x2420 to "AirPods Pro 2 (USB-C)",
        0x0A20 to "AirPods Max", 0x1F20 to "AirPods Max (USB-C)",
        0x0320 to "Powerbeats3", 0x0B20 to "Powerbeats Pro", 0x0520 to "BeatsX",
        0x1020 to "Beats Flex", 0x0620 to "Beats Solo3", 0x0920 to "Beats Studio3",
        0x1120 to "Beats Studio Buds", 0x1720 to "Beats Studio Pro", 0x1220 to "Beats Fit Pro",
    )

    private fun level(n: Int): Int = if (n in 0..10) n * 10 else -1

    /** Parses one packet. Returns true when accepted (and the values were updated). */
    fun parse(d: ByteArray, signal: Int, now: Long = System.currentTimeMillis()): Boolean {
        if (d.size < 9 || d[0] != 0x07.toByte()) return false
        fun b(i: Int) = d[i].toInt() and 0xFF
        val modelId = (b(3) shl 8) or b(4)
        val name = MODELS[modelId] ?: return false          // not a known headphone
        // ignore weaker signals (other people's AirPods) while we have a strong recent one
        val recentStrong = now - lastSeen < 10_000 && rssi > signal + 8
        if (recentStrong) return false
        if (signal < -75 && now - lastSeen < 60_000) return false
        val flip = (b(5) and 0x20) == 0
        val hi = b(6) shr 4
        val lo = b(6) and 0x0F
        val chg = b(7) shr 4
        val c = level(b(7) and 0x0F)
        left = level(if (flip) hi else lo)
        right = level(if (flip) lo else hi)
        chargingL = (chg and (if (flip) 0x2 else 0x1)) != 0
        chargingR = (chg and (if (flip) 0x1 else 0x2)) != 0
        if (c >= 0) {
            case = c
            chargingCase = (chg and 0x4) != 0
            caseSeen = now
        }
        model = name
        rssi = signal
        lastSeen = now
        return true
    }

    fun pct(v: Int) = if (v < 0) "—" else "$v%"

    /** Short text for the status bar / overlay / notification, e.g. "🎧 80/70". */
    fun short(withCase: Boolean = false): String {
        if (!fresh) return ""
        val l = if (left < 0) "–" else "$left"
        val r = if (right < 0) "–" else "$right"
        val cs = if (withCase && case >= 0) " ⌂$case" else ""
        return "🎧$l/$r$cs"
    }

    fun hasPermission(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31)
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        else ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

/** Low-power, filtered BLE scan for Apple proximity-pairing packets. Runs inside MonitorService. */
class AirPodsScanner(private val ctx: Context) {
    private var scanning = false
    private var startedAt = 0L
    @Volatile var state = "Off"

    private val cb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val r = result ?: return
            val data = r.scanRecord?.getManufacturerSpecificData(76) ?: return
            if (AirPods.parse(data, r.rssi)) AirPods.onUpdate?.invoke()
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>?) {
            results?.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            state = "Scan failed (error $errorCode)"
        }
    }

    /** Start/stop to match the setting; restarts every 20 min (Android limits long scans). */
    fun update(want: Boolean) {
        val now = System.currentTimeMillis()
        if (want && scanning && now - startedAt > 20 * 60_000L) stop()
        if (want && !scanning) start() else if (!want && scanning) stop()
        if (!want) state = "Off"
    }

    private fun start() {
        try {
            if (!AirPods.hasPermission(ctx)) { state = "Needs 'Nearby devices' permission"; return }
            val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter == null || !adapter.isEnabled) { state = "Bluetooth is off"; return }
            val scanner = adapter.bluetoothLeScanner ?: run { state = "Bluetooth LE not available"; return }
            val filter = ScanFilter.Builder()
                .setManufacturerData(76, byteArrayOf(0x07), byteArrayOf(0xFF.toByte()))
                .build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .setReportDelay(0)
                .build()
            scanner.startScan(listOf(filter), settings, cb)
            scanning = true
            startedAt = System.currentTimeMillis()
            state = "Listening ✓"
        } catch (e: SecurityException) {
            state = "Needs 'Nearby devices' permission"
        } catch (e: Exception) {
            state = "Error: ${e.message}"
        }
    }

    fun stop() {
        try {
            ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(cb)
        } catch (_: Exception) {
        }
        scanning = false
    }
}
