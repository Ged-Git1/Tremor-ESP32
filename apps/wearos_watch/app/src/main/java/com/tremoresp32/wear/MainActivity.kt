package com.tremoresp32.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.tremoresp32.wear.ble.TremorBleService
import com.tremoresp32.wear.ble.TremorRepository
import com.tremoresp32.wear.ui.TremorWearApp

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val bleGranted = requiredBlePermissions().all { perm ->
            results[perm] == true ||
                ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }
        if (bleGranted) {
            TremorBleService.startAndConnect(this)
        } else {
            TremorRepository.setMessage("Bluetooth permission denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TremorRepository.initStorage(this)
        // Keep watch display awake while viewing live graph/controls
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            TremorWearApp(
                onConnectClick = { ensurePermissionsAndConnect() },
                onDisconnectClick = { TremorBleService.disconnectAndStop(this) }
            )
        }
    }

    private fun requiredBlePermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun allRuntimePermissions(): Array<String> = buildList {
        addAll(requiredBlePermissions())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    private fun ensurePermissionsAndConnect() {
        val missing = allRuntimePermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            TremorBleService.startAndConnect(this)
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
}
