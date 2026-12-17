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

    /** Short text for the status bar / overlay / notification, e.g. "🎧80/70"; falls back to other headphones. */
    fun short(withCase: Boolean = false): String {
        if (!fresh) return Headsets.short()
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

/**
 * Any other Bluetooth headphones (Soundcore, Samsung Buds, Sony…): the single battery level the
 * headset reports to the phone over the normal Bluetooth connection – the same % shown in the
 * phone's Bluetooth settings. One value per device (usually the lower bud), no case.
 */
object Headsets {
    class Dev(val address: String, val name: String, val level: Int)

    @Volatile var devices: List<Dev> = emptyList()
    private var headset: android.bluetooth.BluetoothProfile? = null
    private var a2dp: android.bluetooth.BluetoothProfile? = null
    private var started = false
    private val cache = HashMap<String, Int>()
    private var receiver: android.content.BroadcastReceiver? = null

    const val ACTION_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    const val EXTRA_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Connect to the headset / audio profiles once (needs BLUETOOTH_CONNECT on Android 12+). */
    fun start(ctx: Context) {
        if (started || !hasPermission(ctx)) return
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        val listener = object : android.bluetooth.BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: android.bluetooth.BluetoothProfile?) {
                if (profile == android.bluetooth.BluetoothProfile.HEADSET) headset = proxy
                if (profile == android.bluetooth.BluetoothProfile.A2DP) a2dp = proxy
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile == android.bluetooth.BluetoothProfile.HEADSET) headset = null
                if (profile == android.bluetooth.BluetoothProfile.A2DP) a2dp = null
            }
        }
        try {
            adapter.getProfileProxy(ctx, listener, android.bluetooth.BluetoothProfile.HEADSET)
            adapter.getProfileProxy(ctx, listener, android.bluetooth.BluetoothProfile.A2DP)
            // battery updates pushed by the Bluetooth stack
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context?, i: android.content.Intent?) {
                    val dev = if (Build.VERSION.SDK_INT >= 33)
                        i?.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE, android.bluetooth.BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") i?.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
                    val lvl = i?.getIntExtra(EXTRA_LEVEL, -1) ?: -1
                    if (dev != null) synchronized(cache) { cache[dev.address] = lvl }
                }
            }
            val f = android.content.IntentFilter(ACTION_BATTERY)
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else ctx.registerReceiver(r, f)
            receiver = r
            started = true
        } catch (_: Exception) {
        }
    }

    fun stop(ctx: Context) {
        try { receiver?.let { ctx.unregisterReceiver(it) } } catch (_: Exception) {}
        receiver = null
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        try {
            headset?.let { adapter?.closeProfileProxy(android.bluetooth.BluetoothProfile.HEADSET, it) }
            a2dp?.let { adapter?.closeProfileProxy(android.bluetooth.BluetoothProfile.A2DP, it) }
        } catch (_: Exception) {
        }
        headset = null; a2dp = null; started = false
        devices = emptyList()
    }

    private fun level(d: android.bluetooth.BluetoothDevice): Int {
        val v = try {
            d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int
        } catch (_: Exception) {
            -1
        }
        if (v in 0..100) return v
        return synchronized(cache) { cache[d.address] } ?: -1
    }

    /** Re-read connected headphones. Returns true if anything changed. */
    fun refresh(ctx: Context): Boolean {
        if (!hasPermission(ctx)) {
            val changed = devices.isNotEmpty(); devices = emptyList(); return changed
        }
        start(ctx)
        val found = LinkedHashMap<String, android.bluetooth.BluetoothDevice>()
        try {
            headset?.connectedDevices?.forEach { found[it.address] = it }
            a2dp?.connectedDevices?.forEach { found[it.address] = it }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        val list = found.values.mapNotNull { d ->
            val name = try { d.name } catch (_: SecurityException) { null } ?: "Headphones"
            val lvl = level(d)
            if (lvl < 0) null else Dev(d.address, name, lvl)
        }
        val changed = list.map { it.address + it.level } != devices.map { it.address + it.level }
        devices = list
        return changed
    }

    /** Devices to show (AirPods already shown in detail are left out). */
    fun others(): List<Dev> = devices.filter { !(AirPods.fresh && it.name.contains("AirPods", ignoreCase = true)) }

    fun short(): String {
        val d = others().firstOrNull() ?: return ""
        return "🎧${d.level}%"
    }
}
