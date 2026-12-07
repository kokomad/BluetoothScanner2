package com.example.btscanner

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat

data class Device(val name: String, val address: String, val rssi: Int)

@SuppressLint("MissingPermission")
class MainActivity : ComponentActivity() {
    private val devices = mutableStateMapOf<String, Device>()
    private var scanning by mutableStateOf(false)
    private var status by mutableStateOf("اضغط لبدء البحث")

    private val adapter: BluetoothAdapter?
        get() = getSystemService(BluetoothManager::class.java)?.adapter

    private val permissions =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasPermissions()) startScan() else status = "يجب منح الأذونات من إعدادات التطبيق"
        }

    private val enableLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) startScan() else status = "البلوتوث مغلق"
        }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val address = result.device.address
            val name = result.scanRecord?.deviceName ?: result.device.name ?: "جهاز غير معروف"
            devices[address] = Device(name, address, result.rssi)
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            status = "فشل البحث (رمز $errorCode)"
        }
    }

    private fun hasPermissions() =
        permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun startScan() {
        if (scanning) return
        if (!hasPermissions()) return permissionLauncher.launch(permissions)
        val bt = adapter ?: run { status = "الجهاز لا يدعم البلوتوث"; return }
        if (!bt.isEnabled) {
            return enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
        if (Build.VERSION.SDK_INT < 31 &&
            !LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))
        ) {
            status = "فعّل خدمة الموقع ثم أعد المحاولة"
            return
        }
        val scanner = bt.bluetoothLeScanner ?: run { status = "تعذر تشغيل الماسح"; return }
        devices.clear()
        scanning = true
        status = "جارٍ البحث..."
        scanner.startScan(callback)
    }

    private fun stopScan() {
        if (!scanning) return
        if (hasPermissions()) adapter?.bluetoothLeScanner?.stopScan(callback)
        scanning = false
        status = "توقف البحث"
    }

    override fun onStop() {
        stopScan()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                        Button(
                            onClick = { if (scanning) stopScan() else startScan() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (scanning) "إيقاف" else "بحث عن الأجهزة") }
                        Text("$status — العدد: ${devices.size}", Modifier.padding(vertical = 12.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(devices.values.sortedByDescending { it.rssi }, key = { it.address }) {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(it.name, style = MaterialTheme.typography.titleMedium)
                                        Text(it.address)
                                        Text("قوة الإشارة: ${it.rssi} dBm")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
