package com.tremoresp32.phone.ble

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.app.NotificationCompat
import com.tremoresp32.phone.MainActivity
import java.util.UUID

/**
 * Foreground service maintaining a direct BLE link (and optional background CSV recording)
 * to Tremor-S3-V8.1.0 / V8.1.0-EMU.
 */
class TremorBleService : Service() {

    companion object {
        const val ACTION_CONNECT = "com.tremoresp32.phone.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.tremoresp32.phone.ACTION_DISCONNECT"

        private const val CHANNEL_ID = "tremor_phone_ble_channel"
        private const val NOTIFICATION_ID = 8201
        private const val SCAN_TIMEOUT_MS = 15_000L
        private const val RECONNECT_DELAY_MS = 2_500L

        val SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val OTA_DATA_CHAR_UUID: UUID = UUID.fromString("6E400005-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")

        fun startAndConnect(context: Context) {
            val intent = Intent(context, TremorBleService::class.java).apply {
                action = ACTION_CONNECT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun disconnectAndStop(context: Context) {
            val intent = Intent(context, TremorBleService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var otaDataChar: BluetoothGattCharacteristic? = null
    private var isScanning = false
    private var userRequestedDisconnect = false
    private var lastNotificationText = ""

    private val scanTimeoutRunnable = Runnable {
        if (isScanning) {
            stopScan()
            TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
            TremorRepository.setMessage("Tremor-S3 not found")
            updateNotification("Device not found — tap to retry")
        }
    }

    private val reconnectRunnable = Runnable {
        if (!userRequestedDisconnect && gatt == null) {
            startScan()
        }
    }

    override fun onCreate() {
        super.onCreate()
        TremorRepository.initStorage(this)
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = manager.adapter
        createNotificationChannel()
        TremorRepository.setServiceRunning(true)
        TremorRepository.registerCommandSender { cmd -> writeCommand(cmd) }
        TremorRepository.registerOtaChunkSender { chunk -> writeOtaChunk(chunk) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                userRequestedDisconnect = true
                if (TremorRepository.uiState.value.isRecording) {
                    TremorRepository.stopRecording()
                }
                cleanupBle()
                TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
                TremorRepository.setMessage("Disconnected")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                userRequestedDisconnect = false
                startInForeground("Scanning for Tremor-S3...")
                if (gatt == null && !isScanning) {
                    startScan()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (TremorRepository.uiState.value.isRecording) {
            TremorRepository.stopRecording()
        }
        cleanupBle()
        TremorRepository.registerCommandSender(null)
        TremorRepository.setServiceRunning(false)
        TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
        super.onDestroy()
    }

    private fun startInForeground(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tremor ESP32 Link",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Maintains Bluetooth connection and background diagnostic recording"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(statusText: String): Notification {
        lastNotificationText = statusText
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TremorBleService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Tremor Control")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", stopIntent)
            .build()
    }

    private fun updateNotification(statusText: String) {
        if (statusText == lastNotificationText) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
            TremorRepository.setMessage("Enable Bluetooth on phone")
            updateNotification("Bluetooth is OFF")
            return
        }
        scanner = adapter.bluetoothLeScanner
        val leScanner = scanner ?: return

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        isScanning = true
        TremorRepository.setConnectionState(ConnectionState.SCANNING)
        TremorRepository.setMessage("Scanning for Tremor-S3...")
        updateNotification("Scanning for Tremor-S3...")
        mainHandler.removeCallbacks(scanTimeoutRunnable)
        mainHandler.postDelayed(scanTimeoutRunnable, SCAN_TIMEOUT_MS)

        try {
            leScanner.startScan(listOf(filter), settings, scanCallback)
        } catch (_: SecurityException) {
            isScanning = false
            TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
            TremorRepository.setMessage("Bluetooth permission required")
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        mainHandler.removeCallbacks(scanTimeoutRunnable)
        if (!isScanning) return
        isScanning = false
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            stopScan()
            val name = device.name ?: "Tremor-S3"
            TremorRepository.setConnectionState(ConnectionState.CONNECTING, name)
            TremorRepository.setMessage("Connecting to $name...")
            updateNotification("Connecting to $name...")
            gatt = device.connectGatt(this@TremorBleService, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
            TremorRepository.setMessage("BLE scan error ($errorCode)")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                handleDisconnect(g, "BLE link lost ($status)")
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val name = g.device.name ?: "Tremor-S3"
                    TremorRepository.setConnectionState(ConnectionState.CONNECTING, name)
                    if (!g.requestMtu(247)) {
                        g.discoverServices()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    handleDisconnect(g, "Disconnected")
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            g.discoverServices()
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                handleDisconnect(g, "Service discovery failed")
                return
            }
            val service = g.getService(SERVICE_UUID)
            if (service == null) {
                handleDisconnect(g, "Nordic UART service missing")
                return
            }
            rxChar = service.getCharacteristic(RX_CHAR_UUID)
            otaDataChar = service.getCharacteristic(OTA_DATA_CHAR_UUID)
            TremorRepository.setOtaSupported(otaDataChar != null)
            val txChar = service.getCharacteristic(TX_CHAR_UUID)
            if (txChar == null) {
                handleDisconnect(g, "TX characteristic missing")
                return
            }

            g.setCharacteristicNotification(txChar, true)
            val cccd = txChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(cccd)
                }
            } else {
                onReady(g)
            }
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid == CCCD_UUID && status == BluetoothGatt.GATT_SUCCESS) {
                onReady(g)
            }
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == TX_CHAR_UUID) {
                handleIncomingBytes(value)
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == TX_CHAR_UUID) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: return
                handleIncomingBytes(value)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun onReady(g: BluetoothGatt) {
        val name = g.device.name ?: "Tremor-S3"
        TremorRepository.setConnectionState(ConnectionState.CONNECTED, name)
        TremorRepository.setMessage("Connected to $name")
        updateNotification("Connected to $name")
        mainHandler.postDelayed({ writeCommand("GET") }, 150L)
    }

    private fun handleIncomingBytes(bytes: ByteArray) {
        val text = bytes.toString(Charsets.UTF_8)
        TremorRepository.onRawBlePayload(text)
        val snap = TremorRepository.uiState.value
        val latest = snap.latest
        val mode = if (latest.neuromodMode) "NEURO" else "FES"
        val status = when {
            latest.fault -> "FAULT!"
            latest.suspended -> "Suspended (HV Off)"
            latest.paused -> "Paused"
            latest.standby -> "Standby"
            else -> "Active"
        }
        val recTag = if (snap.isRecording) " • REC (${snap.recordedSamples})" else ""
        updateNotification("$mode • $status • ${"%.0f".format(latest.hvBusVolts)}V$recTag")
    }

    @SuppressLint("MissingPermission")
    private fun handleDisconnect(g: BluetoothGatt, reason: String) {
        rxChar = null
        otaDataChar = null
        TremorRepository.setOtaSupported(false)
        TremorRepository.onOtaEvent("ERR", null, "BLE disconnected")
        if (gatt === g) {
            gatt = null
        }
        try {
            g.close()
        } catch (_: Exception) {
        }
        TremorRepository.setConnectionState(ConnectionState.DISCONNECTED)
        TremorRepository.setMessage(reason)
        if (!userRequestedDisconnect) {
            updateNotification("Reconnecting...")
            mainHandler.removeCallbacks(reconnectRunnable)
            mainHandler.postDelayed(reconnectRunnable, RECONNECT_DELAY_MS)
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeCommand(command: String): Boolean {
        val g = gatt ?: return false
        val rx = rxChar ?: return false
        val payload = command.toByteArray(Charsets.UTF_8)
        val writeType = if ((rx.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(rx, payload, writeType) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                rx.writeType = writeType
                @Suppress("DEPRECATION")
                rx.value = payload
                @Suppress("DEPRECATION")
                g.writeCharacteristic(rx)
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeOtaChunk(chunk: ByteArray): Boolean {
        val g = gatt ?: return false
        val ch = otaDataChar ?: return false
        val writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, chunk, writeType) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = writeType
                @Suppress("DEPRECATION")
                ch.value = chunk
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun cleanupBle() {
        stopScan()
        mainHandler.removeCallbacks(reconnectRunnable)
        rxChar = null
        otaDataChar = null
        TremorRepository.setOtaSupported(false)
        gatt?.let { g ->
            try {
                g.disconnect()
                g.close()
            } catch (_: Exception) {
            }
        }
        gatt = null
    }
}
